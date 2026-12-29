package justfatlard.block_cannon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/** What goes down a barrel: any whole block that is only itself, and any bucket with something in it. */
public final class Loads {
	private Loads() {}

	/** Not quite a whole block, and let in all the same: soul sand, mud, honey. */
	private static final TagKey<Item> ALSO = TagKey.create(Registries.ITEM, BlockCannon.id("also_loads"));
	private static final TagKey<Item> NEVER = TagKey.create(Registries.ITEM, BlockCannon.id("never_loads"));

	public enum Answer {
		YES,
		/** Not a whole block or a full bucket. */
		NO,
		/** A block with something of its own: a name, things inside, a build. Nobody means to lose one. */
		KEEPSAKE
	}

	public static Answer accepts(ItemStack stack) {
		if (stack.isEmpty() || stack.is(NEVER)) return Answer.NO;
		if (isBucket(stack)) return Answer.YES;
		if (!(stack.getItem() instanceof BlockItem item)) return Answer.NO;
		BlockState state = item.getBlock().defaultBlockState();
		// What cannot be mined cannot be fired: bedrock, barriers, command blocks.
		if (state.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) < 0) return Answer.NO;
		if (!stack.is(ALSO) && !state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) return Answer.NO;
		return stack.getComponentsPatch().isEmpty() ? Answer.YES : Answer.KEEPSAKE;
	}

	public static boolean isBucket(ItemStack stack) {
		if (stack.is(Items.MILK_BUCKET)) return true;
		if (stack.getItem() instanceof net.minecraft.world.item.BucketItem bucket) return bucket.getContent() != Fluids.EMPTY || !stack.is(Items.BUCKET);
		return stack.getItem() instanceof net.minecraft.world.item.SolidBucketItem;
	}

	/** How hard the block is to mine; a bucket is as hard as its tin. */
	static double hardness(ItemStack load) {
		return load.getItem() instanceof BlockItem item && !isBucket(load)
			? Math.max(0, item.getBlock().defaultBlockState().getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) : 1;
	}
}
