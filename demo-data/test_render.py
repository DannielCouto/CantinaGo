"""Tests of the SQL that loads the history: one transaction, cleanup first, every row marked."""

import json
import re
import unittest
from datetime import date, datetime, timezone
from decimal import Decimal
from pathlib import Path

from generate import LISBON, generate
from render import cleanup_sql, render_sql, sql_literal

HERE = Path(__file__).parent
SNAPSHOT = json.loads((HERE / "testdata" / "snapshot.json").read_text(encoding="utf-8"))
MARKED = ("orders", "charges", "rentals", "tickets", "payout_runs")


class RenderTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.history = generate(SNAPSHOT, datetime(2026, 12, 16, 12, 40, tzinfo=LISBON), 42)
        cls.sql = render_sql(cls.history)

    def test_wrapped_in_one_transaction(self):
        self.assertTrue(self.sql.startswith("BEGIN;"))
        self.assertTrue(self.sql.rstrip().endswith("COMMIT;"))
        self.assertEqual(len(re.findall(r"^BEGIN;", self.sql, re.M)), 1)
        self.assertEqual(len(re.findall(r"^COMMIT;", self.sql, re.M)), 1)

    def test_cleanup_before_inserts_and_in_order(self):
        positions = [self.sql.index(s) for s in (
            "UPDATE orders SET payout_id = NULL",
            "DELETE FROM payout_runs",
            "DELETE FROM charges",
            "DELETE FROM problem_reports",
            "DELETE FROM orders",
            "DELETE FROM rentals",
            "DELETE FROM tickets",
            "INSERT INTO ")]
        self.assertEqual(positions, sorted(positions))

    def test_cleanup_reports_real_rows_removed(self):
        self.assertEqual(len(re.findall(r"AS removed_real_rows", cleanup_sql())), 3)

    def test_every_marked_insert_sets_demo_data(self):
        inserts = re.findall(r"INSERT INTO (\w+) \(([^)]*)\)\s*VALUES \((.*?)\);$", self.sql, re.M | re.S)
        self.assertTrue(inserts)
        for table, columns, values in inserts:
            if table in MARKED:
                self.assertEqual(columns.split(", ")[-1], "demo_data", table)
                self.assertTrue(values.endswith("TRUE"), table)

    def test_row_counts_match_history(self):
        h = self.history
        self.assertEqual(self.sql.count("INSERT INTO orders "), len(h.orders))
        self.assertEqual(self.sql.count("INSERT INTO order_lines "), sum(len(o.lines) for o in h.orders))
        self.assertEqual(self.sql.count("INSERT INTO rentals "), len(h.rentals))
        self.assertEqual(self.sql.count("INSERT INTO tickets "), len(h.tickets))
        self.assertEqual(self.sql.count("INSERT INTO charges "),
                         sum(len(o.charges) for o in h.orders) + sum(len(r.charges) for r in h.rentals))
        self.assertEqual(self.sql.count("INSERT INTO payout_runs "), len(h.payout_runs))
        self.assertEqual(self.sql.count("INSERT INTO courier_payouts "),
                         sum(len(r.payouts) for r in h.payout_runs))

    def test_line_positions_start_at_zero(self):
        # Order.lines is an @OrderColumn list: Hibernate reads position as the 0-based index, so a gap
        # at 0 is a null line and the customer's order list fails.
        positions = re.findall(r"INSERT INTO order_lines \(order_id, position, [^)]*\) VALUES "
                               r"\(currval\(pg_get_serial_sequence\('orders', 'id'\)\), (\d+),",
                               self.sql)
        self.assertEqual(len(positions), sum(len(o.lines) for o in self.history.orders))
        first = self.history.orders[0]
        self.assertEqual(positions[:len(first.lines)], [str(i) for i in range(len(first.lines))])

    def test_no_explicit_ids(self):
        for columns in re.findall(r"INSERT INTO \w+ \(([^)]*)\)", self.sql):
            self.assertNotIn("id", columns.split(", "))

    def test_literal_quotes(self):
        self.assertEqual(sql_literal("d'Ávila"), "'d''Ávila'")
        self.assertEqual(sql_literal(None), "NULL")
        self.assertEqual(sql_literal(True), "TRUE")
        self.assertEqual(sql_literal(Decimal("1.50")), "1.50")
        self.assertEqual(sql_literal(7), "7")
        self.assertEqual(sql_literal(date(2026, 12, 7)), "'2026-12-07'")
        self.assertEqual(sql_literal(datetime(2026, 12, 7, 9, 0, tzinfo=timezone.utc)), "'2026-12-07T09:00:00+00:00'")

    def test_snapshot_excludes_k6_accounts(self):
        snapshot = (HERE / "snapshot.sql").read_text(encoding="utf-8")
        self.assertIn("!~ '^k6-'", snapshot)
        self.assertIn("NOT r.demo_data", snapshot)
        self.assertIn("NOT o.demo_data", snapshot)
        self.assertIn("NOT t.demo_data", snapshot)
        self.assertIn("'unpaid_real_weeks'", snapshot)


if __name__ == "__main__":
    unittest.main()
