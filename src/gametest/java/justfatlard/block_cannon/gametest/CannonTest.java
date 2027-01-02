package justfatlard.block_cannon.gametest;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import justfatlard.block_cannon.BlockCannon;
import justfatlard.block_cannon.CannonBlock;
import justfatlard.block_cannon.CannonBlockEntity;
import justfatlard.block_cannon.CannonShot;
import justfatlard.block_cannon.Config;
import justfatlard.block_cannon.Land;
import justfatlard.block_cannon.Shots;
import justfatlard.block_cannon.Wrecks;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
import net.minecraft.world.item.equipment.trim.TrimPatterns;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.structures.ShipwreckPieces;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;

/**
 * A cannon used by hand with real keys, then each load fired at a wall or a creature and what came of
 * it. Every case is run even when one before it fails, and each says so when it passes.
 */
public final class CannonTest implements FabricClientGameTest {
	private Smoke.Session game;
	private BlockPos yard;
	private final List<String> failed = new ArrayList<>();
	private int passed;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, BlockCannon.MOD_ID, session -> {
			game = session;
			passed = 0;
			failed.clear();
			mate = null;
			Hands.order(game, "gamerule spawn_mobs false");
			yard = get(level -> game.player().blockPosition()).offset(12, 0, 0);

			byHand();
			reloadsOnAim();
			lands();
			explodes();
			spillsAndHits();
			lightsAndDouses();
			leavesStandsAlone();
			leavesTheGuardedAlone();
			stopsShort();
			sprays();
			spares();
			defends();
			refuses();
			works();
			edges();
			woods();
			trims();
			wrecks();
			floods();
			leftAndFound();
			halfLeft();
		});
		// Short of the full level the world above was only opened, and that is all there is to say.
		if (!Smoke.full()) return;
		reopened(context);
		System.out.println("CANNON " + passed + " passed, " + failed.size() + " failed");
		if (passed + failed.size() < 30) failed.add("only " + (passed + failed.size()) + " checks ran");
		if (!failed.isEmpty()) throw new AssertionError("cannon: " + String.join("; ", failed));
	}

	// --- The cases ---

	private void byHand() {
		clear();
		BlockPos at = yard;
		run(level -> level.setBlockAndUpdate(at, BlockCannon.cannon("spruce").defaultBlockState().setValue(CannonBlock.FACING, Direction.EAST)));
		Hands.order(game, "gamemode survival");
		Hands.order(game, "tp @s %d %d %d 0 35".formatted(at.getX(), at.getY(), at.getZ() - 2));
		hold(new ItemStack(Items.GUNPOWDER, 8));
		for (int click = 0; click < 3; click++) use();
		check("three clicks pack three gunpowder", cannon(at, CannonBlockEntity::powder) == 3 && held().getCount() == 5, "packed " + cannon(at, CannonBlockEntity::powder) + ", held " + held());
		hold(new ItemStack(Items.DIRT, 2));
		use();
		check("a click loads one block", cannon(at, c -> c.load().is(Items.DIRT) && c.load().getCount() == 1) && held().getCount() == 1, "held " + held());
		hold(ItemStack.EMPTY);
		use();
		look(-60, -30);
		game.waitTicks(20);
		float yaw = cannon(at, CannonBlockEntity::worldYaw);
		check("the barrel follows its gunner's look", Math.abs(yaw + 60) < 1 && Math.abs(cannon(at, CannonBlockEntity::pitch) + 30) < 1, "yaw " + yaw);
		check("the barrel and its yoke are drawn once each", get(level -> level.getEntitiesOfClass(Display.ItemDisplay.class, new AABB(at).inflate(1)).size()) == 2, "wrong number of displays");
		game.context().getInput().pressKey(options -> options.keyAttack);
		game.waitTicks(16);
		List<CannonShot> flying = get(level -> level.getEntitiesOfClass(CannonShot.class, new AABB(at).inflate(40)));
		check("a punch at the air fires it", flying.size() == 1 && cannon(at, CannonBlockEntity::isEmpty), flying.size() + " flying");
		check("the shot flies the way the barrel points", !flying.isEmpty() && flying.getFirst().getX() > at.getX() + 2 && flying.getFirst().getZ() > at.getZ() + 1, "at " + (flying.isEmpty() ? "nowhere" : flying.getFirst().position()));
		check("the shot is its gunner's", !flying.isEmpty() && flying.getFirst().getOwner() == Hands.player(game), "somebody else's");
		check("what was fired is drawn riding it", !flying.isEmpty() && flying.getFirst().getPassengers().size() == 1, "nothing rides it");
		game.context().getInput().holdKeyFor(options -> options.keyShift, 3);
		look(0, 0);
		game.waitTicks(15);
		check("sneaking lets go", Math.abs(cannon(at, CannonBlockEntity::worldYaw) + 60) < 1, "still follows");
		Hands.order(game, "gamemode creative");
	}

	/** Packed, aimed, fired and packed again without a look at the cannon, and each shot lands on its mark. */
	private void reloadsOnAim() {
		clear();
		BlockPos at = yard;
		run(level -> level.setBlockAndUpdate(at, BlockCannon.cannon("spruce").defaultBlockState().setValue(CannonBlock.FACING, Direction.SOUTH)));
		Hands.order(game, "gamemode survival");
		Hands.order(game, "tp @s %d %d %d 0 35".formatted(at.getX(), at.getY(), at.getZ() - 2));
		hold(ItemStack.EMPTY);
		use();
		look(0, -30);
		game.waitTicks(20);
		check("an empty cannon has no mark", get(this::marks).isEmpty(), get(this::marks).size() + " marks");
		for (int shot = 0; shot < 2; shot++) {
			hold(new ItemStack(Items.GUNPOWDER, 2 + shot));
			for (int click = 0; click < 2 + shot; click++) use();
			check("powder goes in from a look at the sky", cannon(at, CannonBlockEntity::powder) == 2 + shot && held().isEmpty(), "packed " + cannon(at, CannonBlockEntity::powder) + ", held " + held());
			hold(new ItemStack(Items.STONE_BRICKS, 3));
			use();
			check("and a load", cannon(at, c -> c.load().is(Items.STONE_BRICKS)) && held().getCount() == 2, "loaded with " + cannon(at, c -> c.load().toString()) + ", held " + held());
			check("with the aim kept", Math.abs(cannon(at, CannonBlockEntity::worldYaw)) < 1 && Math.abs(cannon(at, CannonBlockEntity::pitch) + 30) < 1, "pitch " + cannon(at, CannonBlockEntity::pitch));
			// Down at the floor beside the cannon, within reach: a load there is no room for is not built with.
			look(40, 60);
			game.waitTicks(15);
			use();
			check("a second load stays in the hand", held().getCount() == 2 && blocks(Blocks.STONE_BRICKS) == 0, "held " + held() + ", " + blocks(Blocks.STONE_BRICKS) + " placed");
			look(0, -30);
			game.waitTicks(20);
			List<Display.ItemDisplay> marks = get(this::marks);
			check("one mark shows where it will land", marks.size() == 1, marks.size() + " marks");
			if (marks.isEmpty()) return;
			Vec3 mark = marks.getFirst().position();
			check("the gunner sees it and nobody else", get(level -> marks.getFirst().broadcastToPlayer(game.player()) && !marks.getFirst().broadcastToPlayer(mate(level))), "shown to the wrong player");
			int seen = game.context().computeOnClient(client -> client.level.getEntity(marks.getFirst().getId()) == null ? 0 : 1);
			check("and it has reached their game", seen == 1, "not there");
			look(0, -6);
			game.waitTicks(20);
			game.context().takeScreenshot("landing-mark-" + shot);
			look(0, -30);
			game.waitTicks(20);
			game.context().getInput().pressKey(options -> options.keyAttack);
			game.waitTicks(20);
			check("fired, its mark goes", get(this::marks).isEmpty(), "still there");
			Vec3 landed = null;
			for (int wait = 0; wait < 40 && landed == null; wait++) {
				game.waitTicks(3);
				landed = get(level -> {
					for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(mark).offset(-4, -4, -4), BlockPos.containing(mark).offset(4, 4, 4))) {
						if (level.getBlockState(pos).is(Blocks.STONE_BRICKS)) return Vec3.atCenterOf(pos);
					}
					return null;
				});
			}
			check("the shot lands on its mark", landed != null && landed.distanceTo(mark) < 1, "marked " + mark + ", landed " + landed);
			if (landed != null) {
				Vec3 block = landed;
				run(level -> level.setBlockAndUpdate(BlockPos.containing(block), Blocks.AIR.defaultBlockState()));
			}
		}
		game.context().getInput().holdKeyFor(options -> options.keyShift, 3);
		game.waitTicks(5);
		check("and it is let go of", !cannon(at, CannonBlockEntity::held), "still held");
		Hands.order(game, "gamemode creative");
	}

	private List<Display.ItemDisplay> marks(ServerLevel level) {
		return level.getEntitiesOfClass(Display.ItemDisplay.class, new AABB(yard).inflate(120), Entity::hasGlowingTag);
	}

	private void lands() {
		wall();
		fire(Items.STONE_BRICKS, 4, Hands.player(game), 0);
		check("a plain block builds where it hits", blocks(Blocks.STONE_BRICKS) == 1 && dropped(Items.STONE_BRICKS) == 0, blocks(Blocks.STONE_BRICKS) + " placed, " + dropped(Items.STONE_BRICKS) + " dropped");
		wall();
		fire(Items.STONE_BRICKS, 4, null, 0);
		check("a shot nobody answers for only drops", blocks(Blocks.STONE_BRICKS) == 0 && dropped(Items.STONE_BRICKS) == 1, blocks(Blocks.STONE_BRICKS) + " placed, " + dropped(Items.STONE_BRICKS) + " dropped");
		wall();
		Config.get().shotsChangeBlocks = false;
		fire(Items.STONE_BRICKS, 4, Hands.player(game), 0);
		check("with the setting off a block only drops", blocks(Blocks.STONE_BRICKS) == 0 && dropped(Items.STONE_BRICKS) == 1, blocks(Blocks.STONE_BRICKS) + " placed");
		fire(Items.TNT, 4, Hands.player(game), 0);
		check("with the setting off TNT breaks nothing", blocks(Blocks.COBBLESTONE) == WALL, blocks(Blocks.COBBLESTONE) + " of the wall left");
		Config.get().shotsChangeBlocks = true;
		wall();
		run(level -> shoot(level, new ItemStack(Items.SLIME_BLOCK), 4, game.player(), 0));
		game.waitTicks(9);
		Vec3 way = get(level -> level.getEntitiesOfClass(CannonShot.class, new AABB(yard).inflate(20)).stream().findFirst().map(Entity::getDeltaMovement).orElse(Vec3.ZERO));
		check("slime comes back off the wall", way.z < -0.1, "going " + way);
	}

	private void explodes() {
		wall();
		fire(Items.IRON_BLOCK, 8, Hands.player(game), 0);
		check("iron cracks the wall", blocks(Blocks.COBBLESTONE) < WALL, "wall whole");
		check("iron is there to pick up again", dropped(Items.IRON_BLOCK) == 1 && blocks(Blocks.IRON_BLOCK) == 0, dropped(Items.IRON_BLOCK) + " dropped");
		wall();
		fire(Items.TNT, 4, Hands.player(game), 0);
		check("TNT blows a hole and is gone", blocks(Blocks.COBBLESTONE) < WALL - 6 && dropped(Items.TNT) == 0, blocks(Blocks.COBBLESTONE) + " of the wall left");
		wall();
		fire(Items.TNT, 4, null, 0);
		check("nobody's TNT breaks nothing", blocks(Blocks.COBBLESTONE) == WALL, blocks(Blocks.COBBLESTONE) + " of the wall left");
	}

	private void lightsAndDouses() {
		wall();
		// Each place it could light is lit one time in three.
		for (int shot = 0; shot < 3; shot++) fire(Items.MAGMA_BLOCK, 4, Hands.player(game), 0);
		check("magma sets fires", blocks(Blocks.FIRE) > 0, "none");
		wall();
		run(level -> {
			level.setBlockAndUpdate(yard.offset(0, -1, 7), Blocks.NETHERRACK.defaultBlockState());
			level.setBlockAndUpdate(yard.offset(0, 0, 7), Blocks.FIRE.defaultBlockState());
		});
		check("a fire burns by the wall", blocks(Blocks.FIRE) == 1, blocks(Blocks.FIRE) + " burning");
		fire(Items.SNOW_BLOCK, 4, Hands.player(game), 0);
		check("snow puts a fire out", blocks(Blocks.FIRE) == 0, "still burning");
	}

	/** An armor stand shows what somebody put on it, where they put it. */
	private void leavesStandsAlone() {
		clear();
		ArmorStand shown = get(level -> {
			ArmorStand stand = new ArmorStand(level, yard.getX() + 0.5, yard.getY(), yard.getZ() + 6.5);
			level.addFreshEntity(stand);
			return stand;
		});
		fire(Items.CARVED_PUMPKIN, 6, Hands.player(game), 0);
		check("an armor stand is not dressed", shown.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && dropped(Items.CARVED_PUMPKIN) == 1,
			"wearing " + shown.getItemBySlot(EquipmentSlot.HEAD) + ", " + dropped(Items.CARVED_PUMPKIN) + " dropped");
		fire(Items.WOOL.white(), 8, Hands.player(game), 0);
		double moved = shown.position().distanceTo(new Vec3(yard.getX() + 0.5, yard.getY(), yard.getZ() + 6.5));
		check("nor shoved", shown.isAlive() && moved < 0.1, moved + " blocks");
	}

	/** One that another mod lets nobody hurt, as glue does. */
	private void leavesTheGuardedAlone() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((who, source, amount) -> !who.entityTags().contains(GUARDED));
		Mob wool = guarded(Items.WOOL.white());
		check("what refuses a blow is not pushed", strayed(wool) < 0.1, strayed(wool) + " blocks");
		Mob stone = guarded(Items.STONE);
		check("nor by a blow that would hurt", strayed(stone) < 0.1 && stone.getHealth() == stone.getMaxHealth(), strayed(stone) + " blocks, health " + stone.getHealth());
		Mob snow = guarded(Items.SNOW_BLOCK);
		check("nor frozen", snow.getTicksFrozen() == 0 && !snow.hasEffect(MobEffects.SLOWNESS), snow.getTicksFrozen() + " ticks");
		// With no fire set on the ground, which is nobody's shot by the time it burns.
		Config.get().shotsChangeBlocks = false;
		Mob magma = guarded(Items.MAGMA_BLOCK);
		check("nor set alight", !magma.isOnFire(), "burning");
		Mob tnt = guarded(Items.TNT);
		check("nor blown about", strayed(tnt) < 0.1 && tnt.getHealth() == tnt.getMaxHealth(), strayed(tnt) + " blocks, health " + tnt.getHealth());
		Config.get().shotsChangeBlocks = true;
		Mob pumpkin = guarded(Items.CARVED_PUMPKIN);
		check("nor dressed", pumpkin.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && dropped(Items.CARVED_PUMPKIN) == 1, "wearing " + pumpkin.getItemBySlot(EquipmentSlot.HEAD));
	}

	private Mob guarded(Item load) {
		clear();
		Mob husk = stand(EntityTypes.HUSK, 6);
		run(level -> husk.addTag(GUARDED));
		fire(load, 6, Hands.player(game), 0);
		return husk;
	}

	private double strayed(Mob husk) {
		return husk.position().distanceTo(new Vec3(yard.getX() + 0.5, yard.getY(), yard.getZ() + 6.5));
	}

	private void spillsAndHits() {
		wall();
		fire(Items.WATER_BUCKET, 4, Hands.player(game), 0);
		check("a bucket spills and drops empty", blocks(Blocks.WATER) > 0 && dropped(Items.BUCKET) == 1 && dropped(Items.WATER_BUCKET) == 0, blocks(Blocks.WATER) + " water, " + dropped(Items.BUCKET) + " buckets");
		wall();
		fire(Items.COD_BUCKET, 4, Hands.player(game), 0);
		check("a fish lands with its water", get(level -> level.getEntitiesOfClass(LivingEntity.class, new AABB(yard).inflate(14), who -> who.getType() == EntityTypes.COD).size()) == 1, "no fish");
		wall();
		fire(Items.WATER_BUCKET, 4, null, 0);
		check("nobody's bucket stays full", blocks(Blocks.WATER) == 0 && dropped(Items.WATER_BUCKET) == 1, "spilled");

		clear();
		Mob zombie = stand(EntityTypes.HUSK, 6);
		fire(Items.CARVED_PUMPKIN, 6, Hands.player(game), 0);
		check("a pumpkin lands on a head", zombie.getItemBySlot(EquipmentSlot.HEAD).is(Items.CARVED_PUMPKIN) && dropped(Items.CARVED_PUMPKIN) == 0, "wearing " + zombie.getItemBySlot(EquipmentSlot.HEAD));
		clear();
		Mob cow = stand(EntityTypes.COW, 6);
		fire(Items.WOOL.white(), 8, Hands.player(game), 0);
		check("wool shoves and does not hurt", cow.getHealth() == cow.getMaxHealth() && cow.getZ() > yard.getZ() + 6.9, "health " + cow.getHealth() + " at " + (cow.getZ() - yard.getZ()));
		clear();
		cow = stand(EntityTypes.COW, 6);
		fire(Items.STONE, 6, Hands.player(game), 0);
		check("stone hurts, and drops by whoever it hit", cow.getHealth() < cow.getMaxHealth() && dropped(Items.STONE) == 1, "health " + cow.getHealth());
		clear();
		cow = stand(EntityTypes.COW, 6);
		fire(Items.SNOW_BLOCK, 6, Hands.player(game), 0);
		check("snow freezes", cow.getTicksFrozen() > 0 && cow.hasEffect(MobEffects.SLOWNESS), "not frozen");
		fire(Items.MILK_BUCKET, 6, Hands.player(game), 0);
		check("milk clears what was on them", !cow.hasEffect(MobEffects.SLOWNESS) && dropped(Items.BUCKET) == 1, "still slowed");
	}

	/** Where the shot being followed was after each tick of its flight, southwards. */
	private static final Map<Integer, Double> ENDED = new ConcurrentHashMap<>();
	private static volatile boolean following;

	static {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (following) for (Entity each : level.getAllEntities()) if (each instanceof CannonShot) ENDED.put(each.tickCount, each.getZ());
		});
	}

	/**
	 * Somebody stood where a tick of the shot's flight ends just outside of what counts as a hit that tick,
	 * and inside of what does the next, for each tick in which that widens.
	 */
	private void stopsShort() {
		clear();
		ENDED.clear();
		following = true;
		run(level -> shoot(level, new ItemStack(Items.STONE), 4, Hands.player(game), -10));
		game.waitTicks(10);
		following = false;
		List<Integer> through = new ArrayList<>();
		int tried = 0;
		for (int tick = 2; tick <= 7 && ENDED.containsKey(tick); tick++) {
			Mob golem = golem(ENDED.get(tick) + (tick - 2) / 20.0 + 0.025);
			fire(Items.STONE, 4, Hands.player(game), -10);
			tried++;
			if (golem.getHealth() == golem.getMaxHealth()) through.add(tick);
		}
		check("a shot hits whoever it ends a tick just short of", tried == 6 && through.isEmpty(), tried + " tried, through them after ticks " + through);
		Mob close = golem(yard.getZ() + 0.8);
		fire(Items.STONE, 4, Hands.player(game), -10);
		check("and whoever stands against the muzzle", close.getHealth() < close.getMaxHealth(), "through them");
		Mob gunner = golem(yard.getZ() + 0.8);
		fire(Items.STONE, 4, gunner, -10);
		check("but not its own gunner there", gunner.getHealth() == gunner.getMaxHealth() && dropped(Items.STONE) == 0, "health " + gunner.getHealth() + ", " + dropped(Items.STONE) + " dropped");
		clear();
	}

	/** An iron golem alone in the yard, its near side this far south. */
	private Mob golem(double near) {
		clear();
		return get(level -> {
			Mob golem = EntityTypes.IRON_GOLEM.create(level, EntitySpawnReason.COMMAND);
			golem.setNoAi(true);
			golem.setPos(yard.getX() + 0.5, yard.getY(), near + golem.getBbWidth() / 2);
			level.addFreshEntity(golem);
			return golem;
		});
	}

	private void sprays() {
		clear();
		Mob front = stand(EntityTypes.COW, 5);
		Mob behind = stand(EntityTypes.COW, -5);
		fire(Items.GRAVEL, 8, Hands.player(game), 0);
		check("gravel sprays what is in front", front.getHealth() < front.getMaxHealth(), "missed");
		check("and nothing behind", behind.getHealth() == behind.getMaxHealth(), "hit behind");
	}

	private void spares() {
		clear();
		Hands.order(game, "gamemode survival");
		Hands.order(game, "tp @s %d %d %d 0 0".formatted(yard.getX(), yard.getY(), yard.getZ() + 6));
		Hands.order(game, "team add crew");
		Hands.order(game, "team modify crew friendlyFire false");
		Hands.order(game, "team join crew @s");
		game.waitTicks(5);
		run(level -> level.getScoreboard().addPlayerToTeam(mate(level).getScoreboardName(), level.getScoreboard().getPlayerTeam("crew")));
		float before = whole();
		Vec3 stood = get(level -> game.player().position());
		fireBy(Items.STONE, true);
		check("a teammate's shot does not hurt", Hands.player(game).getHealth() == before, "health " + Hands.player(game).getHealth());
		double shoved = get(level -> game.player().position().distanceTo(stood));
		check("nor does it shove", shoved < 0.1, shoved + " blocks");
		fireBy(Items.SNOW_BLOCK, true);
		check("nor does it freeze", get(level -> !game.player().hasEffect(MobEffects.SLOWNESS)), "slowed");
		whole();
		fire(Items.STONE, 6, null, 0);
		check("nor one nobody answers for", Hands.player(game).getHealth() == before, "health " + Hands.player(game).getHealth());
		Hands.order(game, "team leave @s");
		Hands.order(game, "tp @s %d %d %d 0 0".formatted(yard.getX(), yard.getY(), yard.getZ() + 6));
		game.waitTicks(3);
		whole();
		fireBy(Items.STONE, true);
		check("a rival's does", Hands.player(game).getHealth() < before, "health " + Hands.player(game).getHealth());
		Hands.order(game, "tp @s %d %d %d 0 0".formatted(yard.getX(), yard.getY(), yard.getZ() + 6));
		game.waitTicks(3);
		fireBy(Items.SNOW_BLOCK, true);
		check("and a rival's freezes", get(level -> game.player().hasEffect(MobEffects.SLOWNESS)), "not slowed");
		Hands.order(game, "effect clear @s");
		Hands.order(game, "gamemode creative");
		Hands.order(game, "tp @s %d %d %d 0 0".formatted(yard.getX() - 10, yard.getY(), yard.getZ()));
	}

	/** A villager's gun, with a cow and then a zombie in front of it. */
	private void defends() {
		clear();
		Mob villager = stand(EntityTypes.VILLAGER, -4);
		Mob cow = stand(EntityTypes.COW, 6);
		fire(Items.STONE, 6, villager, 0);
		check("a villager's shot neither hurts nor shoves a bystander", cow.getHealth() == cow.getMaxHealth() && cow.getZ() < yard.getZ() + 6.7, "health " + cow.getHealth() + " at " + (cow.getZ() - yard.getZ()));
		clear();
		villager = stand(EntityTypes.VILLAGER, -4);
		Mob husk = stand(EntityTypes.HUSK, 6);
		fire(Items.STONE, 6, villager, 0);
		check("and does hurt a monster", husk.getHealth() < husk.getMaxHealth(), "health " + husk.getHealth());
	}

	private void refuses() {
		clear();
		CannonBlockEntity cannon = put();
		ItemStack named = new ItemStack(Items.STONE);
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Rocky"));
		check("a named block stays out", get(level -> !cannon.canPlaceItem(1, named)), "taken");
		for (Item item : List.of(Items.CHEST, Items.BEDROCK, Items.PLAYER_HEAD, Items.BUCKET, Items.TORCH, Items.OAK_SLAB)) {
			check(item + " stays out", get(level -> !cannon.canPlaceItem(1, new ItemStack(item))), "taken");
		}
		for (Item item : List.of(Items.STONE, Items.GLASS, Items.HONEY_BLOCK, Items.LAVA_BUCKET, Items.MILK_BUCKET, Items.POWDER_SNOW_BUCKET, Items.AXOLOTL_BUCKET)) {
			check(item + " goes in", get(level -> cannon.canPlaceItem(1, new ItemStack(item))), "refused");
		}
	}

	private void works() {
		clear();
		CannonBlockEntity cannon = put();
		run(level -> {
			level.setBlockAndUpdate(yard.above(), Blocks.HOPPER.defaultBlockState());
			var hopper = (net.minecraft.world.Container) level.getBlockEntity(yard.above());
			hopper.setItem(0, new ItemStack(Items.GUNPOWDER, 20));
			hopper.setItem(1, new ItemStack(Items.STONE, 3));
		});
		game.waitTicks(90);
		check("a hopper packs it and stops when it is full", cannon.powder() == 8 && cannon.load().getCount() == 1, cannon.powder() + " and " + cannon.load());
		run(level -> level.destroyBlock(yard, false));
		game.waitTicks(2);
		check("breaking it gives back what was packed", dropped(Items.GUNPOWDER) == 8 && dropped(Items.STONE) == 1, dropped(Items.GUNPOWDER) + " gunpowder");
		check("its barrel goes with it", get(level -> level.getEntitiesOfClass(Display.ItemDisplay.class, new AABB(yard).inflate(1)).isEmpty()), "left hanging");

		clear();
		CannonBlockEntity wired = put();
		run(level -> {
			wired.setItem(0, new ItemStack(Items.GUNPOWDER, 6));
			wired.setItem(1, new ItemStack(Items.STONE));
			wired.aim(0, -60);
			Config.get().shotsInTheAir = 1;
			shoot(level, new ItemStack(Items.DIRT), 8, null, -80);
			level.setBlockAndUpdate(yard.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
		});
		game.waitTicks(14);
		check("with the most in the air it holds its fire", wired.powder() == 6, "fired");
		run(level -> {
			Config.get().shotsInTheAir = 48;
			level.setBlockAndUpdate(yard.west(), Blocks.AIR.defaultBlockState());
		});
		game.waitTicks(4);
		run(level -> level.setBlockAndUpdate(yard.west(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
		game.waitTicks(14);
		check("redstone fires it", wired.isEmpty(), "still packed");
	}

	/** One on every plank vanilla has, made from that plank and no other. */
	private void woods() {
		run(level -> {
			List<String> without = new ArrayList<>();
			List<String> wrong = new ArrayList<>();
			int planks = 0;
			for (var plank : BuiltInRegistries.ITEM.getTagOrEmpty(ItemTags.PLANKS)) {
				Identifier id = BuiltInRegistries.ITEM.getKey(plank.value());
				if (!id.getNamespace().equals("minecraft")) continue;
				planks++;
				String wood = id.getPath().replace("_planks", "");
				CannonBlock cannon = BlockCannon.cannon(wood);
				if (!cannon.wood().equals(wood)) without.add(wood);
				ItemStack iron = new ItemStack(Items.IRON_INGOT);
				ItemStack floor = new ItemStack(plank.value());
				CraftingInput grid = CraftingInput.of(3, 3, List.of(iron, iron, iron, iron, new ItemStack(Items.FLINT_AND_STEEL), iron, floor, floor, floor));
				ItemStack made = level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).map(recipe -> recipe.value().assemble(grid)).orElse(ItemStack.EMPTY);
				if (!made.is(cannon.asItem())) wrong.add(wood + " makes " + made);
			}
			check("there is a cannon for every plank", planks >= 13 && without.isEmpty(), planks + " planks, none for " + without);
			check("each is made from its own planks", planks >= 13 && wrong.isEmpty(), wrong.toString());
		});
	}

	/** A trim goes on at the smithing table, shows on the barrel, and comes back with the cannon. */
	private void trims() {
		clear();
		ItemStack plain = new ItemStack(BlockCannon.cannon("cherry"));
		ItemStack trimmed = get(level -> SmithingTrimRecipe.applyTrim(plain, new ItemStack(Items.GOLD_INGOT),
			level.registryAccess().lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.WARD)));
		check("Smithing Templates takes a cannon", get(level -> plain.is(TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("smithing-templates-justfatlard", "trimmable")))), "it is not in that mod's tag");
		Hands.order(game, "gamemode survival");
		Hands.order(game, "tp @s %d %d %d 0 60".formatted(yard.getX(), yard.getY(), yard.getZ() - 2));
		hold(trimmed);
		use();
		BlockPos at = get(level -> BlockPos.betweenClosedStream(yard.offset(-3, 0, -3), yard.offset(3, 2, 3)).map(BlockPos::immutable).filter(pos -> level.getBlockEntity(pos) instanceof CannonBlockEntity).findFirst().orElse(null));
		check("a trimmed cannon is set down like any other", at != null, "nothing stands there");
		if (at != null) {
			game.waitTicks(4);
			List<ItemStack> drawn = get(level -> level.getEntitiesOfClass(Display.ItemDisplay.class, new AABB(at).inflate(1)).stream().map(each -> each.getSlot(0).get()).toList());
			check("its barrel wears the trim", drawn.stream().filter(each -> trimmed.get(DataComponents.TRIM).equals(each.get(DataComponents.TRIM))).count() == 1, "drawn as " + drawn);
			check("its yoke is of its own wood", drawn.stream().anyMatch(each -> BlockCannon.id("cherry_yoke").equals(each.get(DataComponents.ITEM_MODEL))), "drawn as " + drawn);
			run(level -> level.destroyBlock(at, true));
			game.waitTicks(2);
			List<ItemStack> back = get(level -> level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(4)).stream().map(ItemEntity::getItem).toList());
			check("mined, it keeps its trim", back.size() == 1 && ItemStack.isSameItemSameComponents(back.getFirst(), trimmed), "dropped " + back);
		}
		Hands.order(game, "gamemode creative");
	}

	/** Land asked for and not made yet, where the game's own check already says it is loaded. */
	private void edges() {
		run(level -> {
			int x = (yard.getX() >> 4) + 200;
			int z = yard.getZ() >> 4;
			level.setChunkForced(x, z, true);
			level.getChunkSource().tick(() -> false, false);
			BlockPos coming = null;
			for (BlockPos each : BlockPos.betweenClosed(x - 2, 0, z - 2, x + 2, 0, z + 2)) {
				BlockPos at = new BlockPos(each.getX() * 16 + 8, 80, each.getZ() * 16 + 8);
				if (level.hasChunkAt(at) && level.getChunkSource().getChunkNow(each.getX(), each.getZ()) == null) coming = at;
			}
			check("there is land on its way to try this at", coming != null, "all of it is made, or none was asked for");
			if (coming != null) {
				Vec3 there = Vec3.atCenterOf(coming);
				Vec3 here = Vec3.atCenterOf(yard);
				check("land on its way is not ready", !Land.ready(level, there, 0), "called ready");
				check("nor a line to it, from either end", !Land.ready(level, here, there, 0) && !Land.ready(level, there, here, 0), "called ready");
				check("no shot goes off there", !Shots.fire(level, null, new ItemStack(Items.STONE), 4, there, 0, 0), "fired");
				check("and it is still on its way after all that", level.getChunkSource().getChunkNow(coming.getX() >> 4, coming.getZ() >> 4) == null, "something waited for it");
			}
			check("the yard is ready", Land.ready(level, Vec3.atCenterOf(yard), 16), "called not ready");
			level.setChunkForced(x, z, false);
		});
	}

	/** Every wreck the game has, built in the air many times over, a new place each time. */
	private void wrecks() {
		run(level -> {
			BlockPos sky = yard.above(60);
			int armed = 0, bare = 0, packed = 0, wrong = 0, twice = 0;
			for (String wreck : List.of("rightsideup_full", "with_mast", "rightsideup_full_degraded", "rightsideup_backhalf", "sideways_full")) {
				for (int go = 0; go < 12; go++) {
					Rotation turned = Rotation.values()[go % 4];
					BlockPos at = sky.offset(go * 3 - 18, 0, 0);
					var piece = new ShipwreckPieces.ShipwreckPiece(level.getStructureTemplateManager(), Identifier.withDefaultNamespace("shipwreck/" + wreck), at, turned, false);
					// Her height is the sea bed's to say, which is not what this is about.
					piece.adjustPositionHeight(sky.getY());
					BoundingBox box = piece.getBoundingBox();
					for (int again = 0; again < 2; again++) {
						piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), box, ChunkPos.containing(at), at);
						List<BlockPos> guns = new ArrayList<>();
						for (BlockPos each : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
							if (level.getBlockEntity(each) instanceof CannonBlockEntity) guns.add(each.immutable());
						}
						if (again == 1) {
							if (guns.size() != lastWreck) twice++;
							continue;
						}
						lastWreck = guns.size();
						if (guns.isEmpty()) bare++;
						else armed++;
						if (!guns.isEmpty() && wreck.equals("sideways_full")) wrong++;
						for (BlockPos gun : guns) {
							CannonBlockEntity cannon = (CannonBlockEntity) level.getBlockEntity(gun);
							if (cannon.powder() > 0 && !cannon.load().isEmpty()) packed++;
							String floor = BuiltInRegistries.BLOCK.getKey(level.getBlockState(gun.below()).getBlock()).getPath();
							String wood = ((CannonBlock) level.getBlockState(gun).getBlock()).wood();
							if (!floor.equals(wood + "_planks")) wrong++;
							Direction out = level.getBlockState(gun).getValue(CannonBlock.FACING);
							// Out over her side: the rail's gap in front of it, and nothing of her beyond that. The broken one's is down in her hold.
							if (wreck.endsWith("degraded") ? out != turned.rotate(Direction.WEST)
								: !level.getBlockState(gun.relative(out)).isAir() || box.isInside(gun.relative(out, 2))) wrong++;
						}
					}
					for (BlockPos each : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
						level.setBlock(each, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS);
					}
				}
			}
			check("some shipwrecks have cannons", armed >= 12, armed + " of " + (armed + bare));
			check("and some have none", bare >= 24, bare + " of " + (armed + bare));
			check("a wreck's cannon stands on its own wood and points out over her side", armed > 0 && wrong == 0, wrong + " wrong");
			check("some are still packed", packed > 0, "none of " + armed);
			check("a wreck asked twice answers the same", armed > 0 && twice == 0, twice + " changed");
			Config.get().cannonsInWrecks = false;
			var piece = new ShipwreckPieces.ShipwreckPiece(level.getStructureTemplateManager(), Identifier.withDefaultNamespace("shipwreck/with_mast"), sky, Rotation.NONE, false);
			int stood = 0;
			for (int go = 0; go < 12; go++) {
				BoundingBox box = new BoundingBox(0, 0, 0, 0, 0, 0).encapsulate(piece.getBoundingBox());
				Wrecks.arm(level, "minecraft:shipwreck/with_mast", sky.offset(go, 0, 0), piece.placeSettings(), box);
				for (BlockPos each : BlockPos.betweenClosed(sky.offset(0, 0, 0), sky.offset(24, 12, 28))) if (level.getBlockEntity(each) instanceof CannonBlockEntity) stood++;
			}
			Config.get().cannonsInWrecks = true;
			check("with the setting off there are none", stood == 0, stood + " stood");
		});
	}

	private int lastWreck;

	private void floods() {
		clear();
		run(level -> {
			level.setBlockAndUpdate(yard, Blocks.WATER.defaultBlockState());
			var hit = new BlockHitResult(Vec3.atBottomCenterOf(yard), Direction.UP, yard.below(), false);
			var context = new BlockPlaceContext(level, null, InteractionHand.MAIN_HAND, new ItemStack(BlockCannon.cannon("oak")), hit);
			level.setBlockAndUpdate(yard, BlockCannon.cannon("oak").getStateForPlacement(context));
			check("a cannon under water leaves the water where it was", level.getFluidState(yard).isSource(), "a hole in the sea");
		});
	}

	/** Its land saved while it stands, let go of, and come back to: stored entities would now be beside the fresh ones. */
	private void leftAndFound() {
		int x = (yard.getX() >> 4) + 300;
		int z = yard.getZ() >> 4;
		BlockPos at = new BlockPos(x * 16 + 8, 100, z * 16 + 8);
		run(level -> {
			level.setChunkForced(x, z, true);
			level.setBlockAndUpdate(at, BlockCannon.cannon("spruce").defaultBlockState());
		});
		BlockEntity left = get(level -> level.getBlockEntity(at));
		check("a cannon far off is drawn", until(level -> parts(level, at) == 2), get(level -> parts(level, at)) + " parts");
		run(level -> level.getServer().saveEverything(true, true, true));
		run(level -> level.setChunkForced(x, z, false));
		boolean gone = until(level -> {
			// The game puts land away only in time left over from a tick, and a test world running behind has none.
			level.getChunkSource().tick(() -> true, false);
			return level.getChunkSource().getChunkNow(x, z) == null && !level.areEntitiesLoaded(ChunkPos.pack(x, z)) && left.isRemoved();
		});
		check("its land can be left", gone, "still loaded");
		if (gone) {
			run(level -> level.setChunkForced(x, z, true));
			boolean back = until(level -> level.areEntitiesLoaded(ChunkPos.pack(x, z)) && parts(level, at) >= 2);
			game.waitTicks(40);
			int parts = get(level -> parts(level, at));
			check("a cannon left and come back to has one barrel", back && parts == 2, parts + " parts");
		}
		run(level -> level.setChunkForced(x, z, false));
	}

	/** Left by less: land beside it keeps its own in the game's hands, blocks and all, and only what is saved of its entities goes. */
	private void halfLeft() {
		int x = (yard.getX() >> 4) + 340;
		int beside = x + 4;
		int z = yard.getZ() >> 4;
		BlockPos at = new BlockPos(x * 16 + 8, 100, z * 16 + 8);
		run(level -> {
			level.setChunkForced(x, z, true);
			level.setChunkForced(beside, z, true);
			level.setBlockAndUpdate(at, BlockCannon.cannon("spruce").defaultBlockState());
		});
		BlockEntity left = get(level -> level.getBlockEntity(at));
		check("another far off is drawn", until(level -> parts(level, at) == 2 && level.getChunkSource().getChunkNow(beside, z) != null), get(level -> parts(level, at)) + " parts");
		run(level -> level.setChunkForced(x, z, false));
		boolean gone = until(level -> level.getChunkSource().getChunkNow(x, z) == null && !level.areEntitiesLoaded(ChunkPos.pack(x, z)));
		check("its land can be half left", gone && !left.isRemoved(), gone ? "it went altogether" : "still loaded");
		run(level -> level.setChunkForced(x, z, true));
		until(level -> level.areEntitiesLoaded(ChunkPos.pack(x, z)) && parts(level, at) >= 2);
		game.waitTicks(40);
		int parts = get(level -> parts(level, at));
		check("a cannon half left and come back to has one barrel", parts == 2, parts + " parts");
		run(level -> {
			level.setChunkForced(x, z, false);
			level.setChunkForced(beside, z, false);
		});
	}

	/** The same through closing the world and opening it again. */
	private void reopened(ClientGameTestContext context) {
		List<BlockPos> at = new ArrayList<>();
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			world.getServer().runOnServer(server -> {
				at.add(server.getPlayerList().getPlayers().getFirst().blockPosition().offset(3, 2, 0));
				server.overworld().setBlockAndUpdate(at.getFirst(), BlockCannon.cannon("spruce").defaultBlockState());
			});
			context.waitTicks(20);
			int before = world.getServer().computeOnServer(server -> parts(server.overworld(), at.getFirst()));
			check("a cannon is drawn before its world is closed", before == 2, before + " parts");
			world.getServer().runOnServer(server -> Shots.fire(server.overworld(), server.getPlayerList().getPlayers().getFirst(),
				new ItemStack(Items.STONE_BRICKS), 8, Vec3.atBottomCenterOf(at.getFirst().offset(0, 0, 6)), 0, -90));
			context.waitTicks(10);
			check("a shot is in the air when its world is closed", world.getServer().computeOnServer(server -> flying(server.overworld()).size()) == 1, "none, or more than one");
		}
		try (TestSingleplayerContext world = save.open()) {
			context.waitTicks(20);
			String shot = world.getServer().computeOnServer(server -> flying(server.overworld()).stream()
				.map(each -> each.getItem() + " on " + powder(each) + " powder, drawn " + each.getPassengers().size()).toList().toString());
			check("the shot is in the air when it is opened again", shot.equals("[" + new ItemStack(Items.STONE_BRICKS) + " on 8 powder, drawn 1]"), shot);
			for (int tries = 0; tries < 60 && world.getServer().computeOnServer(server -> !flying(server.overworld()).isEmpty()); tries++) context.waitTicks(10);
			String landed = world.getServer().computeOnServer(server -> landed(server.overworld(), at.getFirst().offset(0, 0, 6)));
			check("and builds its one block where it comes down", landed.equals("1 placed, 0 dropped"), landed);
			context.waitTicks(40);
			boolean stands = world.getServer().computeOnServer(server -> server.overworld().getBlockEntity(at.getFirst()) instanceof CannonBlockEntity);
			int after = world.getServer().computeOnServer(server -> parts(server.overworld(), at.getFirst()));
			check("a cannon in a world opened again has one barrel", stands && after == 2, stands ? after + " parts" : "no cannon there");
		}
	}

	private static List<CannonShot> flying(ServerLevel level) {
		List<CannonShot> found = new ArrayList<>();
		for (Entity each : level.getAllEntities()) if (each instanceof CannonShot shot) found.add(shot);
		return found;
	}

	private static int powder(CannonShot shot) {
		TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, shot.registryAccess());
		shot.saveWithoutId(saved);
		return saved.buildResult().getIntOr("powder", 0);
	}

	private static String landed(ServerLevel level, BlockPos under) {
		long placed = BlockPos.betweenClosedStream(under.offset(-4, -6, -4), under.offset(4, 6, 4)).filter(pos -> level.getBlockState(pos).is(Blocks.STONE_BRICKS)).count();
		int dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(under).inflate(30), each -> each.getItem().is(Items.STONE_BRICKS)).stream().mapToInt(each -> each.getItem().getCount()).sum();
		return placed + " placed, " + dropped + " dropped";
	}

	private static int parts(ServerLevel level, BlockPos at) {
		return level.getEntitiesOfClass(Display.ItemDisplay.class, new AABB(at).inflate(1)).size();
	}

	/** Whether this comes true within a minute of play. */
	private boolean until(Function<ServerLevel, Boolean> what) {
		for (int tries = 0; tries < 120; tries++) {
			if (get(what)) return true;
			game.waitTicks(10);
		}
		return get(what);
	}

	// --- Hands ---

	private void check(String what, boolean held, String otherwise) {
		if (held) {
			passed++;
			System.out.println("PASS cannon: " + what);
		} else {
			failed.add(what + " (" + otherwise + ")");
			System.out.println("FAIL cannon: " + what + ": " + otherwise);
		}
	}

	private interface OnLevel {
		void run(ServerLevel level);
	}

	private void run(OnLevel what) {
		game.onServer(server -> what.run(server.overworld()));
	}

	private <T> T get(Function<ServerLevel, T> what) {
		List<T> out = new ArrayList<>(1);
		run(level -> out.add(what.apply(level)));
		return out.getFirst();
	}

	private <T> T cannon(BlockPos at, Function<CannonBlockEntity, T> what) {
		return get(level -> what.apply((CannonBlockEntity) level.getBlockEntity(at)));
	}

	private void hold(ItemStack stack) {
		run(level -> game.player().setItemSlot(EquipmentSlot.MAINHAND, stack.copy()));
		game.waitTicks(3);
	}

	private ItemStack held() {
		return get(level -> game.player().getMainHandItem().copy());
	}

	private void use() {
		game.context().getInput().pressKey(options -> options.keyUse);
		game.waitTicks(6);
	}

	private void look(float yaw, float pitch) {
		game.context().runOnClient(client -> {
			client.player.setYRot(yaw);
			client.player.setXRot(pitch);
		});
	}

	private static final String GUARDED = "guarded";
	private static final int WALL = 7 * 5;

	/** An empty yard on a stone floor, nothing alive or lying in it. */
	private void clear() {
		run(level -> {
			for (BlockPos pos : BlockPos.betweenClosed(yard.offset(-8, 0, -8), yard.offset(8, 8, 14))) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			for (BlockPos pos : BlockPos.betweenClosed(yard.offset(-8, -1, -8), yard.offset(8, -1, 14))) level.setBlock(pos, Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
			for (Entity entity : level.getEntitiesOfClass(Entity.class, new AABB(yard).inflate(60), each -> !(each instanceof ServerPlayer))) entity.discard();
		});
		game.waitTicks(2);
	}

	/** The same with a wall seven wide and five high, eight blocks south. */
	private void wall() {
		clear();
		run(level -> BlockPos.betweenClosed(yard.offset(-3, 0, 8), yard.offset(3, 4, 8)).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.COBBLESTONE.defaultBlockState())));
	}

	private CannonBlockEntity put() {
		return get(level -> {
			level.setBlockAndUpdate(yard, BlockCannon.cannon("spruce").defaultBlockState().setValue(CannonBlock.FACING, Direction.SOUTH));
			return (CannonBlockEntity) level.getBlockEntity(yard);
		});
	}

	private Mob stand(EntityType<? extends Mob> type, int south) {
		return get(level -> {
			Mob mob = type.create(level, EntitySpawnReason.COMMAND);
			mob.setNoAi(false);
			mob.setSpeed(0);
			mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
			mob.setPos(yard.getX() + 0.5, yard.getY(), yard.getZ() + south + 0.5);
			level.addFreshEntity(mob);
			return mob;
		});
	}

	private ServerPlayer mate;

	/** Somebody else, who can be on a team: Fabric's own stand-in says it never is. */
	private ServerPlayer mate(ServerLevel level) {
		if (mate == null) mate = new FakePlayer(level, new GameProfile(UUID.fromString("5f0f3c1e-8a55-4d0b-9f53-6f1f5b8e7a10"), "Mate")) {
			@Override
			public PlayerTeam getTeam() {
				return level().getScoreboard().getPlayersTeam(getScoreboardName());
			}
		};
		return mate;
	}

	/** Hurt by nothing and healing from nothing, so any harm shows for as long as it is looked for. */
	private float whole() {
		return get(level -> {
			ServerPlayer player = game.player();
			player.getFoodData().setSaturation(0);
			player.setHealth(player.getMaxHealth());
			return player.getHealth();
		});
	}

	private void shoot(ServerLevel level, ItemStack load, int powder, Entity by, float pitch) {
		if (!Shots.fire(level, by, load, powder, Vec3.atBottomCenterOf(yard).add(0, 0.8125, 0), 0, pitch)) throw new AssertionError("nothing was fired");
	}

	private void fire(Item load, int powder, Entity by, float pitch) {
		run(level -> shoot(level, new ItemStack(load), powder, by, pitch));
		game.waitTicks(20);
	}

	private void fireBy(Item load, boolean mate) {
		run(level -> shoot(level, new ItemStack(load), 6, mate(level), 0));
		game.waitTicks(20);
	}

	private int blocks(Block block) {
		return get(level -> {
			int found = 0;
			for (BlockPos pos : BlockPos.betweenClosed(yard.offset(-8, 0, -8), yard.offset(8, 8, 14))) if (level.getBlockState(pos).is(block)) found++;
			return found;
		});
	}

	private int dropped(Item item) {
		return get(level -> level.getEntitiesOfClass(ItemEntity.class, new AABB(yard).inflate(14), each -> each.getItem().is(item)).stream().mapToInt(each -> each.getItem().getCount()).sum());
	}
}
