package lens;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.regex.Pattern;
import net.minecraft.client.*;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import observable.Observable;
import org.lwjgl.glfw.GLFW;

@Mod(value="observable_lens",dist=Dist.CLIENT)
public class Lens {
    public static final Pattern URL=Pattern.compile("https://observable\\.tas\\.sh/p/([a-zA-Z0-9_-]{1,80})(?:/(chunks|aggregated|traces|info)?)?");
    private static final KeyMapping KEY=new KeyMapping("key.observable_lens.open",GLFW.GLFW_KEY_F8,"key.categories.misc");
    private static observable.server.ProfilingData stale;

    public Lens(IEventBus mod) {
        mod.addListener(Heatmap::register);
        mod.addListener((RegisterKeyMappingsEvent e)->e.register(KEY));
        var bus=NeoForge.EVENT_BUS;
        bus.addListener(Heatmap::press);
        bus.addListener(Heatmap::drag);
        bus.addListener(Heatmap::release);
        bus.addListener(Tps::serverTick);
        bus.addListener((ClientTickEvent.Post e)->{
            History.start();
            Tps.tick();
            History.capture();
            Scans.tick();
            while(KEY.consumeClick())if(Minecraft.getInstance().screen==null)Minecraft.getInstance().setScreen(new Library(null));
        });
        bus.addListener((ScreenEvent.KeyPressed.Pre e)->{
            if(e.getScreen() instanceof net.minecraft.client.gui.screens.TitleScreen && KEY.matches(e.getKeyCode(),e.getScanCode())){
                e.setCanceled(true);
                Minecraft.getInstance().setScreen(new Library(e.getScreen()));
            }
        });
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e)->{
            stale=Observable.INSTANCE.getRESULTS();
            History.current=null; History.last=null;
            OverlayPass.clear();
            Scans.disconnect();
            Tps.clear();
            Heatmap.clear();
        });
        bus.addListener(OverlayPass::hud);
        bus.addListener(net.neoforged.bus.api.EventPriority.HIGH,OverlayPass::draw);
        bus.addListener((RegisterClientCommandsEvent e)->e.getDispatcher().register(Commands.literal("obsview")
            .executes(c->open("")).then(Commands.argument("link",StringArgumentType.greedyString())
            .executes(c->open(StringArgumentType.getString(c,"link"))))));
    }
    static boolean current(){return Observable.INSTANCE.getRESULTS()!=stale;}
    static int open(String link){
        var mc=Minecraft.getInstance();
        if(mc.level==null || mc.player==null)return 0;
        var match=URL.matcher(link);
        if(!link.isEmpty()&&!match.matches()){
            mc.player.displayClientMessage(Component.literal("Use an https://observable.tas.sh/p/ report link"),false);
            return 0;
        }
        var data=Observable.INSTANCE.getRESULTS();
        History.capture();
        var screen=new Viewer(History.current!=null?History.current:data!=null&&current()?Report.local(data):new Report());
        screen.live=link.isEmpty();
        mc.tell(()->{
            if(mc.level==null)return;
            mc.setScreen(screen);
            if(!link.isEmpty())screen.download(match.group(1),match.group(2));
        });
        return 1;
    }
}
