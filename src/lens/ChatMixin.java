package lens.mixin;

import lens.Lens;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import java.util.Optional;

@Mixin(ChatComponent.class)
abstract class ChatMixin {
    @ModifyVariable(method="addMessage(Lnet/minecraft/network/chat/Component;)V",at=@At("HEAD"),argsOnly=true)
    private Component lens$link(Component message) {
        var url=message.visit((style,text)->{
            var click=style.getClickEvent();
            return click!=null && click.getAction()==ClickEvent.Action.OPEN_URL && Lens.URL.matcher(click.getValue()).matches()
                ? Optional.of(click.getValue()) : Optional.<String>empty();
        },Style.EMPTY);
        if(url.isEmpty()) return message;
        return Component.literal("Observable  [View report]").withStyle(s->s.withColor(0x59e5cd)
            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/obsview "+url.get())));
    }
}
