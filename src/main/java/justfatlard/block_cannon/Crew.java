package justfatlard.block_cannon;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Who is at which cannon, and the cannons with something to do. Every other cannon costs nothing. */
public final class Crew {
	private Crew() {}

	private static final Map<UUID, CannonBlockEntity> AT = new HashMap<>();
	private static final Set<CannonBlockEntity> WORKING = new LinkedHashSet<>();

	static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (WORKING.isEmpty()) return;
			for (CannonBlockEntity cannon : List.copyOf(WORKING)) {
				boolean more = !cannon.isRemoved() && cannon.getLevel() instanceof ServerLevel level && cannon.work(level);
				if (!more) WORKING.remove(cannon);
			}
		});
		// A cannon whose land comes back looks to its barrel once: one that is still there is left as it is.
		ServerChunkEvents.FULL_CHUNK_STATUS_CHANGE.register((level, chunk, was, now) -> {
			if (!now.isOrAfter(was)) return;
			for (BlockEntity each : chunk.getBlockEntities().values()) if (each instanceof CannonBlockEntity cannon) wake(cannon);
		});
		// A gunner's punch is the match, so it breaks nothing and hurts nobody.
		AttackBlockCallback.EVENT.register((player, level, hand, pos, side) ->
			AT.containsKey(player.getUUID()) && !level.isClientSide() ? InteractionResult.FAIL : InteractionResult.PASS);
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
			AT.containsKey(player.getUUID()) && !level.isClientSide() ? InteractionResult.FAIL : InteractionResult.PASS);
		// What is in a gunner's hand goes into the cannon wherever they are looking, so reloading does not spoil the aim.
		UseItemCallback.EVENT.register(Crew::packs);
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			BlockState clicked = level.getBlockState(hit.getBlockPos());
			if (clicked.getBlock() instanceof CannonBlock || clicked.getMenuProvider(level, hit.getBlockPos()) != null) return InteractionResult.PASS;
			return packs(player, level, hand);
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			CannonBlockEntity cannon = AT.get(handler.getPlayer().getUUID());
			if (cannon != null) cannon.letGo();
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			AT.clear();
			WORKING.clear();
		});
	}

	private static InteractionResult packs(Player player, Level level, InteractionHand hand) {
		if (!(player instanceof ServerPlayer gunner)) return InteractionResult.PASS;
		CannonBlockEntity cannon = AT.get(gunner.getUUID());
		if (cannon == null) return InteractionResult.PASS;
		boolean meant = hand == InteractionHand.MAIN_HAND ? cannon.packFromAim(gunner, gunner.getMainHandItem()) : cannon.packedNow(gunner);
		return meant ? InteractionResult.FAIL : InteractionResult.PASS;
	}

	static void wake(CannonBlockEntity cannon) {
		// Loaded off the server's thread, a cannon would be added while another is at work.
		if (cannon.getLevel() instanceof ServerLevel level) {
			if (level.getServer().isSameThread()) WORKING.add(cannon);
			else level.getServer().execute(() -> WORKING.add(cannon));
		}
	}

	/** Puts a player at a cannon, off any other they were at. */
	static boolean take(ServerPlayer player, CannonBlockEntity cannon) {
		if (player.isSpectator()) return false;
		CannonBlockEntity other = AT.get(player.getUUID());
		if (other != null) other.letGo();
		AT.put(player.getUUID(), cannon);
		wake(cannon);
		return true;
	}

	static void left(ServerPlayer player) {
		AT.remove(player.getUUID());
	}

	/** A player's punch, wherever it was aimed. */
	public static void punched(ServerPlayer player) {
		CannonBlockEntity cannon = AT.get(player.getUUID());
		if (cannon != null) cannon.punched(player);
	}
}
