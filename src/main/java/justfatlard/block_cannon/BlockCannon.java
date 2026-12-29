package justfatlard.block_cannon;

import justfatlard.pandorical.api.BlockRegistration;
import justfatlard.pandorical.api.ContentApi;
import justfatlard.pandorical.api.EntityRegistration;
import justfatlard.pandorical.api.ItemRegistration;
import justfatlard.pandorical.api.PandoricalApi;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class BlockCannon implements ModInitializer {
	public static final String MOD_ID = "block-cannon-justfatlard";
	static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	private static final ResourceKey<Block> CANNON_KEY = ResourceKey.create(Registries.BLOCK, id("block_cannon"));

	public static final CannonBlock CANNON = new CannonBlock(BlockBehaviour.Properties.of()
		.mapColor(MapColor.METAL).strength(3.0F, 6.0F).noOcclusion().sound(BlockSoundSets.METAL).setId(CANNON_KEY));
	public static final Item CANNON_ITEM = new BlockItem(CANNON, new Item.Properties().useBlockDescriptionPrefix()
		.setId(ResourceKey.create(Registries.ITEM, id("block_cannon"))));
	public static final BlockEntityType<CannonBlockEntity> CANNON_ENTITY =
		FabricBlockEntityTypeBuilder.create(CannonBlockEntity::new, CANNON).build();

	/** Drawn on every client as a thrown snowball is, with what was fired riding it at its full size. */
	public static final EntityType<CannonShot> SHOT = EntityType.Builder.<CannonShot>of(CannonShot::new, MobCategory.MISC)
		.sized(EntityTypes.SNOWBALL.getWidth(), EntityTypes.SNOWBALL.getHeight())
		.clientTrackingRange(10).updateInterval(10)
		.build(ResourceKey.create(Registries.ENTITY_TYPE, id("shot")));

	@Override
	public void onInitialize() {
		Registry.register(BuiltInRegistries.BLOCK, CANNON_KEY, CANNON);
		Registry.register(BuiltInRegistries.ITEM, id("block_cannon"), CANNON_ITEM);
		Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("block_cannon"), CANNON_ENTITY);
		Registry.register(BuiltInRegistries.ENTITY_TYPE, id("shot"), SHOT);

		ContentApi content = PandoricalApi.content();
		content.registerBlock(id("block_cannon").toString(), new BlockRegistration()
			.baseBlock("minecraft:iron_block").strength(3.0F).requiresCorrectTool(false).interactive());
		content.registerItem(id("block_cannon").toString(), new ItemRegistration());
		content.registerEntity(SHOT, new EntityRegistration().base(EntityTypes.SNOWBALL).vanillaFallback());
		content.registerModAssets(MOD_ID);

		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.REDSTONE_BLOCKS)
			.register(output -> output.insertAfter(Items.DROPPER, CANNON_ITEM));

		Config.register();
		Effects.register();
		Crew.register();
		Shots.register();
	}
}
