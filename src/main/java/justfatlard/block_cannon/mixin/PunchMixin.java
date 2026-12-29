package justfatlard.block_cannon.mixin;

import justfatlard.block_cannon.Crew;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A punch at nothing, which no event reports: a gunner looks down the barrel, not at a block. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class PunchMixin {
	@Shadow
	public ServerPlayer player;

	@Inject(method = "handlePunch", at = @At("TAIL"))
	private void blockCannon$punched(ServerboundPunchPacket packet, CallbackInfo ci) {
		Crew.punched(player);
	}
}
