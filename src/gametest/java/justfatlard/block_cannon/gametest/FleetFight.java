package justfatlard.block_cannon.gametest;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import justfatlard.big_boats.BigBoats;
import justfatlard.big_boats.fleet.FleetBattle;
import justfatlard.big_boats.helm.Orders;
import justfatlard.big_boats.ship.Christening;
import justfatlard.big_boats.ship.MultiBlockShipEntity;
import justfatlard.big_boats.ship.ShipBlock;
import justfatlard.block_cannon.CannonBlock;
import justfatlard.block_cannon.CannonBlockEntity;
import justfatlard.block_cannon.CannonShot;
import justfatlard.block_cannon.Config;
import justfatlard.block_cannon.FleetCannons;
import justfatlard.block_cannon.Shots;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.api.GameRun;
import justfatlard.pvp_dimensions.api.Setting;
import justfatlard.pvp_dimensions.arena.Games;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A fleet battle with cannons aboard, on a stand-in for the arena: where they stand and what a sailor is
 * handed, then shots at the enemy's ship under way, at their own, and with the switch off. Run by
 * {@link FleetTest}, and only with Big Boats and PvP Dimensions in the game.
 */
final class FleetFight {
	private static final int WIDTH = 80;
	/** How far off her side a shot at her starts. */
	private static final double OFF = 6;

	private final Smoke.Session game;
	private final TiesTest.Checks checks;
	private final FleetBattle battle = new FleetBattle();
	private Arena run;
	/** A ship in the same waters and in no battle. */
	private @Nullable MultiBlockShipEntity stranger;
	/** What the hand at the second ship's helm is told. */
	private volatile Orders wheel = Orders.NONE;

	/** Whom the last shot struck, and where it was last seen flying. */
	private static final List<String> hurt = new java.util.concurrent.CopyOnWriteArrayList<>();
	private volatile @Nullable Vec3 seen;
	static {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((who, source, amount) -> {
			if (source.getDirectEntity() instanceof CannonShot) hurt.add(who.getType().toShortString());
			return true;
		});
	}

	FleetFight(Smoke.Session game, TiesTest.Checks checks) {
		this.game = game;
		this.checks = checks;
	}

	void run() {
		Hands.order(game, "gamerule spawn_mobs false");
		run = get(level -> new Arena(level, game.player().blockPosition().above(30)));
		check("the preset has the switch", battle.settings().contains(FleetCannons.CANNONS), "" + battle.settings());
		check("and its menu shows it", Games.settings(Games.game(battle.id())).containsAll(battle.settings()), "" + Games.settings(Games.game(battle.id())));
		moored();
		underWay();
		both();
		passingBy();
		turning();
		run(level -> battle.end(run));
		for (boolean large : new boolean[] {false, true}) without(large);
	}

	private void moored() {
		run(level -> {
			battle.begin(run);
			game.player().setGameMode(GameType.CREATIVE);
			game.player().getInventory().clearContent();
			battle.joined(run, game.player());
		});
		game.waitTicks(5);
		run(level -> {
			for (int team = 0; team < 2; team++) {
				boolean fitted = run.ended == null && outward(level, team) == 2;
				check("a cannon a side on sloop " + team, fitted, outward(level, team) + " facing out; " + run.ended);
				// The first shot of one turned inward takes her own helm, and there is no battle left to test.
				if (!fitted) throw new AssertionError("not a cannon a side facing out on sloop " + team);
			}
			check("she is as big as ever", FleetBattle.count(run, 0)[2] == 78, FleetBattle.count(run, 0)[2] + " blocks");
			var pack = game.player().getInventory();
			check("powder and iron in the kit", pack.countItem(Items.GUNPOWDER) == 32 && pack.countItem(Items.IRON_BLOCK) == 6,
				pack.countItem(Items.GUNPOWDER) + " powder, " + pack.countItem(Items.IRON_BLOCK) + " iron");
			// The way it was built to point, by whoever is at it.
			CannonBlockEntity cannon = cannons(level, 0).getFirst();
			cannon.setItem(0, new ItemStack(Items.GUNPOWDER, 8));
			cannon.setItem(1, new ItemStack(Items.IRON_BLOCK));
			check("it can be lit", cannon.light(game.player()), "it would not");
		});
		boolean away = until(level -> !level.getEntitiesOfClass(CannonShot.class, new AABB(run.center).inflate(WIDTH)).isEmpty());
		check("and fires", away, "nothing left the barrel");
		boolean down = until(level -> level.getEntitiesOfClass(CannonShot.class, new AABB(run.center).inflate(WIDTH * 2)).isEmpty());
		run(level -> {
			battle.tick(run);
			check("over the water, clear of her own rail", down && FleetBattle.count(run, 0)[1] == 78, FleetBattle.count(run, 0)[1] + " blocks left");
		});

		// An arena keeps a helm from breaking as a block, and this stand-in for one does not.
		Hands.order(game, "gamerule tnt_explodes false");
		fire(1, helm(1), new Vec3(0, OFF, 0), Items.IRON_BLOCK, 8);
		Hands.order(game, "gamerule tnt_explodes true");
		run(level -> check("in port a hit on their helm wears it", FleetBattle.count(run, 1)[0] == 15, FleetBattle.count(run, 1)[0] + " of 20 left"));
	}

