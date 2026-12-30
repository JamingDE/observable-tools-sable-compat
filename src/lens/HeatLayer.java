package lens.mixin;

import lens.Heatmap;
import net.minecraft.client.gui.components.PlainTextButton;
import org.spongepowered.asm.mixin.Unique;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.map.gui.GuiMap;

@Mixin(value=GuiMap.class,remap=false)
abstract class HeatLayer {
    @Unique private PlainTextButton lens$os;
    @Inject(method="init()V",at=@At("TAIL"))
    private void lens$initButton(CallbackInfo ci){
        lens$os=Heatmap.button((GuiMap)(Object)this);
    }
    @Inject(method="render",at=@At(value="INVOKE",target="Lxaero/map/gui/ScreenBase;render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"),require=0)
    private void lens$heat(GuiGraphics g,int mx,int my,float dt,CallbackInfo ci){
        Heatmap.render((GuiMap)(Object)this,g,mx,my,lens$os);
    }
}
