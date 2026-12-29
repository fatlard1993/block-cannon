package justfatlard.block_cannon;

/**
 * How far a charge throws a block. Plain numbers with none of the game in them: a shot in the air
 * moves as a thrown snowball does, which is what every client works out for itself between updates.
 */
public final class Ballistics {
	private Ballistics() {}

	/** What the game takes off a thrown thing's climb each tick, and what the air leaves it. */
	public static final double GRAVITY = 0.03;
	public static final double DRAG = 0.99;

	/** The most gunpowder one shot takes. */
	public static final int MOST_POWDER = 8;

	private static final double SLOWEST = 0.7;
	private static final double FASTEST = 2.8;

	/** How fast a shot leaves the barrel, in blocks a tick. */
	public static double speed(int powder) {
		int packed = Math.clamp(powder, 1, MOST_POWDER);
		return SLOWEST + (FASTEST - SLOWEST) * (packed - 1) / (MOST_POWDER - 1);
	}

	/** How hard a shot hits for its powder: half as hard as named at one, half as hard again at the most. */
	public static double force(int powder) {
		int packed = Math.clamp(powder, 1, MOST_POWDER);
		return 0.5 + (double) (packed - 1) / (MOST_POWDER - 1);
	}

	/** Which way a barrel points, from the game's yaw and pitch in degrees: x, y, z, one block long. */
	public static double[] direction(double yaw, double pitch) {
		double turn = Math.toRadians(yaw);
		double tilt = Math.toRadians(pitch);
		return new double[] {-Math.sin(turn) * Math.cos(tilt), -Math.sin(tilt), Math.cos(turn) * Math.cos(tilt)};
	}

	/** How far off a shot comes down to the height it left at, over open ground. */
	public static double range(double speed, double pitch) {
		double across = speed * Math.cos(Math.toRadians(pitch));
		double up = -speed * Math.sin(Math.toRadians(pitch));
		double x = 0;
		double y = 0;
		for (int tick = 0; tick < 2000; tick++) {
			up = (up - GRAVITY) * DRAG;
			across *= DRAG;
			if (y + up <= 0) return up >= 0 ? x : x + across * (y / -up);
			x += across;
			y += up;
		}
		return x;
	}

	/** Brings an angle round towards another the short way, by no more than a step: a barrel has weight. */
	public static float turn(float from, float to, float step) {
		float gap = wrap(to - from);
		return wrap(from + Math.clamp(gap, -step, step));
	}

	/** The same angle, from -180 up to 180. */
	public static float wrap(float degrees) {
		float turned = degrees % 360F;
		if (turned >= 180F) turned -= 360F;
		if (turned < -180F) turned += 360F;
		return turned;
	}

	/**
	 * Where a line from inside a one-block cell leaves it: how far along, for a start given from the
	 * cell's lowest corner. A shot sets out from there, so the cannon is never in its own way.
	 */
	public static double exit(double x, double y, double z, double[] way) {
		double[] at = {x, y, z};
		double nearest = Double.POSITIVE_INFINITY;
		for (int axis = 0; axis < 3; axis++) {
			if (Math.abs(way[axis]) < 1.0E-9) continue;
			double wall = way[axis] > 0 ? 1 : 0;
			nearest = Math.min(nearest, (wall - at[axis]) / way[axis]);
		}
		return nearest;
	}
}