	private void underWay() {
		run(level -> {
			for (int team = 0; team < 2; team++) {
				var hand = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
				MultiBlockShipEntity ship = ship(team);
				hand.snapTo(ship.getX(), ship.getY(), ship.getZ(), 0, 0);
				hand.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, MobEffectInstance.INFINITE_DURATION, 4));
				level.addFreshEntity(hand);
				boolean second = team == 1;
				var refused = ship.takeHelm(hand, null, sailing -> second ? wheel : Orders.NONE);
				if (refused != null) throw new AssertionError("she would not sail: " + refused.getString());
			}
		});
		game.waitTicks(10);
		run(level -> check("both are under way", !ship(0).isDocked() && !ship(1).isDocked(), "still moored"));

		int before = hull(1);
		fire(1, rail(1), abeam(1), Items.IRON_BLOCK, 4);
		int holed = before - hull(1);
		check("iron knocks a hole in her", holed >= 1 && holed <= 8, holed + " blocks");
		int strength = helmLeft(1);
		fire(1, helm(1), overBow(1), Items.IRON_BLOCK, 4);
		check("and over her bow wears her helm", helmLeft(1) == strength - 3, strength + " and then " + helmLeft(1) + "; " + fate(1));
		strength = helmLeft(1);
		fire(1, helm(1), new Vec3(0, 5, OFF), Items.IRON_BLOCK, 4);
		check("and over her side, with a pilot at it", helmLeft(1) == strength - 3, strength + " and then " + helmLeft(1) + "; " + fate(1));
		strength = helmLeft(1);
		fire(1, helm(1), new Vec3(0, OFF, 0), Items.IRON_BLOCK, 4);
		System.out.println("HELM from straight above: " + strength + " and then " + helmLeft(1) + "; " + fate(1));
		check("and from straight above, through her pilot", helmLeft(1) == strength - 3 && hurt.size() == 2, strength + " and then " + helmLeft(1) + "; " + fate(1));
		strength = helmLeft(1);
		fire(1, helm(1), overBow(1), Blocks.WOOL.pick(DyeColor.WHITE), 8);
		check("wool does not", helmLeft(1) == strength, strength + " and then " + helmLeft(1));

		before = hull(1);
		fire(1, rail(1), abeam(1), Items.OAK_PLANKS, 4);
		check("a plain block does her side no harm", hull(1) == before, before + " and then " + hull(1));

		run(level -> Config.get().shotsChangeBlocks = false);
		fire(1, rail(1), abeam(1), Items.IRON_BLOCK, 8);
		fire(1, rail(1), abeam(1), Items.TNT, 8);
		int kept = hull(1);
		run(level -> Config.get().shotsChangeBlocks = true);
		check("nor does any where shots change nothing", kept == before, before + " and then " + kept);

		fire(1, rail(1), abeam(1), Items.MAGMA_BLOCK, 4);
		check("magma sets her alight", alight(1) >= 1, "nothing burns");
		fire(1, rail(1), abeam(1), Items.ICE, 4);
		check("and ice puts it out", alight(1) == 0, alight(1) + " still burn");

		before = hull(1);
		fire(1, rail(1), abeam(1), Items.TNT, 4);
		check("TNT takes what it takes beside her", before - hull(1) >= 5, before - hull(1) + " blocks");
	}

	/** Their own ship, which only a blast may hurt, and somebody on no side at all. */
	private void both() {
		int before = hull(0);
		int strength = helmLeft(0);
		fire(0, rail(0), abeam(0), Items.IRON_BLOCK, 8);
		fire(0, helm(0), overBow(0), Items.IRON_BLOCK, 8);
		fire(0, rail(0), abeam(0), Items.MAGMA_BLOCK, 4);
		fire(0, helm(0), new Vec3(0, OFF, 0), Items.IRON_BLOCK, 4);
		// Once for the shot and once for the burst that goes with iron, which alone is a near miss.
		check("the last of those struck their own pilot", hurt.size() == 2, fate(0));
		check("a gunner's own ship is let be", hull(0) == before && helmLeft(0) == strength && alight(0) == 0,
			before - hull(0) + " blocks, " + (strength - helmLeft(0)) + " off the helm, " + alight(0) + " alight");
		before = hull(1);
		run.side = -1;
		fire(1, rail(1), abeam(1), Items.IRON_BLOCK, 8);
		run.side = 0;
		check("and so is anybody's by a gunner on no side", hull(1) == before, before - hull(1) + " blocks");
		int whole = hull(0);
		fire(0, rail(0), abeam(0), Items.TNT, 4);
		check("a blast asks nobody", hull(0) <= whole - 5, whole + " and then " + hull(0));
	}

	private void passingBy() {
		run(level -> {
			BlockPos helm = run.place("stranger", WIDTH / 2, WIDTH / 2, 6, 6, false);
			for (int x = -1; x <= 4; x++) {
				for (int z = -2; z <= 2; z++) {
					level.setBlockAndUpdate(helm.offset(x, -1, z), Blocks.OAK_PLANKS.defaultBlockState());
					if (Math.abs(z) == 2) level.setBlockAndUpdate(helm.offset(x, 0, z), Blocks.SPRUCE_PLANKS.defaultBlockState());
				}
			}
			level.setBlockAndUpdate(helm, BigBoats.HELM_BLOCK.defaultBlockState());
			var outcome = Christening.launch(level, helm, ship -> {});
			if (!(outcome instanceof Christening.Launched launched)) throw new AssertionError("not launched: " + outcome);
			stranger = launched.ship();
			var hand = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
			hand.snapTo(stranger.getX(), stranger.getY(), stranger.getZ(), 0, 0);
			hand.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, MobEffectInstance.INFINITE_DURATION, 4));
			level.addFreshEntity(hand);
			var refused = stranger.takeHelm(hand, null, sailing -> Orders.NONE);
			if (refused != null) throw new AssertionError("she would not sail: " + refused.getString());
		});
		game.waitTicks(10);
		int[] fought = {hull(0), hull(1)};
		int before = hull(2);
		for (ItemLike load : List.of(Items.IRON_BLOCK, Items.MAGMA_BLOCK, Items.TNT)) fire(2, rail(2), abeam(2), load, 8);
		fire(2, helm(2), overBow(2), Items.IRON_BLOCK, 8);
		boolean sailing = get(level -> !stranger.isDocked() && !stranger.isRemoved());
		check("a ship in no battle is let be", sailing && before == 43 && hull(2) == before && alight(2) == 0,
			before + " and then " + hull(2) + ", " + alight(2) + " alight, " + (sailing ? "sailing" : "not sailing"));
		check("nor do those in one feel what lands on her", hull(0) == fought[0] && hull(1) == fought[1], hull(0) + " and " + hull(1) + " of " + fought[0] + " and " + fought[1]);
	}

	/** Come round and drifting, she is struck where she is by then, and loses what was struck. */
	private void turning() {
		wheel = new Orders(0, 1);
		boolean round = until(level -> Math.abs(ship(1).getYawRadians()) > 0.4);
		wheel = new Orders(0, 0, 0, 0.03, 0);
		Vec3 was = get(level -> ship(1).position());
		game.waitTicks(10);
		check("she has come round and is moving", round && get(level -> ship(1).position().distanceTo(was)) > 0.1, "yaw " + get(level -> ship(1).getYawRadians()));
		int before = hull(1);
		int[] target = new int[2];
		run(level -> {
			ShipBlock plank = railPlank(1);
			target[0] = plank.relativePos().x();
			target[1] = plank.relativePos().z();
		});
		fire(1, rail(1), new Vec3(0, OFF, 0), Items.IRON_BLOCK, 8);
		boolean gone = get(level -> ship(1).getBlocks().stream().noneMatch(block -> block.relativePos().y() == 0
			&& block.relativePos().x() == target[0] && block.relativePos().z() == target[1]));
		check("struck under way, the very plank is gone", gone && hull(1) < before && hull(1) >= before - 12, before + " and then " + hull(1) + (gone ? "" : ", the plank still there"));
	}

	private void without(boolean large) {
		run(level -> {
			run = new Arena(level, run.center);
			run.large = large;
			if (!large) run.flipped.add(FleetCannons.CANNONS.key());
			battle.begin(run);
			game.player().getInventory().clearContent();
			battle.joined(run, game.player());
			int found = cannons(level, 0).size();
			int powder = game.player().getInventory().countItem(Items.GUNPOWDER);
			if (large) check("two a side on a two-master", outward(level, 0) == 4 && FleetBattle.count(run, 0)[2] == 254, found + " cannons, " + FleetBattle.count(run, 0)[2] + " blocks");
			else check("none with the switch off", run.ended == null && found == 0 && powder == 0, found + " cannons, " + powder + " powder");
			battle.end(run);
		});
	}

	// --- Hands ---

	/** A shot of the player's from this far off a place on her, straight at it, and then down. */
	private void fire(int team, Function<MultiBlockShipEntity, Vec3> mark, Vec3 off, ItemLike load, int powder) {
		hurt.clear();
		seen = null;
		run(level -> {
			Vec3 at = mark.apply(ship(team));
			Vec3 way = off.scale(-1).normalize();
			float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
			float pitch = (float) -Math.toDegrees(Math.asin(way.y));
			if (!Shots.fire(level, game.player(), new ItemStack(load), powder, at.add(off), yaw, pitch)) throw new AssertionError(load + " was not fired");
		});
		if (!until(level -> {
			var flying = level.getEntitiesOfClass(CannonShot.class, new AABB(run.center).inflate(WIDTH * 2));
			if (!flying.isEmpty()) seen = flying.getFirst().position();
			return flying.isEmpty();
		})) throw new AssertionError(load + " never came down");
		run(level -> level.getEntitiesOfClass(ItemEntity.class, new AABB(run.center).inflate(WIDTH)).forEach(Entity::discard));
	}

	private static Function<MultiBlockShipEntity, Vec3> helm(int team) {
		return ship -> ship.pose().toWorldPoint(new Vec3(0.5, 0.5, 0.5));
	}

	/** What is left of her rail furthest out towards where {@link #abeam} is, and there the furthest from the helm. */
	private Function<MultiBlockShipEntity, Vec3> rail(int team) {
		return ship -> {
			ShipBlock plank = railPlank(team);
			return ship.pose().toWorldPoint(new Vec3(plank.relativePos().x() + 0.5, plank.relativePos().y() + 0.5, plank.relativePos().z() + 0.5));
		};
	}

	private ShipBlock railPlank(int team) {
		Vec3 out = abeam(team).normalize();
		return ship(team).getBlocks().stream().filter(block -> block.relativePos().y() == 0 && block.blockState().is(Blocks.SPRUCE_PLANKS))
				.max(java.util.Comparator.<ShipBlock>comparingDouble(block -> block.relativePos().x() * out.x + block.relativePos().z() * out.z)
					.thenComparingInt(block -> Math.abs(block.relativePos().x()) + Math.abs(block.relativePos().z()))).orElseThrow();
	}

	/** Down over her bow at the helm, where her pilot is not in the way. */
	private static Vec3 overBow(int team) {
		return new Vec3(team == 0 ? -3.5 : 3.5, 5, 0);
	}

	/** What became of the last shot: who it hurt, where it was last seen from her helm, and where her pilot is. */
	private String fate(int team) {
		return get(level -> {
			Entity hand = ship(team).getFirstPassenger();
			return "hurt " + hurt + ", last seen " + (seen == null ? "nowhere" : ship(team).pose().toLocalPoint(seen)) + ", pilot "
				+ (hand == null ? "none" : ship(team).pose().toLocalPoint(hand.position()));
		});
	}

	/** Both ships lie along the arena's width, so their sides look north and south. */
	private static Vec3 abeam(int team) {
		return new Vec3(0, 0, OFF);
	}

	private MultiBlockShipEntity ship(int team) {
		MultiBlockShipEntity ship = team == 2 ? stranger : FleetBattle.shipOf(run, team);
		if (ship == null) throw new AssertionError("ship " + team + " is gone");
		return ship;
	}

	private int hull(int team) {
		return get(level -> ship(team).getBlockCount());
	}

	private int helmLeft(int team) {
		return get(level -> FleetBattle.count(run, team)[0]);
	}

	private int alight(int team) {
		return get(level -> ship(team).fire().alight());
	}

	private List<CannonBlockEntity> cannons(ServerLevel level, int team) {
		return ship(team).getDockedBlockPositions().stream().map(level::getBlockEntity)
			.filter(CannonBlockEntity.class::isInstance).map(CannonBlockEntity.class::cast).toList();
	}

	/** How many of a moored ship's cannons stand in her rail and look away from her: across an open deck is her other rail. */
	private long outward(ServerLevel level, int team) {
		Set<BlockPos> hers = new HashSet<>(ship(team).getDockedBlockPositions());
		return cannons(level, team).stream().filter(cannon -> {
			Direction way = cannon.getBlockState().getValue(CannonBlock.FACING);
			for (int off = 1; off <= 16; off++) if (hers.contains(cannon.getBlockPos().relative(way, off))) return false;
			return level.getBlockState(cannon.getBlockPos().relative(way)).isAir() && hers.contains(cannon.getBlockPos().below());
		}).count();
	}

	private void check(String what, boolean held, String otherwise) {
		checks.check(what, held, otherwise);
	}

	private void run(Consumer<ServerLevel> act) {
		game.onServer(server -> act.accept(server.overworld()));
	}

	private <T> T get(Function<ServerLevel, T> question) {
		AtomicReference<T> answer = new AtomicReference<>();
		game.onServer(server -> answer.set(question.apply(server.overworld())));
		return answer.get();
	}

	private boolean until(Function<ServerLevel, Boolean> held) {
		for (int tick = 0; tick < 200; tick++) {
			if (get(held)) return true;
			game.waitTicks(1);
		}
		return false;
	}

	/** What an arena hands a game, for one player: a square of sky with a pool wherever a ship is wanted. */
	static final class Arena implements GameRun {
		private final ServerLevel level;
		private final BlockPos center;
		private final CompoundTag data = new CompoundTag();
		private final Set<String> flipped = new HashSet<>();
		private boolean large;
		private int side;
		@Nullable String ended;

		/** How far each ship lies from the middle, and whether there is a sea there already. */
		int out = WIDTH / 4;
		boolean sea;

		Arena(ServerLevel level, BlockPos center) {
			this.level = level;
			this.center = center;
		}

		@Override public String id() { return "fleet-cannons-test"; }
		@Override public ServerLevel level() { return level; }
		@Override public List<ServerPlayer> players() { return List.copyOf(level.players()); }
		@Override public boolean alone() { return false; }
		@Override public int firstLevel() { return 0; }
		@Override public BlockPos center() { return center; }
		@Override public BlockPos at(int east, int y, int south) { return center.offset(east - WIDTH / 2, y, south - WIDTH / 2); }
		@Override public int width() { return WIDTH; }
		@Override public int team(ServerPlayer player) { return side; }
		@Override public int teams() { return 2; }
		@Override public String teamName(int team) { return team == 0 ? "Red" : "Blue"; }
		@Override public int secondsLeft() { return -1; }
		@Override public void title(ServerPlayer player, String title, @Nullable String subtitle) {}
		@Override public void keep(Entity mob) {}
		@Override public void watch(ServerPlayer player) {}
		@Override public @Nullable BlockPos placed(String name) { return null; }
		@Override public void release(String name) {}
		@Override public CompoundTag data() { return data; }
		@Override public void tell(String words) {}

		@Override
		public BlockPos start(int team) {
			return team == 0 ? at(WIDTH / 2 + out, 0, WIDTH / 2 + out) : at(WIDTH / 2 - out, 0, WIDTH / 2 - out);
		}

		@Override
		public @Nullable BlockPos place(String name, int east, int south, int reach, int headroom, boolean guarded) {
			BlockPos middle = at(east, 0, south);
			if (sea) return middle;
			fill(middle.offset(-reach - 1, -8, -reach - 1), middle.offset(reach + 1, -1, reach + 1), Blocks.STONE);
			fill(middle.offset(-reach, -7, -reach), middle.offset(reach, -1, reach), Blocks.WATER);
			fill(middle.offset(-reach - 1, 0, -reach - 1), middle.offset(reach + 1, headroom, reach + 1), Blocks.AIR);
			return middle;
		}

		private void fill(BlockPos from, BlockPos to, Block block) {
			for (BlockPos pos : BlockPos.betweenClosed(from, to)) level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
		}

		@Override public boolean toggle(Setting.Toggle setting) { return setting.byDefault() != flipped.contains(setting.key()); }
		@Override public int number(Setting.Number setting) { return setting.byDefault(); }
		@Override public String choice(Setting.Choice setting) { return large && setting == FleetBattle.SIZE ? "large" : setting.byDefault(); }
		@Override public void winPlayer(ServerPlayer player, String how) { ended = how; }
		@Override public void winTeam(int team, String how) { ended = how; }
		@Override public void winTogether(String how) { ended = how; }
		@Override public void end(String why) { ended = why; }
		@Override public int solved(ServerPlayer player) { return 0; }
		@Override public void solve(ServerPlayer player, int level) {}

		@Override
		public Guide guide(String name, @Nullable String disguise, BlockPos at, float yaw, Consumer<ServerPlayer> clicked) {
			throw new UnsupportedOperationException("a fleet battle stands no guide");
		}
	}
}
