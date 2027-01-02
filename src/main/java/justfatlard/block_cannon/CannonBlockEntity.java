package justfatlard.block_cannon;

import java.util.ArrayDeque;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What is packed in a cannon, where it points, and who answers for what it fires. It works only while
 * somebody is at it, its fuse burns or its barrel is still settling: see {@link Crew}.
 */
public final class CannonBlockEntity extends BlockEntity implements WorldlyContainer {
	private static final int POWDER = 0;
	private static final int LOAD = 1;
	private static final int[] BOTH = {POWDER, LOAD};

	/** Where the barrel turns, up the block. */
	static final double PIVOT = 13 / 16.0;
	/** The most a barrel comes round in a tick, in degrees: a quick look round, and it has to follow. */
	private static final float SWING = 9;
	private static final int FUSE_TICKS = 10;
	private static final int RELOAD_TICKS = 20;
	/** How far from the barrel its gunner may stand. */
	private static final double ARMS_LENGTH = 3.5;
	/** Ticks a gunner aboard may be behind their cannon: the server has them where her deck was a round trip ago. Pandorical allows a click on her as many. */
	private static final int LATE = 10;

	private final NonNullList<ItemStack> packed = NonNullList.withSize(2, ItemStack.EMPTY);
	/** The barrel's aim: its yaw measured from the way the mount faces, and its pitch. */
	private float yaw;
	private float pitch;
	/** Whoever last set, loaded or aimed it, whose shot it is when nobody is at it. */
	private @Nullable UUID answers;

	private @Nullable ServerPlayer gunner;
	private @Nullable Entity lighter;
	private int fuse;
	private long readyAt;
	private final Barrel barrel = new Barrel();
	private final LandingMark mark = new LandingMark();
	/** When its gunner last packed it without clicking on it. */
	private long packedAt = -1;
	/** Where the barrel turned over the last few ticks under way, oldest first. */
	private final ArrayDeque<Vec3> wake = new ArrayDeque<>();

	public CannonBlockEntity(BlockPos pos, BlockState state) {
		super(BlockCannon.CANNON_ENTITY, pos, state);
	}

	// --- At the cannon ---

	/** A click on it: packs powder, rams a load home, lights it, empties it, or takes hold of it. */
	void use(ServerPlayer player, ItemStack held) {
		answeredFor(player);
		if (held.is(Items.GUNPOWDER) && powder() < Ballistics.MOST_POWDER) {
			setItem(POWDER, new ItemStack(Items.GUNPOWDER, powder() + 1));
			held.consume(1, player);
			sound(SoundEvents.SAND.placeSound(), 0.8F, 0.7F + powder() * 0.08F);
			tell(player, contents());
			return;
		}
		if (held.is(Items.FLINT_AND_STEEL)) {
			if (light()) held.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
			else tell(player, whyNot());
			return;
		}
		if (load().isEmpty()) {
			Loads.Answer answer = Loads.accepts(held);
			if (answer == Loads.Answer.YES) {
				setItem(LOAD, held.copyWithCount(1));
				held.consume(1, player);
				sound(SoundEvents.CHAIN.placeSound(), 1.0F, 0.6F);
				tell(player, contents());
				return;
			}
			if (answer == Loads.Answer.KEEPSAKE) {
				tell(player, Component.translatable("block-cannon.keepsake"));
				return;
			}
		}
		if (held.isEmpty() && player.isShiftKeyDown()) {
			unpack(player);
			return;
		}
		if (gunner == player) return;
		if (gunner != null) {
			tell(player, Component.translatable("block-cannon.taken", gunner.getDisplayName()));
			return;
		}
		if (Crew.take(player, this)) {
			gunner = player;
			sound(SoundEvents.CHAIN.stepSound(), 1.0F, 0.6F);
			tell(player, Component.translatable("block-cannon.hold"));
		}
	}

	/**
	 * Its gunner uses what is in their hand without looking at the cannon, so the aim is kept: what goes in
	 * goes in, and what is meant for it but has no room stays in the hand. Whether it was meant for the cannon.
	 */
	boolean packFromAim(ServerPlayer player, ItemStack held) {
		boolean powder = held.is(Items.GUNPOWDER);
		if (!powder && Loads.accepts(held) == Loads.Answer.NO) return false;
		if (powder ? powder() < Ballistics.MOST_POWDER : load().isEmpty()) use(player, held);
		else tell(player, contents());
		packedAt = player.level().getGameTime();
		return true;
	}

	/** Whether the click that has just packed it is still being answered: the other hand is asked after the first. */
	boolean packedNow(ServerPlayer player) {
		return packedAt == player.level().getGameTime();
	}

	/** Takes back out what went in last: the load, then all the powder. */
	private void unpack(ServerPlayer player) {
		int slot = !load().isEmpty() ? LOAD : POWDER;
		ItemStack out = removeItemNoUpdate(slot);
		setChanged();
		if (out.isEmpty()) return;
		player.getInventory().placeItemBackInInventory(out, Prediction.SERVER_ONLY);
		sound(SoundEvents.CHAIN.hitSound(), 0.8F, 0.8F);
		tell(player, contents());
	}

