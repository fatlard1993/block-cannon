package justfatlard.block_cannon;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Cannons aboard a ship under way, where a Big Boats that can tell a shot from its own ship is installed. */
final class Aboard {
	private Aboard() {}

	private static final String BIG_BOATS = "big-boats-justfatlard";
	private static final String LETS_SHOTS_LEAVE = "1.9.0";
	private static final boolean WORKS = works();

	private static boolean works() {
		return FabricLoader.getInstance().getModContainer(BIG_BOATS).map(mod -> {
			try {
				return mod.getMetadata().getVersion().compareTo(Version.parse(LETS_SHOTS_LEAVE)) >= 0;
			} catch (VersionParsingException e) {
				return false;
			}
		}).orElse(false);
	}

	/** Whether a block's place is one no world has, which is where a ship under way keeps hers. */
	static boolean atSea(ServerLevel level, BlockPos pos) {
		return level.isOutsideBuildHeight(pos);
	}

	/** Where a cannon at sea is, or null once its ship has docked, gone, or lost it. */
	static @Nullable Berth berth(ServerLevel level, CannonBlockEntity cannon) {
		return WORKS ? ShipsDeck.berth(level, cannon) : null;
	}

	/** Which way the side a shot struck faces: a ship's sides turn with her. */
	static Vec3 face(ServerLevel level, BlockHitResult struck) {
		Vec3 face = struck.getDirection().getUnitVec3();
		return WORKS && atSea(level, struck.getBlockPos()) ? ShipsDeck.face(level, struck.getBlockPos(), face) : face;
	}

	/** What a spray meets first on its way there: {@code found} in the world, or the side of a ship under way. */
	static BlockHitResult between(ServerLevel level, CannonShot spray, Vec3 from, Vec3 to, BlockHitResult found) {
		return WORKS ? ShipsDeck.between(level, spray, from, to, found) : found;
	}
}
