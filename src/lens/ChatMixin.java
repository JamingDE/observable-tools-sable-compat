package lens.mixin;

import lens.Lens;
import lens.Scans;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import java.util.Optional;

@Mixin(ChatComponent.class)
abstract class ChatMixin {
    @org.spongepowered.asm.mixin.Unique
    private static boolean lens$liveNotice(Component message){
        if(!Scans.muteResults()||!(message.getContents() instanceof TranslatableContents text))return false;
        return switch(text.getKey()){
            case "text.observable.profile_started","text.observable.profile_uploaded","text.observable.upload_failed",
                 "text.observable.profile_saved","text.observable.after_save" -> true;
            default -> false;
        };
    }
    @Inject(method="addMessage(Lnet/minecraft/network/chat/Component;)V",at=@At("HEAD"),cancellable=true)
    private void lens$hideLive(Component message,CallbackInfo ci){
        if(lens$liveNotice(message))ci.cancel();
    }
    @ModifyVariable(method="addMessage(Lnet/minecraft/network/chat/Component;)V",at=@At("HEAD"),argsOnly=true)
    private Component lens$link(Component message) {
        if(lens$liveNotice(message))return message;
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
