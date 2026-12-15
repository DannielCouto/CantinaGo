"""Turns a synthetic history into one SQL transaction: remove the previous one, then insert the new one."""

from datetime import date, datetime
from decimal import Decimal

from generate import History

# Removes the previous synthetic history and the real rows that only exist because of it (a tip,
# refund or problem report on a synthetic order, a payout run that paid synthetic orders; real orders
# paid in such a run become unpaid again). Every foreign key into these tables is handled here;
# order_lines, order_proposals, problem_report_lines and courier_payouts cascade.
CLEANUP = """\
CREATE TEMP TABLE demo_runs ON COMMIT DROP AS
  SELECT id FROM payout_runs WHERE demo_data
  UNION
  SELECT cp.run_id FROM courier_payouts cp JOIN orders o ON o.payout_id = cp.id WHERE o.demo_data;
UPDATE orders SET payout_id = NULL
  WHERE payout_id IN (SELECT id FROM courier_payouts WHERE run_id IN (SELECT id FROM demo_runs));
WITH d AS (DELETE FROM payout_runs WHERE id IN (SELECT id FROM demo_runs) AND NOT demo_data RETURNING 1)
  SELECT 'payout runs' AS removed_real_rows, count(*) FROM d;
DELETE FROM payout_runs WHERE id IN (SELECT id FROM demo_runs);
WITH d AS (DELETE FROM charges WHERE NOT demo_data
             AND (order_id IN (SELECT id FROM orders WHERE demo_data)
                  OR rental_id IN (SELECT id FROM rentals WHERE demo_data)) RETURNING 1)
  SELECT 'charges' AS removed_real_rows, count(*) FROM d;
DELETE FROM charges WHERE demo_data;
WITH d AS (DELETE FROM problem_reports WHERE order_id IN (SELECT id FROM orders WHERE demo_data) RETURNING 1)
  SELECT 'problem reports' AS removed_real_rows, count(*) FROM d;
DELETE FROM orders WHERE demo_data;
DELETE FROM rentals WHERE demo_data;
DELETE FROM tickets WHERE demo_data;
"""


def sql_literal(value) -> str:
    """A value as a PostgreSQL literal."""
    if value is None:
        return "NULL"
    if isinstance(value, bool):
        return "TRUE" if value else "FALSE"
    if isinstance(value, (int, float, Decimal)):
        return str(value)
    if isinstance(value, (datetime, date)):
        return "'" + value.isoformat() + "'"
    return "'" + str(value).replace("'", "''") + "'"


def _insert(table: str, row: dict) -> str:
    columns = ", ".join(row)
    values = ", ".join(sql_literal(v) if not isinstance(v, _Raw) else v.sql for v in row.values())
    return f"INSERT INTO {table} ({columns}) VALUES ({values});"


class _Raw:
    def __init__(self, sql: str):
        self.sql = sql


def _current(table: str) -> _Raw:
    return _Raw(f"currval(pg_get_serial_sequence('{table}', 'id'))")


def _charge(c, parent: str) -> str:
    return _insert("charges", {"type": c.type, "amount": c.amount, "status": "ACCEPTED", "gateway_ref": c.gateway_ref,
                               parent + "_id": _current(parent + "s"), "created_at": c.created_at,
                               "demo_data": True})


def cleanup_sql() -> str:
    return CLEANUP


def render_sql(history: History) -> str:
    out = ["BEGIN;", cleanup_sql()]
    for o in history.orders:
        out.append(_insert("orders", {
            "customer_id": o.customer_id, "vendor_id": o.vendor_id, "vendor_name": o.vendor_name,
            "status": o.status, "location_kind": o.location_kind, "building_id": o.building_id,
            "building_name": o.building_name, "room": o.room, "address": o.address,
            "latitude": o.latitude, "longitude": o.longitude, "deliver_at": o.deliver_at,
            "created_at": o.created_at, "items_total": o.items_total, "delivery_fee": o.delivery_fee,
            "tip": o.tip, "payment_method": o.payment_method, "delivery_code": o.delivery_code,
            "pickup_token": o.pickup_token, "courier_id": o.courier_id, "ready_at": o.ready_at,
            "assigned_at": o.assigned_at, "picked_up_at": o.picked_up_at, "delivered_at": o.delivered_at,
            "incident_kind": o.incident_kind, "incident_description": o.incident_description,
            "incident_at": o.incident_at, "assisted_by": o.assisted_by,
            "assistance_reason": o.assistance_reason, "assisted_at": o.assisted_at, "rating": o.rating,
            "rating_comment": o.rating_comment, "rated_at": o.rated_at, "demo_data": True}))
        for position, line in enumerate(o.lines):  # 0-based, as @OrderColumn reads it
            out.append(_insert("order_lines", {
                "order_id": _current("orders"), "position": position, "product_id": line.product_id,
                "product_name": line.product_name, "unit_price": line.unit_price, "quantity": line.quantity}))
        out += [_charge(c, "order") for c in o.charges]
    for r in history.rentals:
        out.append(_insert("rentals", {
            "courier_id": r.courier_id, "ebike_id": r.ebike_id, "ebike_code": r.ebike_code,
            "start_station_id": r.start_station_id, "started_at": r.started_at,
            "max_rental_minutes": r.max_rental_minutes, "end_station_id": r.end_station_id,
            "ended_at": r.ended_at, "status": "ENDED", "demo_data": True}))
        out += [_charge(c, "rental") for c in r.charges]
    for t in history.tickets:
        out.append(_insert("tickets", {
            "ebike_id": t.ebike_id, "ebike_code": t.ebike_code, "severity": t.severity,
            "description": t.description, "source": t.source, "opened_at": t.opened_at,
            "sla_deadline": t.sla_deadline, "technician_id": t.technician_id, "closed_at": t.closed_at,
            "intervention": t.intervention, "status": "CLOSED", "demo_data": True}))
    for run in history.payout_runs:
        out.append(_insert("payout_runs", {
            "period_kind": "WEEK", "period_start": run.period_start, "period_end": run.period_end,
            "generated_at": run.generated_at, "generated_by": run.generated_by, "demo_data": True}))
        for p in run.payouts:
            out.append(_insert("courier_payouts", {
                "run_id": _current("payout_runs"), "courier_id": p.courier_id, "deliveries": p.deliveries,
                "fees": p.fees, "tips": p.tips, "total": p.total}))
            tokens = ", ".join(sql_literal(t) for t in p.pickup_tokens)
            out.append(f"UPDATE orders SET payout_id = currval(pg_get_serial_sequence('courier_payouts', 'id')) "
                       f"WHERE demo_data AND pickup_token IN ({tokens});")
    out.append("COMMIT;")
    return "\n".join(out) + "\n"
