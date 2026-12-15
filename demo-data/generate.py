"""Generates four weeks of synthetic CantinaGo history (SCRUM-1286, D4) from a snapshot of the database.

The history follows the rules the application enforces: orders only on weekdays and inside the
vendors' hours (BR16), delivery fees by zone (BR13), rentals with deposit and overtime (BR4, BR5),
tickets with their SLA (BR9), one thing at a time per courier and per e-bike, and nothing after the
end instant. Pure: the same snapshot, end and seed give the same history.
"""

import random
from dataclasses import dataclass, field
from datetime import date, datetime, time, timedelta
from decimal import Decimal
from zoneinfo import ZoneInfo

from rules import delivery_fee, is_service_day, money, overtime_charge, sla_deadline

LISBON = ZoneInfo("Europe/Lisbon")
WEEKS = 4

# The shape of the history (design: "Volumes").
ORDERS_PER_WEEKDAY = 45
ORDERS_SPREAD = 0.30
LUNCH_SHARE = 0.70
ADDRESS_SHARE = 0.15
CANCELLED_SHARE = 0.04
LATE_SHARE = 0.08
RATED_SHARE = 0.60
STARS = ((5, 55), (4, 30), (3, 10), (2, 3), (1, 2))
CUSTOMER_ABSENT_SHARE = 0.02
TIPPED_SHARE = 0.30
OVERTIME_SHARE = 0.10
TICKET_PER_DAY = 0.5
CRITICAL_SHARE = 0.20
WITHIN_SLA_SHARE = 0.85
BUSY_COURIER_PREFERENCE = 0.75
MAX_GAP_IN_RENTAL = timedelta(minutes=40)

ADDRESSES = ("Rua de Santiago 12", "Avenida da Universidade 45", "Rua Dr. Mário Sacramento 88",
             "Rua do Crasto 7", "Travessa da Fonte 3", "Rua das Pombas 21", "Avenida 25 de Abril 110")
COMMENTS = {5: ("Muito rápido, obrigado!", "Chegou quente.", "Excelente serviço."),
            4: ("Tudo certo.", "Bom, mas demorou um pouco.",),
            3: ("Chegou um pouco frio.", "Razoável."),
            2: ("Demorou muito.",),
            1: ("Faltava a bebida.",)}
TICKETS = {"NORMAL": (("Travão traseiro a chiar", "Travão afinado e pastilhas limpas"),
                      ("Corrente solta", "Corrente esticada e lubrificada"),
                      ("Luz dianteira não acende", "Lâmpada LED substituída"),
                      ("Pneu com pouca pressão", "Câmara de ar substituída"),
                      ("Selim partido", "Selim substituído")),
           "CRITICAL": (("Bateria não carrega", "Bateria substituída"),
                        ("Travão dianteiro sem resposta", "Cabo de travão substituído"),
                        ("Motor elétrico não arranca", "Controlador do motor substituído"))}
SOURCES = ("OPERATOR", "COURIER", "TELEMETRY")


@dataclass
class Line:
    product_id: int
    product_name: str
    unit_price: Decimal
    quantity: int


@dataclass
class Charge:
    type: str
    amount: Decimal
    created_at: datetime
    gateway_ref: str


@dataclass
class Order:
    customer_id: int
    vendor_id: int
    vendor_name: str
    status: str
    location_kind: str
    building_id: int | None
    building_name: str | None
    room: str | None
    address: str | None
    latitude: float
    longitude: float
    deliver_at: datetime
    created_at: datetime
    items_total: Decimal
    delivery_fee: Decimal
    payment_method: str
    delivery_code: str
    pickup_token: str
    tip: Decimal = Decimal("0.00")
    courier_id: int | None = None
    ready_at: datetime | None = None
    assigned_at: datetime | None = None
    picked_up_at: datetime | None = None
    delivered_at: datetime | None = None
    incident_kind: str | None = None
    incident_description: str | None = None
    incident_at: datetime | None = None
    assisted_by: int | None = None
    assistance_reason: str | None = None
    assisted_at: datetime | None = None
    rating: int | None = None
    rating_comment: str | None = None
    rated_at: datetime | None = None
    lines: list[Line] = field(default_factory=list)
    charges: list[Charge] = field(default_factory=list)


@dataclass
class Rental:
    courier_id: int
    ebike_id: int
    ebike_code: str
    start_station_id: int
    end_station_id: int
    started_at: datetime
    ended_at: datetime
    max_rental_minutes: int
    charges: list[Charge] = field(default_factory=list)


