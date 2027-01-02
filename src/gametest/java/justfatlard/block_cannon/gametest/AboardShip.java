package justfatlard.block_cannon.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import justfatlard.big_boats.helm.Orders;
import justfatlard.big_boats.ship.Christening;
import justfatlard.big_boats.ship.MultiBlockShipEntity;
import justfatlard.big_boats.util.RelativeBlockPos;
import justfatlard.block_cannon.BlockCannon;
import justfatlard.block_cannon.CannonBlock;
import justfatlard.block_cannon.CannonBlockEntity;
import justfatlard.block_cannon.CannonShot;
import justfatlard.block_cannon.Shots;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPatterns;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A cannon on a player's ship: packed in port, taken to sea, turned with her, used by hand there, and
 * brought in again. Run by {@link TiesTest}, and only with Big Boats in the game.
 */
final class AboardShip {
	/** Where the cannon stands on her, from her helm: a block in from the wall along her east side, looking out at it. */
	private static final RelativeBlockPos CANNON = new RelativeBlockPos(1, 0, 3);

	private final Smoke.Session game;
	private final TiesTest.Checks checks;
	private BlockPos helm;
	private MultiBlockShipEntity ship;

	AboardShip(Smoke.Session game, TiesTest.Checks checks) {
		this.game = game;
		this.checks = checks;
	}

	void run() {
		Hands.order(game, "gamerule spawn_mobs false");
		helm = get(level -> game.player().blockPosition());
		box(-24, -4, -24, 24, -2, 24, "water");
		box(-24, -1, -24, 24, 11, 24, "air");
		// Eight long and six wide, and a mast. The wall stands clear of the muzzle: a shot that starts inside a block is let out of it anyway.
		box(-2, -1, -1, 3, -1, 6, "oak_planks");
		box(3, 0, -1, 3, 1, 6, "oak_planks");
		box(0, 0, 5, 0, 4, 5, "oak_log");
		Hands.order(game, "setblock %d %d %d big-boats-justfatlard:helm".formatted(helm.getX(), helm.getY(), helm.getZ()));
		ArmorTrim trim = get(level -> new ArmorTrim(level.registryAccess().lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(TrimMaterials.GOLD),
			level.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.WARD)));
		run(level -> {
			BlockPos at = helm.offset(1, 0, 3);
			level.setBlockAndUpdate(at, BlockCannon.cannon("cherry").defaultBlockState().setValue(CannonBlock.FACING, Direction.EAST));
			CannonBlockEntity cannon = (CannonBlockEntity) level.getBlockEntity(at);
			cannon.setComponents(DataComponentMap.builder().addAll(cannon.components()).set(DataComponents.TRIM, trim).build());
			cannon.setItem(0, new ItemStack(Items.GUNPOWDER, 5));
			cannon.setItem(1, new ItemStack(Items.STONE));
			cannon.aim(-60, -20);
		});
		game.waitTicks(10);
		check("in port it has one barrel", barrels() == 2, barrels() + " parts");
		ship = get(level -> {
			var outcome = Christening.launch(level, helm, ship -> {});
			if (!(outcome instanceof Christening.Launched launched)) throw new AssertionError("not launched: " + outcome);
			return launched.ship();
		});
		sail();

		CannonBlockEntity atSea = cannon();
		check("at sea it keeps its powder and load", atSea != null && atSea.powder() == 5 && atSea.load().is(Items.STONE), atSea == null ? "no cannon" : atSea.powder() + " and " + atSea.load());
		check("and its aim", atSea != null && Math.abs(atSea.worldYaw() + 60) < 1 && Math.abs(atSea.pitch() + 20) < 1, atSea == null ? "no cannon" : "yaw " + atSea.worldYaw());
		check("and its trim", atSea != null && trim.equals(atSea.components().get(DataComponents.TRIM)), "bare");
		check("at sea it has one barrel", barrels() == 2, barrels() + " parts");
		check("where it stands on her deck", offDeck() < 0.05, offDeck() + " blocks off");
		if (atSea == null) return;

