package lens.mixin;

import lens.Tps;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="com.simibubi.create.foundation.utility.ServerSpeedProvider$Packet",remap=false)
abstract class CreateClockMixin {
    @Inject(method="handle(Lnet/minecraft/client/player/LocalPlayer;)V",at=@At("HEAD"),require=0)
    private void lens$createSync(LocalPlayer player,CallbackInfo ci){
        Tps.createSync();
    }
}
