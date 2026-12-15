"""The business rules the synthetic history follows, mirroring the Java ones (BR5, BR9, BR13, BR16)."""

from datetime import date, datetime, timedelta
from decimal import ROUND_HALF_UP, Decimal

CENT = Decimal("0.01")


def money(value) -> Decimal:
    """Rounds to cents, half up, like the backend."""
    return Decimal(value).quantize(CENT, rounding=ROUND_HALF_UP)


def overtime_charge(used: timedelta, max_minutes: int, block_minutes: int, block_price: Decimal) -> Decimal:
    """BR5, as Overtime.charge: whole seconds over the limit, a started block counts."""
    over = int(used.total_seconds()) - max_minutes * 60
    if over <= 0:
        return money(0)
    block = block_minutes * 60
    return money(block_price * ((over + block - 1) // block))


def delivery_fee(location_kind: str, campus_fee: Decimal, address_fee: Decimal) -> Decimal:
    """BR13: the fee depends on the zone of the delivery location."""
    return campus_fee if location_kind == "CAMPUS" else address_fee


def sla_deadline(opened_at: datetime, severity: str, normal_hours: int, critical_hours: int) -> datetime:
    """BR9: a critical ticket has the shorter SLA."""
    return opened_at + timedelta(hours=critical_hours if severity == "CRITICAL" else normal_hours)


def is_service_day(day: date) -> bool:
    """BR16: the service runs Monday to Friday."""
    return day.weekday() < 5
