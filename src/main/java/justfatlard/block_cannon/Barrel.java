package justfatlard.block_cannon;

import com.mojang.math.Transformation;
import justfatlard.block_cannon.mixin.DisplayAccess;
import justfatlard.block_cannon.mixin.ItemDisplayAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * The part of a cannon that turns: the yoke, which comes round with the aim, and the barrel in it,
 * which tips up and down too. Each is one display every player watching sees glide; nothing is sent
 * while it points where it did.
 */
final class Barrel {
	private static final int GLIDE_TICKS = 2;
	/** What stands on a deck blends as the deck does, or it swims about on it. */
	private static final int DECK_GLIDE_TICKS = 3;
	private static final int KICK_TICKS = 4;
	/** How far back it jumps as it fires, in blocks. */
	private static final float KICK = 0.3F;

	private @Nullable Part yoke;
	private @Nullable Part tube;
	private float shownYaw;
	private float shownPitch;
	private int kicked;

	/** Draws it pointing this way. Whether it has yet to settle. */
	boolean pose(ServerLevel level, Vec3 pivot, float yaw, float pitch, String wood, @Nullable ArmorTrim trim, boolean carried) {
		if (!Land.ready(level, pivot, 0)) return true;
		boolean fresh = false;
		if (yoke == null || yoke.isRemoved()) {
			yoke = Part.stand(level, pivot, wood + "_yoke", null);
			fresh = true;
		}
		if (tube == null || tube.isRemoved()) {
			tube = Part.stand(level, pivot, "barrel", trim);
			fresh = true;
		}
		if (carried) {
			yoke.carry(pivot);
			tube.carry(pivot);
		}
		int glide = carried ? DECK_GLIDE_TICKS : GLIDE_TICKS;
		boolean jolted = kicked == KICK_TICKS || kicked == KICK_TICKS - 1;
		if (fresh || jolted || yaw != shownYaw || pitch != shownPitch) {
			Quaternionf round = new Quaternionf().rotationY((float) Math.toRadians(-yaw));
			Quaternionf tipped = new Quaternionf(round).rotateX((float) Math.toRadians(pitch));
			Vector3f back = tipped.transform(new Vector3f(0, 0, kicked == KICK_TICKS ? -KICK : 0));
			yoke.pose(new Vector3f(), round, fresh ? 0 : glide);
			tube.pose(back, tipped, fresh ? 0 : kicked == KICK_TICKS ? 1 : kicked > 0 ? KICK_TICKS : glide);
			shownYaw = yaw;
			shownPitch = pitch;
		}
		if (kicked > 0) kicked--;
		return kicked > 0;
	}

	void kick() {
		kicked = KICK_TICKS;
	}

	void remove() {
		if (yoke != null) yoke.discard();
		if (tube != null) tube.discard();
		yoke = null;
		tube = null;
	}

	/** One of the two, stood again whenever its cannon loads and so never saved. */
	static class Part extends Display.ItemDisplay {
		/** The game draws an item display facing backwards; this turns the model the way it was made. */
		private static final Quaternionf HALF_ROUND = new Quaternionf().rotationY((float) Math.PI);

		private Part(Level level) {
			super(EntityTypes.ITEM_DISPLAY, level);
		}

		private static Part stand(ServerLevel level, Vec3 at, String model, @Nullable ArmorTrim trim) {
			ItemStack drawn = new ItemStack(Items.IRON_BLOCK);
			drawn.set(DataComponents.ITEM_MODEL, BlockCannon.id(model));
			if (trim != null) drawn.set(DataComponents.TRIM, trim);
			Part part = showing(level, drawn);
			part.setPos(at);
			level.addFreshEntity(part);
			return part;
		}

		/** A display of this stack as large as a block, not in the world yet. */
		static Part showing(Level level, ItemStack stack) {
			Part part = new Part(level);
			((ItemDisplayAccess) part).blockCannon$show(stack);
			((ItemDisplayAccess) part).blockCannon$as(ItemDisplayContext.NONE);
			return part;
		}

		void carry(Vec3 to) {
			// The ship may have moved it already, as she does whatever stands on her; it is to glide there all the same.
			((DisplayAccess) this).blockCannon$carry(DECK_GLIDE_TICKS);
			if (!position().equals(to)) setPos(to);
		}

		void pose(Vector3f moved, Quaternionf turned, int glide) {
			DisplayAccess display = (DisplayAccess) this;
			display.blockCannon$glide(glide);
			display.blockCannon$from(0);
			display.blockCannon$pose(new Transformation(moved, turned, new Vector3f(1), new Quaternionf(HALF_ROUND)));
		}

		@Override
		public boolean saveAsPassenger(ValueOutput output) {
			return false;
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}
}
