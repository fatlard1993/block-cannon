package justfatlard.block_cannon;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BallisticsTest {
	@Test
	void everyGunpowderThrowsFurther() {
		double last = 0;
		for (int powder = 1; powder <= Ballistics.MOST_POWDER; powder++) {
			double range = Ballistics.range(Ballistics.speed(powder), -45);
			assertTrue(range > last + 3, powder + " gunpowder goes " + range + ", after " + last);
			last = range;
		}
	}

	@Test
	void theWeakestIsALobAndTheStrongestCrossesABay() {
		assertEquals(14, Ballistics.range(Ballistics.speed(1), -45), 3);
		assertEquals(135, Ballistics.range(Ballistics.speed(Ballistics.MOST_POWDER), -45), 25);
	}

	@Test
	void aChargeOutsideTheBarrelCountsAsTheNearestThatFits() {
		assertEquals(Ballistics.speed(1), Ballistics.speed(0));
		assertEquals(Ballistics.speed(Ballistics.MOST_POWDER), Ballistics.speed(99));
	}

	@Test
	void forceRunsFromHalfToHalfAgain() {
		assertEquals(0.5, Ballistics.force(1), 1.0E-9);
		assertEquals(1.5, Ballistics.force(Ballistics.MOST_POWDER), 1.0E-9);
	}

	@Test
	void directionsAreTheGamesOwn() {
		assertArrayEquals(new double[] {0, 0, 1}, Ballistics.direction(0, 0), 1.0E-9);
		assertArrayEquals(new double[] {-1, 0, 0}, Ballistics.direction(90, 0), 1.0E-9);
		assertArrayEquals(new double[] {0, 1, 0}, Ballistics.direction(0, -90), 1.0E-9);
	}

	@Test
	void theBarrelTurnsTheShortWayAndNoFasterThanItsStep() {
		assertEquals(179, Ballistics.turn(170, -170, 9), 1.0E-4);
		assertEquals(-172, Ballistics.turn(179, -170, 9), 1.0E-4);
		assertEquals(5, Ballistics.turn(0, 5, 9), 1.0E-4);
	}

	@Test
	void anAimedShotGoesThroughWhatItWasAimedAt() {
		double speed = Ballistics.speed(4);
		for (double[] mark : new double[][] {{8, 0}, {20, -3}, {32, 1}, {30, 6}}) {
			double pitch = Ballistics.aim(speed, mark[0], mark[1]);
			assertEquals(mark[1], Ballistics.height(speed, pitch, mark[0]), 0.01, "aimed at " + mark[0] + " across");
		}
		assertTrue(Ballistics.aim(speed, 20, 0) > -20, "a lob, where a flat shot would do");
	}

	@Test
	void whatIsOutOfReachHasNoAim() {
		assertTrue(Double.isNaN(Ballistics.aim(Ballistics.speed(1), 60, 0)));
	}

	@Test
	void aShotSetsOutFromTheEdgeOfItsOwnBlock() {
		assertEquals(0.5, Ballistics.exit(0.5, 0.8125, 0.5, Ballistics.direction(0, 0)), 1.0E-9);
		assertEquals(0.1875, Ballistics.exit(0.5, 0.8125, 0.5, Ballistics.direction(0, -90)), 1.0E-9);
		assertEquals(0.8125, Ballistics.exit(0.5, 0.8125, 0.5, Ballistics.direction(0, 90)), 1.0E-9);
	}
}
