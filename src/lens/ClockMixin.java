package lens.mixin;

import lens.Tps;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientboundSetTimePacket.class)
abstract class ClockMixin {
    @Unique private boolean lens$seen;

    // The same packet can be dispatched again on the client thread.
    @Inject(method="handle(Lnet/minecraft/network/protocol/game/ClientGamePacketListener;)V",at=@At("HEAD"))
    private void lens$time(ClientGamePacketListener listener,CallbackInfo ci){
        if(lens$seen)return;
        lens$seen=true;
        Tps.worldTime(((ClientboundSetTimePacket)(Object)this).getGameTime());
    }
}
