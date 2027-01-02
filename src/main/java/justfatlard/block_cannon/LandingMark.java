package justfatlard.block_cannon;

import com.mojang.math.Transformation;
import justfatlard.block_cannon.mixin.DisplayAccess;
import justfatlard.block_cannon.mixin.ItemDisplayAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Where a cannon's shot would come down as it is packed and aimed now, drawn for its gunner and nobody else. */
final class LandingMark {
	private static final int COLOR = 0xFFD24A;
	private static final int GLIDE_TICKS = 2;
	/** Blocks off at which it is drawn one block wide; further off it is drawn larger, to look the same. */
	private static final double LIFE_SIZE = 16;

	private @Nullable Mark mark;

	/** Puts it there, or takes it away for a shot that comes down nowhere anybody can say. */
	void show(ServerLevel level, ServerPlayer gunner, @Nullable Vec3 where) {
		if (where == null) {
			remove();
			return;
		}
		if (mark == null || mark.isRemoved() || mark.gunner != gunner) {
			remove();
			mark = new Mark(level, gunner);
			mark.setPos(where);
			mark.size(where);
			level.addFreshEntity(mark);
			return;
		}
		if (mark.position().equals(where)) return;
		mark.size(where);
		mark.setPos(where);
	}

	void remove() {
		if (mark != null) mark.discard();
		mark = null;
	}

	private static class Mark extends Barrel.Part {
		private final ServerPlayer gunner;
		private float size;

		private Mark(ServerLevel level, ServerPlayer gunner) {
			super(level);
			this.gunner = gunner;
			ItemStack drawn = new ItemStack(Items.IRON_BLOCK);
			drawn.set(DataComponents.ITEM_MODEL, BlockCannon.id("landing_mark"));
			((ItemDisplayAccess) this).blockCannon$show(drawn);
			((ItemDisplayAccess) this).blockCannon$as(ItemDisplayContext.NONE);
			DisplayAccess display = (DisplayAccess) this;
			display.blockCannon$faces(Display.BillboardConstraints.CENTER);
			display.blockCannon$lit(Brightness.FULL_BRIGHT);
			display.blockCannon$seenFrom(8);
			display.blockCannon$glows(COLOR);
			display.blockCannon$carry(GLIDE_TICKS);
			// Its outline shows through a hill, so a shot over one is not a guess.
			setGlowingTag(true);
		}

		private void size(Vec3 at) {
			float wanted = Math.clamp((float) (gunner.getEyePosition().distanceTo(at) / LIFE_SIZE), 0.5F, 10F);
			if (Math.abs(wanted - size) < size * 0.05F) return;
			DisplayAccess display = (DisplayAccess) this;
			display.blockCannon$glide(size == 0 ? 0 : GLIDE_TICKS);
			display.blockCannon$from(0);
			display.blockCannon$pose(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(wanted), new Quaternionf()));
			size = wanted;
		}

		@Override
		public boolean broadcastToPlayer(ServerPlayer player) {
			return player == gunner;
		}
	}
}
