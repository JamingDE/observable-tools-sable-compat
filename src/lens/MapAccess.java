package lens.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import xaero.map.gui.GuiMap;

@Mixin(value=GuiMap.class,remap=false)
public interface MapAccess {
    @Accessor("attachedCamera") static void lens$attach(boolean value){throw new AssertionError();}
    @Accessor("shouldResetCameraPos") void lens$reset(boolean value);
    @Accessor("cameraX") double lens$x();
    @Accessor("cameraZ") double lens$z();
    @Accessor("scale") double lens$scale();
    @Accessor("cameraX") void lens$x(double value);
    @Accessor("cameraZ") void lens$z(double value);
}
