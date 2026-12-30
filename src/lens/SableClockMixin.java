package lens.mixin;

import dev.ryanhcode.sable.network.client.ClientSableInterpolationState;
import lens.Tps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=ClientSableInterpolationState.class,remap=false)
abstract class SableClockMixin {
    @Inject(method="receiveInfo(IIZ)V",at=@At("HEAD"),require=0)
    private void lens$snapshotTiming(int millis,int tick,boolean stopped,CallbackInfo ci){
        Tps.snapshot(millis,tick,stopped);
    }
}
