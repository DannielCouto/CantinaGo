"""Tests of the synthetic history against the rules the application enforces and the demo's needs."""

import json
import unittest
from collections import Counter, defaultdict
from datetime import date, datetime, time, timedelta
from decimal import Decimal
from pathlib import Path
from zoneinfo import ZoneInfo

from generate import generate, window_start
from rules import delivery_fee, overtime_charge, sla_deadline

LISBON = ZoneInfo("Europe/Lisbon")
SNAPSHOT = json.loads((Path(__file__).parent / "testdata" / "snapshot.json").read_text(encoding="utf-8"))
WEDNESDAY_LUNCH = datetime(2026, 12, 16, 12, 40, tzinfo=LISBON)
MONDAY_MIDNIGHT = datetime(2026, 12, 14, 0, 5, tzinfo=LISBON)


def overlaps(a_from, a_to, b_from, b_to):
    return a_from < b_to and b_from < a_to


def parse(value):
    return datetime.fromisoformat(value)


def local_time(instant):
    return instant.astimezone(LISBON).time()


def inside(t, intervals):
    return any(time.fromisoformat(o) <= t < time.fromisoformat(c) for o, c in intervals)


def timestamps(history):
    for o in history.orders:
        yield from (v for v in (o.created_at, o.ready_at, o.assigned_at, o.picked_up_at, o.delivered_at,
                                o.incident_at, o.assisted_at, o.rated_at) if v is not None)
        yield from (c.created_at for c in o.charges)
    for r in history.rentals:
        yield r.started_at
        yield r.ended_at
        yield from (c.created_at for c in r.charges)
    for t in history.tickets:
        yield t.opened_at
        yield t.closed_at
    for p in history.payout_runs:
        yield p.generated_at


class GenerateTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.h = generate(SNAPSHOT, WEDNESDAY_LUNCH, 42)
        cls.monday = generate(SNAPSHOT, MONDAY_MIDNIGHT, 42)
        cls.vendors = {v["id"]: v for v in SNAPSHOT["vendors"]}
        cls.products = {p["id"]: p for v in SNAPSHOT["vendors"] for p in v["products"]}
        cls.delivered = [o for o in cls.h.orders if o.status == "DELIVERED"]
        cls.cancelled = [o for o in cls.h.orders if o.status == "CANCELLED"]

    def test_window_starts_on_monday_four_weeks_back(self):
        self.assertEqual(window_start(WEDNESDAY_LUNCH), datetime(2026, 11, 16, 0, 0, tzinfo=LISBON))
        self.assertEqual(window_start(MONDAY_MIDNIGHT), datetime(2026, 11, 16, 0, 0, tzinfo=LISBON))

    def test_nothing_after_end(self):
        for h, end in ((self.h, WEDNESDAY_LUNCH), (self.monday, MONDAY_MIDNIGHT)):
            start = window_start(end)
            for t in timestamps(h):
                self.assertTrue(start <= t <= end, t)
            for o in h.orders:
                self.assertIn(o.status, ("DELIVERED", "CANCELLED"))

    def test_no_weekend_orders(self):
        for o in self.h.orders:
            self.assertLess(o.deliver_at.astimezone(LISBON).weekday(), 5)
        for r in self.h.rentals:
            self.assertLess(r.started_at.astimezone(LISBON).weekday(), 5)

    def test_deliver_at_within_vendor_hours(self):
        for o in self.h.orders:
            v = self.vendors[o.vendor_id]
            t = local_time(o.deliver_at)
            self.assertTrue(inside(t, v["hours"]) and inside(t, v["order_hours"]), (v["name"], t))
            self.assertEqual(o.vendor_name, v["name"])

    def test_dinner_only_where_vendor_serves_dinner(self):
        dinner = [o for o in self.h.orders if local_time(o.deliver_at) >= time(16)]
        self.assertTrue(dinner)
        for o in dinner:
            self.assertTrue(self.vendors[o.vendor_id]["name"].startswith("Cantina"))

    def test_products_respect_weekdays(self):
        for o in self.h.orders:
            day = o.deliver_at.astimezone(LISBON).strftime("%A").upper()
            for line in o.lines:
                p = self.products[line.product_id]
                self.assertIn(line.product_id, [q["id"] for q in self.vendors[o.vendor_id]["products"]])
                self.assertTrue(not p["weekdays"] or day in p["weekdays"], (p["name"], day))
                self.assertEqual(line.unit_price, Decimal(p["price"]))

    def test_order_timeline_ordered(self):
        lead = timedelta(minutes=SNAPSHOT["order_rules"]["min_lead_minutes"])
        for o in self.delivered:
            self.assertIsNotNone(o.courier_id)
            self.assertTrue(o.created_at < o.ready_at <= o.assigned_at < o.picked_up_at < o.delivered_at, o)
            self.assertGreaterEqual(o.deliver_at - o.created_at, lead)

    def test_cancelled_orders_have_no_delivery(self):
        self.assertTrue(self.cancelled)
        for o in self.cancelled:
            self.assertIsNone(o.courier_id)
            self.assertEqual((o.ready_at, o.assigned_at, o.picked_up_at, o.delivered_at, o.rating),
                             (None, None, None, None, None))
            self.assertEqual([c.type for c in o.charges], ["ORDER", "REFUND"])
            self.assertEqual(o.charges[0].amount, o.charges[1].amount)

    def test_order_charge_and_fee(self):
        rules = SNAPSHOT["order_rules"]
        for o in self.h.orders:
            self.assertEqual(o.items_total, sum((l.unit_price * l.quantity for l in o.lines), Decimal("0")))
            self.assertEqual(o.delivery_fee, delivery_fee(o.location_kind, Decimal(rules["campus_fee"]),
                                                          Decimal(rules["address_fee"])))
            order_charge = [c for c in o.charges if c.type == "ORDER"]
            self.assertEqual(len(order_charge), 1)
            self.assertEqual(order_charge[0].amount, o.items_total + o.delivery_fee)
            tips = [c for c in o.charges if c.type == "TIP"]
            self.assertEqual(sum((c.amount for c in tips), Decimal("0")), o.tip)
            if o.location_kind == "CAMPUS":
                self.assertIsNotNone(o.building_id)
            else:
                self.assertIsNotNone(o.address)

    def test_courier_never_delivers_own_order(self):
        # Couriers are also customers (tiago, estafeta*): delivering to themselves looks wrong on screen.
        snapshot = dict(SNAPSHOT, users=dict(SNAPSHOT["users"], CUSTOMER=SNAPSHOT["users"]["COURIER"][:3]))
        h = generate(snapshot, WEDNESDAY_LUNCH, 42)
        delivered = [o for o in h.orders if o.status == "DELIVERED"]
        self.assertTrue(delivered)
        for o in delivered:
            self.assertNotEqual(o.courier_id, o.customer_id)

    def test_customer_absent_closed_by_operator(self):
        absent = [o for o in self.delivered if o.incident_kind == "CUSTOMER_ABSENT"]
        self.assertTrue(absent)
        for o in absent:
            self.assertIn(o.assisted_by, SNAPSHOT["users"]["OPERATOR"])
            self.assertEqual(o.assisted_at, o.delivered_at)
            self.assertTrue(o.assistance_reason)
            self.assertTrue(o.picked_up_at <= o.incident_at <= o.delivered_at)

    def test_no_courier_overlap(self):
        by_courier = defaultdict(list)
        for r in self.h.rentals:
            by_courier[r.courier_id].append(r)
        for rentals in by_courier.values():
            rentals.sort(key=lambda r: r.started_at)
            for a, b in zip(rentals, rentals[1:]):
                self.assertLessEqual(a.ended_at, b.started_at)
        for o in self.delivered:
            self.assertTrue(any(r.started_at <= o.assigned_at and o.delivered_at <= r.ended_at
                                for r in by_courier[o.courier_id]), o)
        deliveries = defaultdict(list)
        for o in self.delivered:
            deliveries[o.courier_id].append((o.assigned_at, o.delivered_at))
        for spans in deliveries.values():
            spans.sort()
            for a, b in zip(spans, spans[1:]):
                self.assertLessEqual(a[1], b[0])

    def test_no_ebike_overlap(self):
        spans = defaultdict(list)
        for r in self.h.rentals:
            spans[r.ebike_id].append((r.started_at, r.ended_at))
        for t in self.h.tickets:
            spans[t.ebike_id].append((t.opened_at, t.closed_at))
        for s in spans.values():
            s.sort()
            for a, b in zip(s, s[1:]):
                self.assertLessEqual(a[1], b[0])

    def test_avoids_busy_intervals(self):
        for kind, rows in SNAPSHOT["busy"].items():
            for b in rows:
                f, t = parse(b["from"]), parse(b["to"])
                if kind == "courier":
                    spans = [(r.started_at, r.ended_at) for r in self.h.rentals if r.courier_id == b["id"]]
                    spans += [(o.assigned_at, o.delivered_at) for o in self.delivered if o.courier_id == b["id"]]
                else:
                    spans = [(r.started_at, r.ended_at) for r in self.h.rentals if r.ebike_id == b["id"]]
                    spans += [(x.opened_at, x.closed_at) for x in self.h.tickets if x.ebike_id == b["id"]]
                for s in spans:
                    self.assertFalse(overlaps(s[0], s[1], f, t), (kind, b, s))

    def test_rental_charges(self):
        rules = SNAPSHOT["usage_rules"]
        deposit = Decimal(rules["deposit"])
        codes = {e["id"]: e["code"] for e in SNAPSHOT["ebikes"]}
        for r in self.h.rentals:
            self.assertEqual(r.ebike_code, codes[r.ebike_id])
            self.assertEqual(r.max_rental_minutes, rules["max_rental_minutes"])
            by_type = {c.type: c for c in r.charges}
            self.assertEqual(by_type["DEPOSIT"].amount, deposit)
            self.assertEqual(by_type["DEPOSIT"].created_at, r.started_at)
            self.assertEqual(by_type["DEPOSIT_REFUND"].amount, deposit)
            due = overtime_charge(r.ended_at - r.started_at, rules["max_rental_minutes"],
                                  rules["overtime_block_minutes"], Decimal(rules["overtime_block_price"]))
            if due > 0:
                self.assertEqual(by_type["OVERTIME"].amount, due)
            else:
                self.assertNotIn("OVERTIME", by_type)

    def test_tickets_closed_and_sla(self):
        rules = SNAPSHOT["usage_rules"]
        self.assertTrue(self.h.tickets)
        for t in self.h.tickets:
            self.assertIn(t.technician_id, SNAPSHOT["users"]["TECHNICIAN"])
            self.assertLess(t.opened_at, t.closed_at)
            self.assertTrue(t.intervention)
            self.assertEqual(t.sla_deadline, sla_deadline(t.opened_at, t.severity, rules["sla_normal_hours"],
                                                          rules["sla_critical_hours"]))

    def test_tickets_also_at_weekends(self):
        self.assertTrue(any(t.opened_at.astimezone(LISBON).weekday() >= 5 for t in self.h.tickets))

    def test_skips_paid_weeks(self):
        for run in self.h.payout_runs:
            self.assertNotIn(run.period_start.isoformat(), SNAPSHOT["paid_weeks"])
        self.assertEqual([r.period_start for r in self.h.payout_runs],
                         [date(2026, 11, 23), date(2026, 11, 30), date(2026, 12, 7)])

    def test_skips_weeks_with_real_unpaid_deliveries(self):
        # A real delivery left unpaid (or released by the cleanup) must stay payable: a synthetic run
        # for its week would make PayoutService refuse that week as already paid.
        snapshot = dict(SNAPSHOT, unpaid_real_weeks=["2026-11-30"])
        h = generate(snapshot, WEDNESDAY_LUNCH, 42)
        self.assertEqual([r.period_start for r in h.payout_runs], [date(2026, 11, 23), date(2026, 12, 7)])

    def test_current_week_unpaid(self):
        for run in self.h.payout_runs:
            self.assertEqual(run.period_start.weekday(), 0)
            self.assertEqual(run.period_end, run.period_start + timedelta(days=6))
            self.assertEqual(run.generated_at, datetime.combine(run.period_end + timedelta(days=1), time(9),
                                                                LISBON))
            self.assertIn(run.generated_by, SNAPSHOT["users"]["MANAGER"])
        self.assertEqual([r.period_start for r in self.monday.payout_runs],
                         [date(2026, 11, 23), date(2026, 11, 30)])

    def test_payout_totals(self):
        by_token = {o.pickup_token: o for o in self.delivered}
        paid = Counter()
        for run in self.h.payout_runs:
            start = datetime.combine(run.period_start, time(0), LISBON)
            end = start + timedelta(days=7)
            expected = defaultdict(list)
            for o in self.delivered:
                if start <= o.delivered_at < end:
                    expected[o.courier_id].append(o)
            self.assertEqual({p.courier_id for p in run.payouts}, set(expected))
            for p in run.payouts:
                orders = [by_token[t] for t in p.pickup_tokens]
                self.assertEqual(sorted(o.pickup_token for o in orders),
                                 sorted(o.pickup_token for o in expected[p.courier_id]))
                self.assertEqual(p.deliveries, len(orders))
                self.assertEqual(p.fees, sum((o.delivery_fee for o in orders), Decimal("0")))
                self.assertEqual(p.tips, sum((o.tip for o in orders), Decimal("0")))
                self.assertEqual(p.total, p.fees + p.tips)
                paid.update(p.pickup_tokens)
        self.assertTrue(all(n == 1 for n in paid.values()))

    def test_unique_tokens_and_codes(self):
        tokens = [o.pickup_token for o in self.h.orders]
        self.assertEqual(len(tokens), len(set(tokens)))
        for o in self.h.orders:
            self.assertRegex(o.delivery_code, r"^[0-9]{4}$")
            self.assertLessEqual(len(o.pickup_token), 40)

    def test_shape_is_believable(self):
        per_day = Counter(o.deliver_at.astimezone(LISBON).date() for o in self.h.orders)
        full_days = [d for d in per_day if d < WEDNESDAY_LUNCH.date()]
        for d in full_days:
            self.assertTrue(20 <= per_day[d] <= 80, (d, per_day[d]))
        n = len(self.h.orders)
        self.assertTrue(0.01 <= len(self.cancelled) / n <= 0.08)
        rated = [o for o in self.delivered if o.rating is not None]
        self.assertTrue(0.45 <= len(rated) / len(self.delivered) <= 0.75)
        late = [o for o in self.delivered if o.delivered_at - o.deliver_at > timedelta(minutes=9)]
        self.assertTrue(late)
        max_minutes = SNAPSHOT["usage_rules"]["max_rental_minutes"]
        overtime = [r for r in self.h.rentals if r.ended_at - r.started_at > timedelta(minutes=max_minutes)]
        self.assertTrue(0.03 <= len(overtime) / len(self.h.rentals) <= 0.2, len(overtime) / len(self.h.rentals))
        self.assertTrue(any(t.severity == "CRITICAL" for t in self.h.tickets))
        self.assertTrue(any(t.closed_at > t.sla_deadline for t in self.h.tickets))
        self.assertTrue(any(o.location_kind == "ADDRESS" for o in self.h.orders))
        self.assertTrue(any(o.tip > 0 for o in self.delivered))

    def test_missing_roles_leave_their_part_out(self):
        snapshot = dict(SNAPSHOT, users={"COURIER": SNAPSHOT["users"]["COURIER"],
                                         "CUSTOMER": SNAPSHOT["users"]["CUSTOMER"]})
        h = generate(snapshot, WEDNESDAY_LUNCH, 42)
        self.assertTrue(h.orders)
        self.assertEqual((h.tickets, h.payout_runs), ([], []))
        self.assertFalse(any(o.incident_kind for o in h.orders))

    def test_same_seed_same_history(self):
        self.assertEqual(generate(SNAPSHOT, WEDNESDAY_LUNCH, 42), self.h)
        self.assertNotEqual(generate(SNAPSHOT, WEDNESDAY_LUNCH, 7), self.h)


if __name__ == "__main__":
    unittest.main()
