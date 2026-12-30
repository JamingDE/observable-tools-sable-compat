package lens;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.*;
import lens.mixin.MapAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.opengl.GL11;
import xaero.map.gui.GuiMap;

public final class Heatmap {
    private static ShaderInstance shader;
    private static int texture=-1,tw,th;
    private static boolean active,dragging;
    private static int detail=3;
    private static final int[] colors={0x934daaff,0xaf31d8cb,0xc0c7ed5b,0xd3ffae38,0xe8ff4b3b};
    private static final Map<Long,Double> cells=new HashMap<>();
    private static Report cached;
    private static double peak;
    private static long refresh;
    private static final int Y=19;
    // ClaimFinder places CF at (5, height - 140 + 7) in Xaero's 20-pixel column.
    public static PlainTextButton button(GuiMap map){
        if(!Settings.experimental())return null;
        var os=new PlainTextButton(5,map.height-160+7,20,12,Component.literal("OS"),b->{
            if(Settings.experimental()&&available(map))active=!active;
        },Minecraft.getInstance().font);
        os.active=false;
        return map.addRenderableWidget(os);
    }

    static void register(RegisterShadersEvent e){
        try{
            e.registerShader(new ShaderInstance(e.getResourceProvider(),ResourceLocation.fromNamespaceAndPath("observable_lens","dim_map"),DefaultVertexFormat.POSITION),s->shader=s);
        }catch(Exception ex){shader=null;History.log(ex);}
    }
    static void clear(){cached=null;cells.clear();dragging=active=false;}
    private static boolean available(GuiMap map){
        var r=History.current;
        var level=Minecraft.getInstance().level;
        if(level==null||r==null||!level.dimension().location().toString().equals(r.dimension))return false;
        long age=System.currentTimeMillis()-r.date;
        var proc=map.getMapProcessor();
        return age>=0&&age<600000&&proc!=null&&proc.getMapWorld()!=null&&level.dimension().equals(proc.getMapWorld().getCurrentDimensionId());
    }
    private static void collect(int size){
        var r=History.current;
        if(cached==r&&System.nanoTime()<refresh)return;
        cached=r;refresh=System.nanoTime()+1_000_000_000L;
        cells.clear();peak=0;
        for(var item:r.items){
            if(!item.dim().equals(r.dimension)||!(item.us()>0)||!Double.isFinite(item.us()))continue;
            var p=WorldPoint.resolve(item).pos();
            if(p==null)continue;
            long k=ChunkPos.asLong(Math.floorDiv(p.getX(),size),Math.floorDiv(p.getZ(),size));
            peak=Math.max(peak,cells.merge(k,item.us(),Double::sum));
        }
    }
    // Copy the current map before Xaero draws its controls. Never sample the active draw target.
    private static void dim(GuiGraphics g,GuiMap map){
        if(shader==null){g.fill(0,0,map.width,map.height,0xc51c1e22);return;}
        g.flush();
        var window=Minecraft.getInstance().getWindow();
        int w=window.getWidth(),h=window.getHeight();
        int old=RenderSystem.getShaderTexture(0);
        if(texture<0)texture=GlStateManager._genTexture();
        RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(texture);
        if(w!=tw||h!=th){
            tw=w;th=h;
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MIN_FILTER,GL11.GL_NEAREST);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MAG_FILTER,GL11.GL_NEAREST);
            GlStateManager._texImage2D(GL11.GL_TEXTURE_2D,0,GL11.GL_RGBA8,w,h,0,GL11.GL_RGBA,GL11.GL_UNSIGNED_BYTE,null);
        }
        GlStateManager._glCopyTexSubImage2D(GL11.GL_TEXTURE_2D,0,0,0,0,0,w,h);
        RenderSystem.setShaderTexture(0,texture);
        RenderSystem.setShader(()->shader);
        RenderSystem.disableDepthTest();
        try{
            var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
            b.addVertex(-1,-1,0);b.addVertex(1,-1,0);b.addVertex(1,1,0);b.addVertex(-1,1,0);
            BufferUploader.drawWithShader(b.buildOrThrow());
        }finally{
            RenderSystem.setShaderTexture(0,old);GlStateManager._bindTexture(old);
            RenderSystem.enableDepthTest();
        }
    }
    public static void render(GuiMap map,GuiGraphics g,int mx,int my,PlainTextButton os){
        if(os==null)return;
        os.visible=Settings.experimental();
        if(!os.visible)return;
        boolean ready=available(map);
        if(!ready&&active)clear();
        if(os.active!=ready||os.getTooltip()==null){
            os.active=ready;
            os.setTooltip(Tooltip.create(Component.literal(ready?"Toggle Observable heatmap":"Requires a scan here within the last 10 minutes")));
        }
        var mc=Minecraft.getInstance();
        int x=map.width/2-36;

        var pose=g.pose();
        pose.pushPose();
        pose.translate(0,0,-12);
        if(active){
            dim(g,map);
            int size=128>>detail;
            collect(size);
            var view=(MapAccess)(Object)map;
            var win=mc.getWindow();
            double gui=win.getGuiScale(),scale=view.lens$scale()/gui;
            double cx=win.getWidth()/2/gui,cy=win.getHeight()/2/gui;
            double cameraX=view.lens$x(),cameraZ=view.lens$z();
            double extent=scale*size;
            double under=0;
            if(scale>0&&Double.isFinite(scale)){
                for(var entry:cells.entrySet()){
                    long key=entry.getKey();
                    double px=cx+(ChunkPos.getX(key)*(double)size-cameraX)*scale;
                    double py=cy+(ChunkPos.getZ(key)*(double)size-cameraZ)*scale;
                    if(px+extent<0||py+extent<0||px>map.width||py>map.height)continue;
                    double cost=entry.getValue();
                    int color=colors[Math.min(4,(int)(5*Math.sqrt(cost/peak)))];
                    int l=(int)Math.round(px),t=(int)Math.round(py);
                    g.fill(l,t,Math.max(l+1,(int)Math.round(px+extent)),Math.max(t+1,(int)Math.round(py+extent)),color);
                    if(mx>=px&&mx<px+extent&&my>=py&&my<py+extent)under=cost;
                }
            }
            int left=x-46;
            g.fill(left,Y+17,left+164,Y+54,0xee101627);
            g.drawString(mc.font,"Detail "+size+"m",left+5,Y+22,Controls.TEXT,false);
            g.fill(x+26,Y+25,x+106,Y+27,Controls.MUTED);
            int knob=x+26+detail*80/7;
            g.fill(knob-2,Y+21,knob+3,Y+31,Controls.MINT);
            for(int i=0;i<5;i++)g.fill(left+5+i*10,Y+37,left+15+i*10,Y+45,colors[i]);
            g.drawString(mc.font,under>0?Viewer.time(under):"Max "+Viewer.time(peak),left+60,Y+37,Controls.TEXT,false);
        }
        pose.popPose();
    }
    static void move(double mouse,int width){
        detail=Math.clamp(Math.round((mouse-width/2+10)*7/80),0,7);cached=null;
    }
    static void press(ScreenEvent.MouseButtonPressed.Pre e){
        dragging=false;
        if(!Settings.experimental()||!active||!(e.getScreen() instanceof GuiMap map)||GuiMap.hiddenUI||e.getButton()!=0||!available(map))return;
        double x=e.getMouseX()-map.width/2,y=e.getMouseY()-Y;
        if(x>=-82&&x<82&&y>=17&&y<54){
            if(x>=-15&&y<34){dragging=true;move(e.getMouseX(),map.width);}
            e.setCanceled(true);
        }
    }
    static void drag(ScreenEvent.MouseDragged.Pre e){
        if(dragging&&active&&e.getScreen() instanceof GuiMap map){move(e.getMouseX(),map.width);e.setCanceled(true);}
    }
    static void release(ScreenEvent.MouseButtonReleased.Pre e){dragging=false;}
}