@dataclass
class Ticket:
    ebike_id: int
    ebike_code: str
    severity: str
    description: str
    source: str
    opened_at: datetime
    sla_deadline: datetime
    technician_id: int
    closed_at: datetime
    intervention: str


@dataclass
class CourierPayout:
    courier_id: int
    deliveries: int
    fees: Decimal
    tips: Decimal
    total: Decimal
    pickup_tokens: list[str]


@dataclass
class PayoutRun:
    period_start: date
    period_end: date
    generated_at: datetime
    generated_by: int
    payouts: list[CourierPayout]


@dataclass
class History:
    window_start: datetime
    end: datetime
    orders: list[Order]
    rentals: list[Rental]
    tickets: list[Ticket]
    payout_runs: list[PayoutRun]


def window_start(end: datetime) -> datetime:
    """Monday 00:00 (Lisbon) four weeks before the end instant's week: every earlier week is complete."""
    day = end.astimezone(LISBON).date()
    monday = day - timedelta(days=day.weekday()) - timedelta(weeks=WEEKS)
    return datetime.combine(monday, time(0), LISBON)


class Calendar:
    """Busy intervals of one kind of resource (couriers or e-bikes), real and generated."""

    def __init__(self):
        self.spans: dict[int, list[tuple[datetime, datetime]]] = {}

    def add(self, key: int, start: datetime, end: datetime) -> None:
        self.spans.setdefault(key, []).append((start, end))

    def free(self, key: int, start: datetime, end: datetime) -> bool:
        return all(not (start < e and s < end) for s, e in self.spans.get(key, ()))


def _instant(value: str) -> datetime:
    return datetime.fromisoformat(value)


def _minutes(rng: random.Random, low: float, high: float) -> timedelta:
    return timedelta(seconds=round(rng.uniform(low, high) * 60))


