package lens;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import observable.client.*;
import observable.Observable;
import org.joml.Quaternionf;

final class OverlayPass {
    record Mark(BlockPos pos,String label,Overlay.Color color,boolean block){}
    static Object cached,container;
    static final List<Mark> marks=new ArrayList<>();
    static void clear(){cached=container=null;marks.clear();deselect();labels.clear();}
    static void index(SubLevelContainer c){
        marks.clear();
        var overlay=Overlay.INSTANCE;
        cached=overlay.getBlocks();container=c;
        for(var b:overlay.getBlocks())if(c.inBounds(b.getPos()))
            marks.add(new Mark(b.getPos(),Math.round(b.getRate()/1000)+" μs/t",b.getColor(),true));
        var data=Observable.INSTANCE.getRESULTS();
        var entries=data.getEntities().get(Minecraft.getInstance().level.dimension().location());
        if(entries!=null)for(var e:entries)if(c.inBounds(e.getPosition())){
            double rate=e.getRate()*(ClientSettings.INSTANCE.getNormalized()?(double)e.getTicks()/Math.max(1,data.getTicks()):1);
            if(rate>=ClientSettings.INSTANCE.getMinRate())
                marks.add(new Mark(e.getPosition(),Math.round(rate/1000)+" μs/t",new Overlay.Color(rate/1000),false));
        }
    }
    static final int[] faces={0,1,3,2,4,6,7,5,0,4,5,1,2,3,7,6,0,2,6,4,1,5,7,3};
    record Label(float x,float y,float scale,String text){}
    static final List<Label> labels=new ArrayList<>();
    static final List<Mark> glow=new ArrayList<>();
    static Object selectedLevel,selectedScan;
    static boolean selected(){return !glow.isEmpty();}
    static void deselect(){glow.clear();selectedLevel=selectedScan=null;}
    static void select(List<Report.Item> items){
        deselect();
        selectedLevel=Minecraft.getInstance().level;
        selectedScan=Observable.INSTANCE.getRESULTS();
        for(var e:items)glow.add(new Mark(e.pos(),"",new Overlay.Color(45,241,255,90),true));
    }

    // Project in the world pass, composite after terrain, particles and depth-writing shaders.
    static void hud(RenderGuiEvent.Post event){
        var mc=Minecraft.getInstance();
        if(mc.options.hideGui||mc.level==null)return;
        if(Scans.live&&mc.screen==null)
            event.getGuiGraphics().drawString(mc.font,"LIVE  •  "+Scans.sampleSeconds+" s   /   F8 to stop",7,7,Controls.MINT,true);
        if(labels.isEmpty())return;
        var gui=event.getGuiGraphics();
        var stack=gui.pose();
        for(var l:labels){
            stack.pushPose();
            stack.translate(l.x,l.y,0);
            stack.scale(l.scale,l.scale,1);
            int half=mc.font.width(l.text)/2;
            gui.drawString(mc.font,l.text,-half,-4,0xffffffff,false);
            stack.popPose();
        }
        labels.clear();
    }
    static void draw(RenderLevelStageEvent ev){
        if(ev.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES)return;
        labels.clear();
        var mc=Minecraft.getInstance();
        if(selectedLevel!=mc.level||selectedScan!=Observable.INSTANCE.getRESULTS())deselect();
        boolean show=Overlay.INSTANCE.getEnabled()&&Observable.INSTANCE.getRESULTS()!=null&&Lens.current();
        if(mc.level==null||!show&&!selected())return;
        var c=SubLevelContainer.getContainer(mc.level);
        if(c==null)return;
        if(show&&(container!=c||cached!=Overlay.INSTANCE.getBlocks()))index(c);
        var stack=ev.getPoseStack();
        var eye=ev.getCamera().getPosition();
        var settings=ClientSettings.INSTANCE;
        var clip=new org.joml.Matrix4f(ev.getProjectionMatrix()).mul(ev.getModelViewMatrix());
        int width=mc.getWindow().getGuiScaledWidth(),height=mc.getWindow().getGuiScaledHeight();
        BufferBuilder mesh=null;
        for(int pass=show?0:1;pass<2;pass++){
            boolean highlight=pass==1;
            for(var m:highlight?glow:marks){
                boolean plot=c.inBounds(m.pos);
                var ship=plot?WorldPoint.ship(c,m.pos):null;
                if(plot&&ship==null)continue;
                var pose=ship==null?null:ship.renderPose();
                var center=Vec3.atCenterOf(m.pos);
                var offset=(plot?pose.transformPosition(center):center).subtract(eye);
                double distance=highlight?(mc.options.getEffectiveRenderDistance()+2)*24:
                    m.block?settings.getMaxBlockDist():settings.getMaxEntityDist();
                if(offset.lengthSqr()>distance*distance||offset.lengthSqr()<0.001)continue;
                if(!highlight){
                    var v=clip.transform(new org.joml.Vector4f((float)offset.x,(float)offset.y,(float)offset.z,1));
                    if(v.w>0 && Math.abs(v.x)<=v.w && Math.abs(v.y)<=v.w){
                        float size=Math.clamp(height*.0125f*ev.getProjectionMatrix().m11()/v.w,.42f,1.8f);
                        labels.add(new Label((1+v.x/v.w)*width/2,(1-v.y/v.w)*height/2,size,m.label));
                    }
                }
                if(!m.block)continue;
                if(mesh==null)mesh=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
                stack.pushPose();
                stack.translate(offset.x,offset.y,offset.z);
                if(plot){
                    stack.mulPose(new Quaternionf(pose.orientation()));
                    var scale=pose.scale();
                    stack.scale((float)scale.x(),(float)scale.y(),(float)scale.z());
                }
                if(highlight)stack.scale(1.025f,1.025f,1.025f);
                var matrix=stack.last().pose();
                var color=m.color;
                for(int v:faces)mesh.addVertex(matrix,(v&1)-.5f,((v>>1)&1)-.5f,(v>>2)-.5f)
                    .setColor(color.getR(),color.getG(),color.getB(),color.getA());
                stack.popPose();
            }
        }
        if(mesh!=null){
            RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();
            RenderSystem.disableDepthTest();RenderSystem.depthMask(false);RenderSystem.disableCull();
            try{
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                BufferUploader.drawWithShader(mesh.buildOrThrow());
            }finally{
                RenderSystem.enableCull();RenderSystem.depthMask(true);RenderSystem.enableDepthTest();RenderSystem.disableBlend();
            }
        }
    }
}
