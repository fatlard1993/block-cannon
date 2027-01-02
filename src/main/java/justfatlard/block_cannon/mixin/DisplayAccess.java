package justfatlard.block_cannon.mixin;

import com.mojang.math.Transformation;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** How a display lies and how it gets there, which the game sets only from saved data. */
@Mixin(Display.class)
public interface DisplayAccess {
	@Invoker("setTransformation")
	void blockCannon$pose(Transformation transformation);

	@Invoker("setTransformationInterpolationDuration")
	void blockCannon$glide(int ticks);

	@Invoker("setPosRotInterpolationDuration")
	void blockCannon$carry(int ticks);

	@Invoker("setBillboardConstraints")
	void blockCannon$faces(Display.BillboardConstraints how);

	@Invoker("setBrightnessOverride")
	void blockCannon$lit(Brightness brightness);

	@Invoker("setViewRange")
	void blockCannon$seenFrom(float range);

	@Invoker("setGlowColorOverride")
	void blockCannon$glows(int color);

	@Invoker("setTransformationInterpolationDelay")
	void blockCannon$from(int ticks);
}