	void answeredFor(ServerPlayer player) {
		if (player.getUUID().equals(answers)) return;
		answers = player.getUUID();
		setChanged();
	}

	private Component contents() {
		MutableComponent powder = Component.translatable("block-cannon.powder", powder(), Ballistics.MOST_POWDER);
		return load().isEmpty() ? powder : Component.translatable("block-cannon.packed", powder, load().getHoverName());
	}

	private Component whyNot() {
		return Component.translatable(powder() == 0 ? "block-cannon.needs_powder" : load().isEmpty() ? "block-cannon.needs_load" : "block-cannon.wait");
	}

	/** The gunner's punch: the fuse lit, or what it still wants. */
	void punched(ServerPlayer player) {
		if (light()) return;
		// Arms swing on while a button is held, and the fuse is already burning.
		if (fuse == 0 && level != null && level.getGameTime() >= readyAt) {
			sound(SoundEvents.DISPENSER_FAIL, 0.6F, 1.2F);
			tell(player, whyNot());
		}
	}

	/** Lights the fuse for nobody new: the shot is whoever's it was. Whether it took. */
	public boolean light() {
		return light(null);
	}

	/** Lights the fuse in somebody's name, a mob's as well as a player's. Whether it took. */
	public boolean light(@Nullable Entity by) {
		if (!(level instanceof ServerLevel server) || fuse > 0 || server.getGameTime() < readyAt) return false;
		if (powder() == 0 || load().isEmpty() || !Shots.room()) return false;
		fuse = FUSE_TICKS;
		lighter = by;
		sound(SoundEvents.TNT_PRIMED, 0.7F, 1.4F);
		Crew.wake(this);
		return true;
	}

	/** Points it, in the world's own yaw and pitch, for whoever has no eyes for it to follow: a pirate, a command. */
	public void aim(float worldYaw, float pitch) {
		this.yaw = Ballistics.wrap(worldYaw - heading());
		this.pitch = Math.clamp(pitch, -90F, 90F);
		setChanged();
		Crew.wake(this);
	}

	/** Turns it that way no faster than a gunner could, one tick of it. Whether it points there yet. */
	public boolean swing(float worldYaw, float pitch) {
		float to = Ballistics.wrap(worldYaw - heading());
		aim(Ballistics.wrap(Ballistics.turn(yaw, to, SWING) + heading()), Ballistics.turn(this.pitch, pitch, SWING));
		return Math.abs(Ballistics.wrap(yaw - to)) < 0.5F && Math.abs(this.pitch - pitch) < 0.5F;
	}

	/** Whether a player has hold of it. */
	public boolean held() {
		return gunner != null;
	}

	public float worldYaw() {
		return Ballistics.wrap(yaw + heading());
	}

	public float pitch() {
		return pitch;
	}

	/** The way the mount faces, in the world. */
	private float heading() {
		return getBlockState().getValue(CannonBlock.FACING).toYRot() + berth().turned();
	}

	/** Where it really is: aboard a ship under way, down on her deck. */
	private Berth berth() {
		Berth atSea = level instanceof ServerLevel server && Aboard.atSea(server, worldPosition) ? Aboard.berth(server, this) : null;
		return atSea != null ? atSea : Berth.ashore(pivotOf(worldPosition));
	}

	/** Where the barrel of a cannon on this block turns, for a block that is where it seems to be. */
	static Vec3 pivotOf(BlockPos pos) {
		return Vec3.atBottomCenterOf(pos).add(0, PIVOT, 0);
	}

	/** Where the barrel turns, in the world. */
	public Vec3 pivot() {
		return berth().pivot();
	}

	/** Who answers for a shot: whoever is at it, or whoever last was while they are here to answer. Null for nobody. */
	private @Nullable Entity answering(ServerLevel level) {
		if (gunner != null) return gunner;
		if (lighter != null) return lighter;
		return answers != null && level.getPlayerByUUID(answers) instanceof ServerPlayer player ? player : null;
	}

	// --- While it works ---

	/** One tick of work. Whether there is more to do. */
	boolean work(ServerLevel level) {
		boolean atSea = Aboard.atSea(level, worldPosition);
		// Its ship docked, went, or lost it: the cannon ashore, if there is one, is another block entity with a barrel of its own.
		if (atSea && Aboard.berth(level, this) == null) {
			letGo();
			barrel.remove();
			return false;
		}
		if (atSea) {
			wake.addLast(pivot());
			if (wake.size() > LATE) wake.removeFirst();
		}
		if (gunner != null && !stillThere(gunner, level)) letGo();
		if (gunner != null) follow(gunner);
		if (gunner != null && level.getGameTime() % 2 == 0) markLanding(level, gunner);
		if (fuse > 0) {
			Vec3 at = pivot().add(0, 0.35, 0);
			level.sendParticles(ParticleTypes.SMALL_FLAME, at.x, at.y, at.z, 2, 0.05, 0.05, 0.05, 0.01);
			if (--fuse == 0) fire(level);
		}
		boolean settling = barrel.pose(level, pivot(), worldYaw(), pitch, ((CannonBlock) getBlockState().getBlock()).wood(), components().get(DataComponents.TRIM), atSea);
		return atSea || gunner != null || fuse > 0 || settling;
	}

