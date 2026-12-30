package lens;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import static lens.Tps.SECOND;

final class TpsGraph extends Controls {
    private static final int[] WINDOWS={30,120,600};
    private static final String[] LABELS={"30 s","2 min","10 min"};
    private final Library parent;
    private int x,y,w,h,left,right,top,bottom,range=0;
    private long end,paused;
    private List<Tps.Sample> frozen;
    private List<Tps.Event> marks;
    TpsGraph(Library parent){super("TPS monitor");this.parent=parent;}
    public void onClose(){minecraft.setScreen(parent);}
    protected void init(){
        w=Math.min(width-22,670);h=Math.min(355,height-18);
        x=(width-w)/2;y=(height-h)/2;
        left=x+27;right=x+w-12;top=y+80;bottom=y+h-46;
    }
    private long span(){return WINDOWS[range]*SECOND;}
    private float px(long time){return right+(right-left)*(float)((time-end)/(double)span());}
    private float py(double tps){return bottom-(float)(tps*(bottom-top)/20);}
    private static String value(double rate){return String.format(Locale.ROOT,"%.2f",rate);}
    private static int tint(double rate){
        if(rate>=18)return MINT;
        if(rate>=14)return 0xffffce72;
        return 0xffff786a;
    }
    private void toggle(){
        if(frozen==null){
            paused=System.nanoTime();frozen=List.copyOf(Tps.samples);marks=List.copyOf(Tps.events);
        }else{frozen=null;marks=null;}
    }
    private void curve(GuiGraphics g,Collection<Tps.Sample> data){
        g.flush();
        var m=g.pose().last().pose();
        BufferBuilder b=null;
        float lastX=0,lastY=0;
        long prev=0;
        int previousColor=MINT;
        for(var sample:data){
            if(sample.end()<end-span()||sample.end()>end)continue;
            float ax=px(sample.start()),bx=px(sample.end()),by=py(sample.rate());
            int color=tint(sample.rate());
            if(b==null)b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            if(prev!=sample.start()){
                lastX=ax;lastY=by;previousColor=color;
            }
            // Keep the fill and line separate so a short dip retains its full height.
            b.addVertex(m,lastX,lastY,0).setColor(previousColor&0x48ffffff);
            b.addVertex(m,lastX,bottom,0).setColor(previousColor&0x05ffffff);
            b.addVertex(m,bx,bottom,0).setColor(color&0x05ffffff);
            b.addVertex(m,bx,by,0).setColor(color&0x48ffffff);
            float dx=bx-lastX,dy=by-lastY,len=(float)Math.hypot(dx,dy);
            float nx=len==0?0:-dy/len,ny=len==0?1:dx/len;
            b.addVertex(m,lastX-nx,lastY-ny,1).setColor(previousColor);
            b.addVertex(m,lastX+nx,lastY+ny,1).setColor(previousColor);
            b.addVertex(m,bx+nx,by+ny,1).setColor(color);
            b.addVertex(m,bx-nx,by-ny,1).setColor(color);
            lastX=bx;lastY=by;prev=sample.end();previousColor=color;
        }
        if(b==null)return;
        RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();RenderSystem.disableCull();
        try{
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferUploader.drawWithShader(b.buildOrThrow());
        }finally{RenderSystem.enableCull();RenderSystem.disableBlend();}
    }
    private String age(long stamp){return String.format(Locale.ROOT,"%.1f s ago",(end-stamp)/(double)SECOND);}
    public void render(GuiGraphics g,int mx,int my,float dt){
        frame(g,x,y,w,h,mx,my);
        end=frozen==null?System.nanoTime():paused;
        Collection<Tps.Sample> data=frozen==null?Tps.samples:frozen;
        Collection<Tps.Event> events=frozen==null?Tps.events:marks;
        boolean remote=minecraft.getSingleplayerServer()==null;
        chip(g,x+3,y+3,64,"Reports",false,true);
        chip(g,x+70,y+3,64,"TPS graph",true,true);
        chip(g,x+w-84,y+3,58,frozen==null?"Pause":"Resume",frozen!=null,true);
        chip(g,x+w-23,y+3,20,"×",false,true);
        for(int i=0;i<3;i++)chip(g,x+w-139+i*46,y+25,43,LABELS[i],range==i,true);
        Tps.Sample latest=null,focus=null;
        double low=20;
        boolean hover=hit(mx,my,left,top-34,right-left+1,bottom-top+37);
        long cursor=end-Math.round((right-mx)*(double)span()/(right-left));
        for(var s:data){
            if(s.end()<end-span()||s.end()>end)continue;
            latest=s;low=Math.min(low,s.rate());
            if(cursor>=s.start()&&cursor<=s.end())focus=s;
        }
        if(latest==null)text(g,frozen!=null?"Paused":"Collecting timing…",x+7,y+29,MUTED,w-150);
        else{
            text(g,value(latest.rate())+" TPS",x+7,y+29,tint(latest.rate()),71);
            text(g,"Low "+value(low),x+80,y+29,MUTED,w-222);
        }
        box(g,x+3,top-34,w-6,bottom-top+56,0xff0d1525);
        for(int i=0;i<=20;i++){
            int t=Math.round(py(i));
            if(i%5==0)text(g,Integer.toString(i),x+9,t-4,tint(i),16);
            g.fill(left,t,right+1,t+1,i%5==0?0xff304058:0xff162236);
        }
        int divisions=w<400?3:6;
        for(int i=0;i<=divisions;i++){
            int u=left+(right-left)*i/divisions;
            g.fill(u,top,u+1,bottom,0xff283749);
            int seconds=WINDOWS[range]*(divisions-i)/divisions;
            String label=seconds==0?(frozen==null?"Now":"End"):seconds>=60&&seconds%60==0?seconds/60+"m":seconds+"s";
            text(g,label,u-font.width(label)/2,bottom+7,MUTED,35);
        }
        g.enableScissor(left-1,top-3,right+3,bottom+4);
        curve(g,data);
        g.disableScissor();
        var nearby=new ArrayList<String>();
        int[] lane={left,left};
        for(var e:events){
            if(e.time()<end-span()||e.time()>end)continue;
            int u=Math.round(px(e.time()));
            int c=e.color();
            for(int t=top-5;t<=bottom;t+=5)g.fill(u,t,u+1,t+3,c&0x9fffffff);
            g.fill(u-2,top-6,u+3,top-3,c);
            if(hover&&Math.abs(u-mx)<=5)nearby.add(e.name()+" • "+age(e.time()));
            int len=Math.min(font.width(e.name()),Math.min(126,right-left-6));
            int start=Math.max(left,Math.min(u,right-len));
            for(int i=0;i<2;i++)if(start>=lane[i]){
                int t=top-31+i*11;
                text(g,e.name(),start,t,c,len);
                g.fill(u,t+9,u+1,top-6,c&0x8fffffff);
                lane[i]=start+len+6;break;
            }
        }
        if(latest!=null){
            int a=Math.round(px(latest.end())),b=Math.round(py(latest.rate()));
            g.fill(a-2,b-2,a+3,b+3,tint(latest.rate()));
        }
        String source=latest!=null?(remote?"Estimated • ":"")+latest.source():
            remote?"Timing packets   /   World "+Tps.worldPackets+"   Create "+Tps.createPackets+"   Sable "+Tps.snapshots:
                "Integrated server • 5 ticks per sample";
        if(latest!=null&&end-latest.end()>2*SECOND)source+="   /   Last update "+age(latest.end());
        text(g,source,x+7,y+h-15,MUTED,w-14);
        if(hover){
            g.fill(mx,top-2,mx+1,bottom+1,0xafffffff);
            String tip=age(cursor);
            if(focus!=null){
                int dotY=Math.round(py(focus.rate()));
                g.fill(mx-2,dotY-2,mx+3,dotY+3,tint(focus.rate()));
                tip+="   /   "+value(focus.rate())+" TPS   /   "+focus.source();
            }
            for(int i=0;i<Math.min(6,nearby.size());i++)tip+="\n"+nearby.get(i);
            if(nearby.size()>6)tip+="\n+"+(nearby.size()-6)+" more";
            g.renderTooltip(font,font.split(Component.literal(tip),Math.min(w-20,280)),mx,my);
        }
    }
    public boolean mouseClicked(double mx,double my,int button){
        if(button!=0)return false;
        press(mx,my);
        if(hit(mx,my,x+3,y+3,64,16)){onClose();return true;}
        if(hit(mx,my,x+w-23,y+3,20,16)){minecraft.setScreen(null);return true;}
        if(hit(mx,my,x+w-84,y+3,58,16)){toggle();return true;}
        for(int i=0;i<3;i++)if(hit(mx,my,x+w-139+i*46,y+25,43,16)){range=i;return true;}
        return false;
    }
}