		turnAndMove();
		check("the barrel goes with her", barrels() == 2 && offDeck() < 0.05, barrels() + " parts, " + offDeck() + " blocks off");
		List<Integer> glides = get(level -> parts(level).stream().map(part -> glide(level, part)).toList());
		check("and glides as her deck does", glides.equals(List.of(3, 3)), "over " + glides + " ticks");
		float turned = (float) Math.toDegrees(get(level -> ship.getYawRadians()));
		check("she has turned", Math.abs(turned) > 20, turned + " degrees");
		check("and the cannon with her", Math.abs(Mth.wrapDegrees(cannon().worldYaw() - (-60 + turned))) < 1, "yaw " + cannon().worldYaw() + ", she " + turned);

		byHand(turned);
		afloat();
		inPort(trim);
		leftAtSea();
	}

	/** Real keys, with the gunner on her deck and her under way. */
	private void byHand(float turned) {
		run(level -> {
			cannon().clearContent();
			ServerPlayer player = game.player();
			player.setGameMode(GameType.SURVIVAL);
			player.getInventory().clearContent();
			Vec3 spot = deck(new Vec3(0.2, 0, 3.5));
			float yaw = -90 + turned;
			player.teleportTo(level, spot.x, spot.y, spot.z, Set.of(), yaw, 45, true);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GUNPOWDER, 3));
		});
		game.waitTicks(20);
		for (int i = 0; i < 3; i++) use();
		check("under way a click packs it", cannon().powder() == 3, cannon().powder() + " packed");
		run(level -> game.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE)));
		game.waitTicks(4);
		use();
		check("and loads it", cannon().load().is(Items.STONE), "loaded with " + cannon().load());
		use();
		check("and takes hold of it", get(level -> cannon().held()), "nobody has it");
		float yaw = turned - 90;
		game.context().runOnClient(client -> {
			client.player.setYRot(yaw);
			client.player.setXRot(0);
		});
		game.waitTicks(20);
		check("the barrel follows its gunner's look at sea", Math.abs(Mth.wrapDegrees(cannon().worldYaw() - yaw)) < 2 && Math.abs(cannon().pitch()) < 2,
			"yaw " + cannon().worldYaw() + " pitch " + cannon().pitch() + " for " + yaw);

		// Out through her wall, at a pig beyond it.
		LivingEntity pig = get(level -> target(level, deck(new Vec3(8.5, 0.3, 3.5))));
		game.context().getInput().pressKey(options -> options.keyAttack);
		List<CannonShot> flying = List.of();
		for (int tick = 0; tick < 20 && flying.isEmpty(); tick++) {
			game.waitTicks(1);
			flying = get(level -> List.copyOf(level.getEntitiesOfClass(CannonShot.class, around(40))));
		}
		game.waitTicks(20);
		check("a punch fires it at sea", get(level -> cannon().isEmpty()), "still packed");
		check("the shot is its gunner's", !flying.isEmpty() && flying.getFirst().getOwner() == Hands.player(game), flying.isEmpty() ? "none was seen" : "somebody else's");
		check("her own side does not stop it", get(level -> pig.getHealth() < pig.getMaxHealth() || !pig.isAlive()), "the pig beyond it was not hit");
		check("and is not hurt by it", get(level -> ship.getBlockCount()) == blocks, get(level -> ship.getBlockCount()) + " blocks of " + blocks);
		run(level -> pig.discard());
		firesTnt();
		wheel = Orders.NONE;
		game.context().getInput().holdKeyFor(options -> options.keyShift, 4);
	}

	/** TNT from her own gun, out through her side at a pig close enough for the blast to reach back to her. */
	private void firesTnt() {
		game.waitTicks(40);
		LivingEntity pig = get(level -> {
			game.player().setGameMode(GameType.CREATIVE);
			cannon().setItem(0, new ItemStack(Items.GUNPOWDER, 3));
			cannon().setItem(1, new ItemStack(Items.TNT));
			return target(level, deck(new Vec3(7.5, 0.3, 3.5)));
		});
		game.context().getInput().pressKey(options -> options.keyAttack);
		game.waitTicks(30);
		check("TNT goes off when her own gun fires it", get(level -> cannon().isEmpty() && (pig.getHealth() < pig.getMaxHealth() || !pig.isAlive())), "the pig beyond her side was not hit");
		check("and leaves her and her gun whole", get(level -> ship.getBlockCount() == blocks && ship.fire().alight() == 0) && barrels() == 2,
			get(level -> ship.getBlockCount()) + " blocks of " + blocks + ", " + barrels() + " parts");
		run(level -> pig.discard());
	}

	/** What comes down on a ship at sea hurts nobody's hull and is not lost. */
	private void afloat() {
		for (var load : List.of(Items.STONE, Items.IRON_BLOCK, Items.LAVA_BUCKET, Items.MAGMA_BLOCK, Items.TNT)) {
			// The blast is meant for her, and would have her gunner too.
			if (load == Items.TNT) run(level -> game.player().setGameMode(GameType.CREATIVE));
			run(level -> {
				level.getEntitiesOfClass(ItemEntity.class, around(40)).forEach(Entity::discard);
				game.player().getInventory().clearContent();
				Vec3 at = deck(new Vec3(-1.5, 6, 3.5));
				// From straight above her deck, by somebody who may build.
				Shots.fire(level, game.player(), new ItemStack(load), 1, at, 0, 90);
			});
			game.waitTicks(30);
			// Her gunner stands on the same small deck, near enough to pick it up.
			int lying = get(level -> level.getEntitiesOfClass(ItemEntity.class, around(40), item -> item.getItem().is(load)).stream().mapToInt(item -> item.getItem().getCount()).sum());
			int taken = get(level -> game.player().getInventory().countItem(load));
			boolean spent = load == Items.MAGMA_BLOCK || load == Items.TNT;
			boolean whole = get(level -> ship.getBlockCount() == blocks && ship.fire().alight() == 0);
			check(load + " does a ship at sea no harm", whole, "hurt");
			check(load + (spent ? " is used up there" : " is dropped there"), lying + taken == (spent ? 0 : 1), lying + " lying there, " + taken + " picked up");
		}
	}

	private void inPort(ArmorTrim trim) {
		run(level -> {
			cannon().setItem(0, new ItemStack(Items.GUNPOWDER, 2));
			cannon().setItem(1, new ItemStack(Items.SLIME_BLOCK));
			ship.getPassengers().forEach(Entity::stopRiding);
			if (!ship.isDocked()) ship.dock();
		});
		game.waitTicks(10);
		List<CannonBlockEntity> ashore = get(level -> {
			List<CannonBlockEntity> found = new ArrayList<>();
			for (BlockPos at : ship.getDockedBlockPositions()) if (level.getBlockEntity(at) instanceof CannonBlockEntity cannon) found.add(cannon);
			return found;
		});
		check("docked, it stands with what it had", ashore.size() == 1 && ashore.getFirst().powder() == 2 && ashore.getFirst().load().is(Items.SLIME_BLOCK)
			&& trim.equals(ashore.getFirst().components().get(DataComponents.TRIM)), ashore.size() + " cannons");
		check("docked, it has one barrel", barrels() == 2, barrels() + " parts");
		check("and it is where the cannon is", ashore.size() == 1 && get(level -> parts(level).stream().allMatch(part -> part.position().distanceTo(ashore.getFirst().pivot()) < 0.01)), "it hangs elsewhere");
	}

	/** At sea with nobody near, let go of and loaded again: a ship comes back in port or at sea, and with one barrel. */
	private void leftAtSea() {
		sail();
		int x = helm.getX() >> 4;
		int z = helm.getZ() >> 4;
		run(level -> {
			level.getServer().saveEverything(true, true, true);
			game.player().setGameMode(GameType.SPECTATOR);
			game.player().teleportTo(level, helm.getX() + 4000, 120, helm.getZ(), Set.of(), 0, 0, true);
		});
		boolean gone = until(level -> level.getChunkSource().getChunkNow(x, z) == null && ship.isRemoved());
		check("she can be left", gone, "still loaded");
		run(level -> check("nothing of her barrel stays behind", parts(level).isEmpty(), parts(level).size() + " parts"));
		run(level -> game.player().teleportTo(level, helm.getX(), helm.getY() + 8, helm.getZ(), Set.of(), 0, 60, true));
		boolean back = until(level -> !level.getEntitiesOfClass(MultiBlockShipEntity.class, around(40)).isEmpty() && parts(level).size() >= 2);
		game.waitTicks(40);
		check("found again, it has one barrel", back && barrels() == 2, barrels() + " parts");
	}

	// --- Hands ---

	private int blocks;

	private volatile Orders wheel = Orders.NONE;

	/** Under way with a cow at the helm, who does as {@link #wheel} says. */
	private void sail() {
		run(level -> {
			var cow = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
			cow.snapTo(ship.getX(), ship.getY(), ship.getZ(), 0, 0);
			cow.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, MobEffectInstance.INFINITE_DURATION, 4));
			level.addFreshEntity(cow);
			var refused = ship.takeHelm(cow, null, sailing -> wheel);
			if (refused != null) throw new AssertionError("she would not sail: " + refused.getString());
			blocks = ship.getBlockCount();
		});
		game.waitTicks(10);
		String state = get(level -> ship.getShipState().toString());
		if (!state.equals("SAILING")) throw new AssertionError("she never got under way: " + state);
	}

	/** Steered round, then hauled slowly the way her cannon points, so she is never still while it is used. */
	private void turnAndMove() {
		wheel = new Orders(0, 1);
		if (!until(level -> ship.getYawRadians() > 0.5)) throw new AssertionError("she would not turn: " + get(level -> ship.getYawRadians()));
		double yaw = get(level -> (double) ship.getYawRadians());
		wheel = new Orders(0, 0, 0, 0.03 * Math.cos(yaw), 0.03 * Math.sin(yaw));
		Vec3 before = get(level -> ship.position());
		game.waitTicks(20);
		check("she is under way", get(level -> ship.position().distanceTo(before)) > 0.3, "still");
	}

	private Vec3 deck(Vec3 fromHelm) {
		return ship.pose().toWorldPoint(fromHelm);
	}

	/** Her cannon's own block entity, wherever it is kept. */
	private CannonBlockEntity cannon() {
		return get(level -> ship.getHold() != null && level.getBlockEntity(ship.getHold().virtual(CANNON)) instanceof CannonBlockEntity cannon ? cannon : null);
	}

	private int barrels() {
		return get(level -> parts(level).size());
	}

	private List<Display.ItemDisplay> parts(ServerLevel level) {
		return level.getEntitiesOfClass(Display.ItemDisplay.class, around(40), part -> !part.isPassenger() && !part.hasGlowingTag());
	}

	/** Over how many ticks a client is told to draw it on its way to where it is put. */
	private static int glide(ServerLevel level, Display part) {
		TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
		part.saveWithoutId(saved);
		return saved.buildResult().getIntOr(Display.TAG_POS_ROT_INTERPOLATION_DURATION, 0);
	}

	/** How far the worse of its two parts is from where the cannon's barrel turns on her deck. */
	private double offDeck() {
		return get(level -> {
			Vec3 pivot = deck(new Vec3(CANNON.x() + 0.5, 13 / 16.0, CANNON.z() + 0.5));
			return parts(level).stream().mapToDouble(part -> part.position().distanceTo(pivot)).max().orElse(99);
		});
	}

	private AABB around(double far) {
		return new AABB(helm).inflate(far);
	}

	private static LivingEntity target(ServerLevel level, Vec3 at) {
		var pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
		pig.setNoAi(true);
		pig.setNoGravity(true);
		pig.snapTo(at.x, at.y, at.z, 0, 0);
		level.addFreshEntity(pig);
		return pig;
	}

	private void use() {
		game.context().getInput().pressKey(options -> options.keyUse);
		game.waitTicks(6);
	}

	private void box(int x1, int y1, int z1, int x2, int y2, int z2, String block) {
		Hands.order(game, "fill %d %d %d %d %d %d minecraft:%s".formatted(helm.getX() + x1, helm.getY() + y1, helm.getZ() + z1, helm.getX() + x2, helm.getY() + y2, helm.getZ() + z2, block));
	}

	private void check(String what, boolean held, String otherwise) {
		checks.check(what, held, otherwise);
	}

	private boolean until(Function<ServerLevel, Boolean> what) {
		for (int tries = 0; tries < 60; tries++) {
			if (get(what)) return true;
			game.waitTicks(10);
		}
		return get(what);
	}

	private void run(Consumer<ServerLevel> what) {
		game.onServer(server -> what.accept(server.overworld()));
	}

	private <T> T get(Function<ServerLevel, T> what) {
		List<T> out = new ArrayList<>(1);
		run(level -> out.add(what.apply(level)));
		return out.getFirst();
	}
}