	private void markLanding(ServerLevel level, ServerPlayer player) {
		boolean packed = Config.get().landingMark && powder() > 0 && !load().isEmpty();
		mark.show(level, player, packed ? Shots.landing(level, load(), powder(), berth(), worldYaw(), pitch) : null);
	}

	private boolean stillThere(ServerPlayer player, ServerLevel level) {
		return player.isAlive() && !player.hasDisconnected() && player.level() == level && !player.isSpectator()
			&& !player.isShiftKeyDown() && (inReach(player, pivot()) || wake.stream().anyMatch(was -> inReach(player, was)));
	}

	private static boolean inReach(ServerPlayer player, Vec3 pivot) {
		return player.getEyePosition().distanceToSqr(pivot) <= ARMS_LENGTH * ARMS_LENGTH;
	}

	private void follow(ServerPlayer player) {
		float to = Ballistics.wrap(player.getYRot() - heading());
		float nextYaw = Ballistics.turn(yaw, to, SWING);
		float nextPitch = Ballistics.turn(pitch, player.getXRot(), SWING);
		if (nextYaw == yaw && nextPitch == pitch) return;
		// A clunk for every notch the barrel comes past, so its weight is heard.
		if ((int) Math.floor(nextYaw / 15) != (int) Math.floor(yaw / 15)) sound(SoundEvents.CHAIN.stepSound(), 0.4F, 0.5F);
		yaw = nextYaw;
		pitch = nextPitch;
		setChanged();
	}

	void letGo() {
		mark.remove();
		if (gunner == null) return;
		Crew.left(gunner);
		gunner = null;
	}

	/** The one way anything is fired, whoever lit it. */
	private void fire(ServerLevel level) {
		int charge = powder();
		ItemStack load = load().copy();
		if (charge == 0 || load.isEmpty()) return;
		Entity by = answering(level);
		if (!Shots.fire(level, by, load, charge, berth(), worldYaw(), pitch)) return;
		packed.set(POWDER, ItemStack.EMPTY);
		packed.set(LOAD, ItemStack.EMPTY);
		readyAt = level.getGameTime() + RELOAD_TICKS;
		barrel.kick();
		setChanged();
	}

	@Override
	public void setLevel(net.minecraft.world.level.Level level) {
		super.setLevel(level);
		if (level instanceof ServerLevel) Crew.wake(this);
	}

	@Override
	public void setRemoved() {
		super.setRemoved();
		letGo();
		barrel.remove();
	}

	private void sound(SoundEvent sound, float volume, float pitch) {
		if (level == null) return;
		Vec3 at = pivot();
		level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, volume, pitch);
	}

	private void sound(Optional<Holder<SoundEvent>> sound, float volume, float pitch) {
		sound.ifPresent(one -> sound(one.value(), volume, pitch));
	}

	private static void tell(ServerPlayer player, Component what) {
		player.sendOverlayMessage(what);
	}

	// --- What is packed in it, for hoppers and droppers too ---

	public int powder() {
		return packed.get(POWDER).getCount();
	}

	public ItemStack load() {
		return packed.get(LOAD);
	}

	@Override
	public int getContainerSize() {
		return packed.size();
	}

	@Override
	public boolean isEmpty() {
		return powder() == 0 && load().isEmpty();
	}

	@Override
	public ItemStack getItem(int slot) {
		return packed.get(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		ItemStack out = ContainerHelper.removeItem(packed, slot, count);
		if (!out.isEmpty()) setChanged();
		return out;
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		return ContainerHelper.takeItem(packed, slot);
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		packed.set(slot, stack);
		setChanged();
	}

	@Override
	public int getMaxStackSize() {
		return Ballistics.MOST_POWDER;
	}

	@Override
	public int getMaxStackSize(ItemStack stack) {
		return stack.is(Items.GUNPOWDER) ? Ballistics.MOST_POWDER : 1;
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		// A hopper tops up a stack to what the item allows, and asks nothing of how much fits here.
		return slot == POWDER ? stack.is(Items.GUNPOWDER) && powder() < Ballistics.MOST_POWDER : load().isEmpty() && Loads.accepts(stack) == Loads.Answer.YES;
	}

	@Override
	public boolean stillValid(Player player) {
		return false;
	}

	@Override
	public void clearContent() {
		packed.clear();
		setChanged();
	}

	@Override
	public int[] getSlotsForFace(Direction side) {
		return BOTH;
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
		return canPlaceItem(slot, stack);
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
		return false;
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		ContainerHelper.saveAllItems(output, packed);
		output.putFloat("yaw", yaw);
		output.putFloat("pitch", pitch);
		output.storeNullable("answers", UUIDUtil.CODEC, answers);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		packed.clear();
		ContainerHelper.loadAllItems(input, packed);
		yaw = Ballistics.wrap(input.getFloatOr("yaw", 0));
		pitch = Math.clamp(input.getFloatOr("pitch", 0), -90F, 90F);
		answers = input.read("answers", UUIDUtil.CODEC).orElse(null);
	}
}
