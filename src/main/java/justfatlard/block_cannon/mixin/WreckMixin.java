package justfatlard.block_cannon.mixin;

import justfatlard.block_cannon.Wrecks;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.structures.ShipwreckPieces;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Each chunk's share of a shipwreck, just built: her cannons go in on top of it. */
@Mixin(ShipwreckPieces.ShipwreckPiece.class)
public abstract class WreckMixin extends TemplateStructurePiece {
	private WreckMixin() {
		super(null, null, null, null);
	}

	@Inject(method = "postProcess", at = @At("RETURN"))
	private void blockCannon$arm(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
			BoundingBox here, ChunkPos chunk, BlockPos reference, CallbackInfo ci) {
		Wrecks.arm(level, templateName, templatePosition, placeSettings, here);
	}
}
