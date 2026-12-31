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
import justfatlard.pandorical.gametest.Smoke;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * A cannon worked by hand on a ship going as fast as ships go. The server has whoever stands on her deck where the deck was
 * some ticks ago, which at that speed is blocks behind the gun they are touching. Run by {@link SeaTest}.
 */
final class FullSail {
	private static final RelativeBlockPos CANNON = new RelativeBlockPos(1, 0, 3);
	private static final int CHANNEL = 200;
	/** Less than this and nobody aboard is far enough behind for it to show. */
	private static final double FAST = 0.6;

	private final Smoke.Session game;
	private final TiesTest.Checks checks;
	private BlockPos helm;
	private MultiBlockShipEntity ship;
	private volatile Orders wheel = Orders.NONE;

	FullSail(Smoke.Session game, TiesTest.Checks checks) {
		this.game = game;
		this.checks = checks;
	}

	void run() {
		Hands.order(game, "gamerule spawn_mobs false");
		helm = get(level -> game.player().blockPosition());
		Hands.order(game, "forceload add %d %d %d %d".formatted(helm.getX() - 7, helm.getZ() - CHANNEL, helm.getX() + 8, helm.getZ() + CHANNEL));
		game.waitTicks(100);
		box(-7, -4, -CHANNEL, 8, -2, CHANNEL, "water");
		box(-7, -1, -CHANNEL, 8, -1, CHANNEL, "air");
		box(-2, -1, -1, 3, -1, 7, "oak_planks");
		Hands.order(game, "setblock %d %d %d big-boats-justfatlard:helm".formatted(helm.getX(), helm.getY(), helm.getZ()));
		boolean dug = get(level -> level.getBlockState(helm.offset(0, -2, -CHANNEL)).is(Blocks.WATER) && level.getBlockState(helm.offset(0, -2, CHANNEL)).is(Blocks.WATER));
		if (!dug) throw new AssertionError("there is no channel to sail down");
		run(level -> {
			BlockPos at = helm.offset(CANNON.x(), CANNON.y(), CANNON.z());
			level.setBlockAndUpdate(at, BlockCannon.cannon("oak").defaultBlockState().setValue(CannonBlock.FACING, Direction.EAST));
			((CannonBlockEntity) level.getBlockEntity(at)).setItem(0, new ItemStack(Items.GUNPOWDER, 2));
		});
		game.waitTicks(10);
		run(level -> {
			if (!(Christening.launch(level, helm, launched -> {}) instanceof Christening.Launched launched)) throw new AssertionError("not launched");
			ship = launched.ship();
			var cow = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
			cow.snapTo(ship.getX(), ship.getY(), ship.getZ(), 0, 0);
			cow.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, MobEffectInstance.INFINITE_DURATION, 4));
			level.addFreshEntity(cow);
			var refused = ship.takeHelm(cow, null, sailing -> wheel);
			if (refused != null) throw new AssertionError("she would not sail: " + refused.getString());
		});

		// Which way is ahead, then aboard while she lies still: astern of the gun, looking over it.
		wheel = new Orders(1, 0);
		if (!until(level -> ship.speed() > 0.02)) throw new AssertionError("she would not move");
		int ahead = get(level -> ship.velocityZ() > 0 ? 1 : -1);
		wheel = Orders.NONE;
		if (!until(level -> ship.speed() < 0.005)) throw new AssertionError("she would not stop");
		run(level -> {
			game.player().setGameMode(GameType.SURVIVAL);
			game.player().getInventory().clearContent();
			game.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GUNPOWDER));
			Vec3 spot = ship.pose().toWorldPoint(new Vec3(CANNON.x() + 0.5, 0, CANNON.z() + 0.5 - 2 * ahead));
			game.player().teleportTo(level, spot.x, spot.y, spot.z, Set.of(), ahead > 0 ? 0 : 180, 29, true);
		});
		game.waitTicks(20);

		wheel = new Orders(1, 0);
		if (!until(level -> ship.speed() > FAST)) throw new AssertionError("she only made " + get(level -> ship.speed()));
		check("somebody on her deck is seen behind it", behind() > 1, behind() + " blocks behind");
		use();
		check("at full sail a click packs it", get(level -> cannon().powder()) == 3, get(level -> cannon().powder()) + " packed");
		run(level -> game.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE)));
		game.waitTicks(3);
		use();
		check("and loads it", get(level -> cannon().load().is(Items.STONE)), "loaded with " + get(level -> cannon().load().toString()));
		use();
		game.waitTicks(10);
		check("and its gunner keeps hold of it", get(level -> cannon().held()), "let go, " + behind() + " blocks behind");
		game.context().getInput().pressKey(options -> options.keyAttack);
		boolean flew = false;
		for (int tick = 0; tick < 25 && !flew; tick++) {
			game.waitTicks(1);
			flew = get(level -> !level.getEntitiesOfClass(CannonShot.class, ship.getBoundingBox().inflate(48)).isEmpty());
		}
		check("a punch fires it at full sail", flew && get(level -> cannon().isEmpty()), flew ? "still packed" : "nothing flew");

		// By nobody at the gun: a click with flint and steel lights it.
		game.context().getInput().holdKeyFor(options -> options.keyShift, 3);
		run(level -> {
			cannon().setItem(0, new ItemStack(Items.GUNPOWDER, 2));
			cannon().setItem(1, new ItemStack(Items.STONE));
			game.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
		});
		game.waitTicks(20);
		check("sneaking lets go of it", !get(level -> cannon().held()), "it is still theirs");
		use();
		game.waitTicks(12);
		check("flint and steel fires it with nobody holding it", get(level -> cannon().isEmpty() && !cannon().held()), "still packed, " + behind() + " blocks behind");
		run(level -> game.player().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));
		game.waitTicks(3);
		use();
		check("and it can be taken hold of again", get(level -> cannon().held()), "nobody has it");
		check("she was still going", get(level -> ship.speed()) > FAST, get(level -> ship.speed()) + " blocks a tick");

		run(level -> game.player().teleportTo(level, ship.getX(), ship.getY() + 15, ship.getZ(), Set.of(), 0, 0, true));
		game.waitTicks(5);
		check("whoever leaves it lets go of it", !get(level -> cannon().held()), "it is still theirs");
	}

	/** How far behind their place on the deck the server has the gunner, who stands two blocks from the gun. */
	private double behind() {
		return get(level -> {
			Vec3 at = ship.pose().toLocalPoint(game.player().position());
			return Math.abs(at.z - CANNON.z() - 0.5) - 2;
		});
	}

	private CannonBlockEntity cannon() {
		return (CannonBlockEntity) ship.level().getBlockEntity(ship.getHold().virtual(CANNON));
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
		for (int tries = 0; tries < 300; tries++) {
			if (get(what)) return true;
			game.waitTicks(2);
		}
		return false;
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
