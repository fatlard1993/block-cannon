package justfatlard.block_cannon;

import java.util.function.Consumer;
import net.minecraft.world.phys.Vec3;

/**
 * Where a cannon really is. One aboard a ship under way keeps a place of its own far above the world,
 * while its barrel, its gunner and its shots are down on her deck.
 *
 * @param pivot where the barrel turns, in the world
 * @param turned how far round the mount has been carried from the way its block faces, in degrees
 * @param drift how far what it stands on moves in a tick, which a shot takes along with it
 * @param leaving told of each shot as it goes, so what the cannon stands on does not stop it
 */
record Berth(Vec3 pivot, float turned, Vec3 drift, Consumer<CannonShot> leaving) {
	static Berth ashore(Vec3 pivot) {
		return new Berth(pivot, 0, Vec3.ZERO, shot -> {});
	}
}
