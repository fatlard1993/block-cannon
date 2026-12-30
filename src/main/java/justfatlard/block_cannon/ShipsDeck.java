package justfatlard.block_cannon;

import justfatlard.big_boats.ship.MultiBlockShipEntity;
import justfatlard.big_boats.ship.ShotsAtSea;
import justfatlard.big_boats.ship.sea.AtSea;
import justfatlard.big_boats.ship.sea.Hold;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** All that names Big Boats' own classes; reached only through {@link Aboard}. */
final class ShipsDeck {
	private ShipsDeck() {}

	static @Nullable Berth berth(ServerLevel level, CannonBlockEntity cannon) {
		BlockPos pos = cannon.getBlockPos();
		Hold hold = AtSea.at(level, pos);
		// A stretch is handed on to the next ship to sail, so the place alone does not say it is still hers.
		if (hold == null || level.getBlockEntity(pos) != cannon) return null;
		Vec3 up = CannonBlockEntity.pivotOf(pos);
		Vec3 pivot = AtSea.toWorld(level, up.x, up.y, up.z);
		if (pivot == null) return null;
		MultiBlockShipEntity ship = hold.ship();
		return new Berth(pivot, (float) Math.toDegrees(ship.getYawRadians()), new Vec3(ship.velocityX(), 0, ship.velocityZ()),
			shot -> ShotsAtSea.leaving(shot, ship));
	}

	static Vec3 face(ServerLevel level, BlockPos struck, Vec3 face) {
		Hold hold = AtSea.at(level, struck);
		return hold == null ? face : face.yRot(-hold.ship().getYawRadians());
	}

	static BlockHitResult between(ServerLevel level, CannonShot spray, Vec3 from, Vec3 to, BlockHitResult found) {
		return ShotsAtSea.clip(level, new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, spray), found, spray);
	}
}
