"""Unit tests of the simulated fleet. Run with: python -m unittest (in simulator/)."""

import random
import unittest

import simulator

BR1_MIN_BATTERY = 20
WARM_UP_READINGS = 720  # 1 h at 5 s per reading: the starting batteries no longer matter
READINGS = 5000


class FleetBatteryTest(unittest.TestCase):
    """The fleet has to stay usable however long the simulator runs (BR1 hides bikes below 20 %)."""

    @classmethod
    def setUpClass(cls):
        rng = random.Random(1134)
        fleet = simulator.make_fleet(rng)
        cls.usable = []
        for reading in range(WARM_UP_READINGS + READINGS):
            for bike in fleet.values():
                simulator.step(bike, rng)
            if reading >= WARM_UP_READINGS:
                cls.usable.append(sum(b["battery"] >= BR1_MIN_BATTERY for b in fleet.values()))

    def test_most_of_the_fleet_stays_above_the_minimum_battery(self):
        self.assertGreaterEqual(sum(self.usable) / len(self.usable), simulator.FLEET_SIZE * 0.8)

    def test_the_fleet_never_runs_out_of_usable_bikes(self):
        self.assertGreaterEqual(min(self.usable), simulator.FLEET_SIZE // 3)

    def test_some_bikes_still_drop_below_the_minimum_battery(self):
        self.assertLess(min(self.usable), simulator.FLEET_SIZE)


if __name__ == "__main__":
    unittest.main()