class _Generator:
    def __init__(self, snapshot: dict, end: datetime, seed: int):
        self.s = snapshot
        self.end = end
        self.start = window_start(end)
        self.rng = random.Random(seed)
        self.tokens: set[str] = set()
        self.usage = snapshot["usage_rules"]
        self.order_rules = snapshot["order_rules"]
        roles = ("COURIER", "CUSTOMER", "TECHNICIAN", "MANAGER", "OPERATOR")
        self.users = {r: snapshot["users"].get(r) or [] for r in roles}
        self.couriers = Calendar()
        self.ebikes = Calendar()
        self.real_couriers = Calendar()
        for b in snapshot["busy"].get("courier", ()):
            self.couriers.add(b["id"], _instant(b["from"]), _instant(b["to"]))
            self.real_couriers.add(b["id"], _instant(b["from"]), _instant(b["to"]))
        for b in snapshot["busy"].get("ebike", ()):
            self.ebikes.add(b["id"], _instant(b["from"]), _instant(b["to"]))

    # Small helpers.

    def hex(self, digits: int) -> str:
        return "%0*x" % (digits, self.rng.getrandbits(digits * 4))

    def token(self) -> str:
        while True:
            t = self.hex(32)
            if t not in self.tokens:
                self.tokens.add(t)
                return t

    def charge(self, kind: str, amount: Decimal, at: datetime) -> Charge:
        return Charge(kind, money(amount), at, "demo-" + self.hex(12))

    def days(self):
        day = self.start.date()
        while datetime.combine(day, time(0), LISBON) < self.end:
            yield day
            day += timedelta(days=1)

    # Orders.

    def windows(self, vendor: dict, dinner: bool) -> list[tuple[time, time]]:
        """Where opening hours and order hours overlap, for lunch or dinner (split at 16:00)."""
        result = []
        for ho, hc in vendor["hours"]:
            for oo, oc in vendor["order_hours"]:
                o, c = max(time.fromisoformat(ho), time.fromisoformat(oo)), min(time.fromisoformat(hc),
                                                                                  time.fromisoformat(oc))
                if o < c and (o >= time(16)) == dinner:
                    result.append((o, c))
        return result

    def deliver_at(self, day: date, window: tuple[time, time]) -> datetime:
        o, c = window
        first = datetime.combine(day, o, LISBON)
        slots = int((datetime.combine(day, c) - datetime.combine(day, o)).total_seconds() // 300)
        return first + timedelta(minutes=5 * self.rng.randrange(slots))

    def order(self, day: date, dinner: bool) -> Order | None:
        if not self.users["CUSTOMER"]:
            return None
        vendors = [v for v in self.s["vendors"] if self.windows(v, dinner)]
        weekday = day.strftime("%A").upper()
        vendors = [v for v in vendors if any(not p["weekdays"] or weekday in p["weekdays"] for p in v["products"])]
        if not vendors:
            return None
        weights = [3 if v["name"].startswith("Cantina") else 2 for v in vendors]
        vendor = self.rng.choices(vendors, weights)[0]
        deliver_at = self.deliver_at(day, self.rng.choice(self.windows(vendor, dinner)))
        lead = self.order_rules["min_lead_minutes"]
        created_at = deliver_at - _minutes(self.rng, lead + 1, 180)

        products = [p for p in vendor["products"] if not p["weekdays"] or weekday in p["weekdays"]]
        picked = self.rng.sample(products, min(len(products), self.rng.choice((1, 1, 2, 2, 3))))
        lines = [Line(p["id"], p["name"], Decimal(p["price"]), 2 if self.rng.random() < 0.1 else 1) for p in picked]
        items = sum((l.unit_price * l.quantity for l in lines), Decimal("0"))

        if self.rng.random() < ADDRESS_SHARE:
            kind, building, room = "ADDRESS", None, None
            address = self.rng.choice(ADDRESSES)
            lat = self.order_rules["campus_latitude"] + self.rng.uniform(-0.008, 0.008)
            lon = self.order_rules["campus_longitude"] + self.rng.uniform(-0.008, 0.008)
        else:
            kind, address = "CAMPUS", None
            building = self.rng.choice(self.s["buildings"])
            room = self.rng.choice(building["rooms"]) if building["rooms"] else None
            lat, lon = building["latitude"], building["longitude"]
        fee = delivery_fee(kind, Decimal(self.order_rules["campus_fee"]), Decimal(self.order_rules["address_fee"]))
        o = Order(customer_id=self.rng.choice(self.users["CUSTOMER"]), vendor_id=vendor["id"],
                  vendor_name=vendor["name"], status="DELIVERED", location_kind=kind,
                  building_id=building["id"] if building else None,
                  building_name=building["name"] if building else None, room=room, address=address,
                  latitude=lat, longitude=lon, deliver_at=deliver_at, created_at=created_at,
                  items_total=money(items), delivery_fee=money(fee),
                  payment_method=self.rng.choice(("MBWAY", "CARD")),
                  delivery_code="%04d" % self.rng.randrange(10000), pickup_token=self.token(), lines=lines)
        o.charges.append(self.charge("ORDER", o.items_total + o.delivery_fee, created_at + timedelta(minutes=1)))
        return o

    def cancel(self, o: Order) -> bool:
        o.status = "CANCELLED"
        latest = o.deliver_at - timedelta(minutes=60)
        earliest = o.created_at + timedelta(minutes=2)
        at = earliest + (latest - earliest) * self.rng.random() if latest > earliest else earliest
        if at > self.end:
            return False
        o.charges.append(self.charge("REFUND", o.charges[0].amount, at))
        return True

    def deliver(self, o: Order, active: list[int]) -> bool:
        """Times the delivery backwards from when it arrives and gives it to a free courier."""
        if self.rng.random() < LATE_SHARE:
            delivered = o.deliver_at + _minutes(self.rng, 10, 25)
        else:
            delivered = o.deliver_at + _minutes(self.rng, -8, 4)
        picked = delivered - _minutes(self.rng, 5, 12)
        assigned = picked - _minutes(self.rng, 2, 6)
        ready = assigned - _minutes(self.rng, 0, 3)
        if delivered > self.end or ready <= o.created_at:
            return False
        # Margin for the rental around the delivery, kept clear of the courier's real activity.
        margin_from, margin_to = assigned - timedelta(minutes=20), delivered + timedelta(minutes=10)
        candidates = [c for c in self.users["COURIER"]
                      if c != o.customer_id  # couriers are also customers: never their own order
                      and self.couriers.free(c, assigned, delivered)
                      and self.real_couriers.free(c, margin_from, margin_to)]
        if not candidates:
            return False
        working = [c for c in candidates if c in active]
        courier = self.rng.choice(working if working and self.rng.random() < BUSY_COURIER_PREFERENCE
                                  else candidates)
        if courier not in active:
            active.append(courier)
        self.couriers.add(courier, assigned, delivered)
        o.courier_id, o.ready_at, o.assigned_at, o.picked_up_at, o.delivered_at = (
            courier, ready, assigned, picked, delivered)

        if self.users["OPERATOR"] and self.rng.random() < CUSTOMER_ABSENT_SHARE:
            o.incident_kind = "CUSTOMER_ABSENT"
            o.incident_description = "O cliente não atende o telemóvel nem está no local."
            o.incident_at = delivered - timedelta(minutes=2)
            o.assisted_by = self.rng.choice(self.users["OPERATOR"])
            o.assistance_reason = "Cliente ausente; entrega confirmada pela assistência e deixada na receção."
            o.assisted_at = delivered
        if self.rng.random() < TIPPED_SHARE:
            at = delivered + _minutes(self.rng, 1, 30)
            if at <= self.end:
                o.tip = money(Decimal("0.50") * self.rng.randint(1, 4))
                o.charges.append(self.charge("TIP", o.tip, at))
        if self.rng.random() < RATED_SHARE:
            at = delivered + _minutes(self.rng, 5, 180)
            if at <= self.end:
                stars = self.rng.choices([s for s, _ in STARS], [w for _, w in STARS])[0]
                o.rating, o.rated_at = stars, at
                o.rating_comment = self.rng.choice(COMMENTS[stars]) if self.rng.random() < 0.3 else None
        return True

    def orders_of(self, day: date) -> list[Order]:
        result = []
        count = round(ORDERS_PER_WEEKDAY * self.rng.uniform(1 - ORDERS_SPREAD, 1 + ORDERS_SPREAD))
        drafts = []
        for _ in range(count):
            dinner = self.rng.random() >= LUNCH_SHARE
            o = self.order(day, dinner)
            if o is not None and o.created_at <= self.end and o.created_at >= self.start:
                drafts.append((dinner, o))
        for dinner in (False, True):
            active: list[int] = []
            for _, o in sorted((d for d in drafts if d[0] == dinner), key=lambda d: d[1].deliver_at):
                if self.rng.random() < CANCELLED_SHARE:
                    kept = self.cancel(o)
                else:
                    kept = self.deliver(o, active)
                if kept:
                    result.append(o)
        return result

    # Rentals.

    def rentals_for(self, courier: int, deliveries: list[Order]) -> list[Rental]:
        """Groups a courier's deliveries of one meal into rentals within the limit, a few running over."""
        limit = timedelta(minutes=self.usage["max_rental_minutes"])
        rentals = []
        groups: list[list[Order]] = []
        for o in sorted(deliveries, key=lambda o: o.assigned_at):
            if groups:
                group = groups[-1]
                start = group[0].assigned_at - timedelta(minutes=15)
                if (o.delivered_at + timedelta(minutes=8) - start <= limit
                        and o.assigned_at - group[-1].delivered_at <= MAX_GAP_IN_RENTAL
                        and self.real_couriers.free(courier, start, o.delivered_at + timedelta(minutes=8))):
                    group.append(o)
                    continue
            groups.append([o])
        previous_end = None
        for i, group in enumerate(groups):
            started = group[0].assigned_at - _minutes(self.rng, 5, 15)
            if previous_end is not None:
                started = max(started, previous_end)
            ended = min(group[-1].delivered_at + _minutes(self.rng, 2, 8), self.end)
            if i + 1 < len(groups):  # returned before the next rental starts
                ended = min(ended, group[-1].delivered_at + (groups[i + 1][0].assigned_at - group[-1].delivered_at) / 2)
            if self.rng.random() < OVERTIME_SHARE:
                over = started + limit + _minutes(self.rng, 1, 40)
                next_start = (groups[i + 1][0].assigned_at - timedelta(minutes=16) if i + 1 < len(groups)
                              else over)
                if over <= self.end and over <= next_start and self.real_couriers.free(courier, ended, over):
                    ended = max(ended, over)
            ebikes = [e for e in self.s["ebikes"] if self.ebikes.free(e["id"], started, ended)]
            if not ebikes:
                for o in group:  # no e-bike free: these deliveries do not happen
                    o.status = "DROPPED"
                continue
            ebike = self.rng.choice(ebikes)
            self.ebikes.add(ebike["id"], started, ended)
            previous_end = ended
            r = Rental(courier, ebike["id"], ebike["code"], self.rng.choice(self.s["stations"])["id"],
                       self.rng.choice(self.s["stations"])["id"], started, ended, self.usage["max_rental_minutes"])
            deposit = Decimal(self.usage["deposit"])
            r.charges.append(self.charge("DEPOSIT", deposit, started))
            r.charges.append(self.charge("DEPOSIT_REFUND", deposit, ended))
            due = overtime_charge(ended - started, self.usage["max_rental_minutes"],
                                  self.usage["overtime_block_minutes"], Decimal(self.usage["overtime_block_price"]))
            if due > 0:
                r.charges.append(self.charge("OVERTIME", due, ended))
            rentals.append(r)
        return rentals

    # Tickets.

    def ticket(self, day: date) -> Ticket | None:
        if not self.users["TECHNICIAN"]:
            return None
        opened = datetime.combine(day, time(8), LISBON) + _minutes(self.rng, 0, 12 * 60)
        severity = "CRITICAL" if self.rng.random() < CRITICAL_SHARE else "NORMAL"
        deadline = sla_deadline(opened, severity, self.usage["sla_normal_hours"], self.usage["sla_critical_hours"])
        sla = deadline - opened
        if self.rng.random() < WITHIN_SLA_SHARE:
            closed = opened + sla * self.rng.uniform(0.15, 0.95)
        else:
            closed = deadline + _minutes(self.rng, 20, 6 * 60)
        closed = closed.replace(microsecond=0)
        if closed > self.end:
            return None
        ebikes = [e for e in self.s["ebikes"] if self.ebikes.free(e["id"], opened, closed)]
        if not ebikes:
            return None
        ebike = self.rng.choice(ebikes)
        self.ebikes.add(ebike["id"], opened, closed)
        description, intervention = self.rng.choice(TICKETS[severity])
        return Ticket(ebike["id"], ebike["code"], severity, description, self.rng.choice(SOURCES), opened,
                      deadline, self.rng.choice(self.users["TECHNICIAN"]), closed, intervention)

    # Payouts.

    def payouts(self, delivered: list[Order]) -> list[PayoutRun]:
        runs = []
        if not self.users["MANAGER"]:
            return runs
        # Weeks paid for real, and weeks with real deliveries left to pay: both stay out of reach.
        paid = set(self.s.get("paid_weeks", ())) | set(self.s.get("unpaid_real_weeks", ()))
        monday = self.start.date()
        while True:
            generated_at = datetime.combine(monday + timedelta(days=7), time(9), LISBON)
            if generated_at > self.end:
                return runs
            if monday.isoformat() not in paid:
                start = datetime.combine(monday, time(0), LISBON)
                week = [o for o in delivered if start <= o.delivered_at < start + timedelta(days=7)]
                by_courier: dict[int, list[Order]] = {}
                for o in week:
                    by_courier.setdefault(o.courier_id, []).append(o)
                payouts = []
                for courier in sorted(by_courier):
                    orders = by_courier[courier]
                    fees = sum((o.delivery_fee for o in orders), Decimal("0.00"))
                    tips = sum((o.tip for o in orders), Decimal("0.00"))
                    payouts.append(CourierPayout(courier, len(orders), money(fees), money(tips), money(fees + tips),
                                                 [o.pickup_token for o in orders]))
                if payouts:
                    runs.append(PayoutRun(monday, monday + timedelta(days=6), generated_at,
                                          self.rng.choice(self.users["MANAGER"]), payouts))
            monday += timedelta(days=7)

    def run(self) -> History:
        tickets = []
        for day in self.days():
            if self.rng.random() < TICKET_PER_DAY:
                t = self.ticket(day)
                if t is not None:
                    tickets.append(t)
        orders, rentals = [], []
        for day in self.days():
            if not is_service_day(day):
                continue
            todays = self.orders_of(day)
            for dinner in (False, True):
                meal = [o for o in todays if o.status == "DELIVERED"
                        and (o.deliver_at.astimezone(LISBON).time() >= time(16)) == dinner]
                for courier in sorted({o.courier_id for o in meal}):
                    rentals += self.rentals_for(courier, [o for o in meal if o.courier_id == courier])
            orders += [o for o in todays if o.status != "DROPPED"]
        delivered = [o for o in orders if o.status == "DELIVERED"]
        return History(self.start, self.end, orders, rentals, tickets, self.payouts(delivered))


def generate(snapshot: dict, end: datetime, seed: int) -> History:
    """The synthetic history of the window ending at the end instant."""
    return _Generator(snapshot, end, seed).run()


def main(argv=None) -> None:
    """generate.py --snapshot FILE|- [--end ISO-8601] [--seed N]: the SQL that loads the history, on stdout."""
    import argparse
    import json
    import sys

    from render import render_sql

    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--snapshot", required=True, help="the JSON of snapshot.sql, or - for stdin")
    parser.add_argument("--end", help="end instant, ISO-8601 with offset (default: now)")
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args(argv)
    text = sys.stdin.read() if args.snapshot == "-" else open(args.snapshot, encoding="utf-8").read()
    end = datetime.fromisoformat(args.end) if args.end else datetime.now(LISBON).replace(microsecond=0)
    if end.tzinfo is None:
        parser.error("--end needs an offset, e.g. 2026-12-16T12:40:00+00:00")
    sys.stdout.write(render_sql(generate(json.loads(text), end, args.seed)))


if __name__ == "__main__":
    main()
