"""Boundary tests of the business rules the demo data must follow (same values as the Java rules)."""

import unittest
from datetime import date, datetime, timedelta, timezone
from decimal import Decimal

from rules import delivery_fee, is_service_day, overtime_charge, sla_deadline

PRICE = Decimal("0.50")


class OvertimeTest(unittest.TestCase):
    """BR5, same as Overtime.charge."""

    def test_overtime_zero_at_limit(self):
        self.assertEqual(overtime_charge(timedelta(minutes=120), 120, 15, PRICE), Decimal("0.00"))

    def test_overtime_one_block_one_second_over(self):
        self.assertEqual(overtime_charge(timedelta(minutes=120, seconds=1), 120, 15, PRICE), Decimal("0.50"))

    def test_overtime_ignores_subsecond(self):
        self.assertEqual(overtime_charge(timedelta(minutes=120, microseconds=900000), 120, 15, PRICE),
                         Decimal("0.00"))

    def test_overtime_full_block_still_one(self):
        self.assertEqual(overtime_charge(timedelta(minutes=135), 120, 15, PRICE), Decimal("0.50"))

    def test_overtime_second_block(self):
        self.assertEqual(overtime_charge(timedelta(minutes=135, seconds=1), 120, 15, PRICE), Decimal("1.00"))


class DeliveryFeeTest(unittest.TestCase):
    """BR13."""

    def test_fee_campus(self):
        self.assertEqual(delivery_fee("CAMPUS", Decimal("1.50"), Decimal("2.50")), Decimal("1.50"))

    def test_fee_address(self):
        self.assertEqual(delivery_fee("ADDRESS", Decimal("1.50"), Decimal("2.50")), Decimal("2.50"))


class SlaTest(unittest.TestCase):
    """BR9."""

    OPENED = datetime(2026, 12, 1, 10, 0, tzinfo=timezone.utc)

    def test_sla_normal(self):
        self.assertEqual(sla_deadline(self.OPENED, "NORMAL", 24, 4), self.OPENED + timedelta(hours=24))

    def test_sla_critical(self):
        self.assertEqual(sla_deadline(self.OPENED, "CRITICAL", 24, 4), self.OPENED + timedelta(hours=4))


class ServiceDayTest(unittest.TestCase):
    """BR16: Monday to Friday."""

    def test_service_day_monday_true(self):
        self.assertTrue(is_service_day(date(2026, 12, 14)))

    def test_service_day_friday_true(self):
        self.assertTrue(is_service_day(date(2026, 12, 18)))

    def test_service_day_saturday_false(self):
        self.assertFalse(is_service_day(date(2026, 12, 19)))

    def test_service_day_sunday_false(self):
        self.assertFalse(is_service_day(date(2026, 12, 20)))


if __name__ == "__main__":
    unittest.main()
