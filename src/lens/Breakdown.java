package lens;

import java.util.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

final class Breakdown {
    static final int[] COLORS={0xff49dec7,0xff75a9ff,0xffffac68,0xffbd92ff,0xffff758d,0xffa4de69,0xff59c9ff,0xffffd260,0xffe185ff,0xff68e5a1,0xffef865c,0xff8590fb};
    record Part(String name,String detail,double cost,int row){}
    record Slice(Part part,double start,double end,int color,String percent){}
    final List<Slice> slices=new ArrayList<>();
    final double total;
    int cx,cy,lx,ly,step,edge,offset,visible;
    float radius;
    static final float TILT=.70f;
    static final double TAU=2*Math.PI;
    Breakdown(List<Report.Item> items){
        var sums=new TreeMap<String,Double>();
        for(var item:items)sums.merge(item.type(),item.us(),Double::sum);
        total=sums.values().stream().mapToDouble(Double::doubleValue).sum();
        build(sums.entrySet().stream().sorted(Map.Entry.<String,Double>comparingByValue().reversed())
            .map(e->new Part(label(e.getKey()),e.getKey(),e.getValue(),0)).toList(),6);
    }
    Breakdown(Viewer viewer){
        var rows=viewer.rows;
        boolean machine=viewer.tab==5;
        var parts=new ArrayList<Part>();
        double sum=0;
        for(int i=0;i<rows.size();i++){
            var r=rows.get(i);
            if(machine&&r.item()!=null||r.cost()<=0||!Double.isFinite(r.cost()))continue;
            String name=r.name().replaceFirst("^[+−]  ","").replace("minecraft:overworld  /  ","");
            String detail=r.detail();
            if(r.item()!=null&&parts.size()<Settings.values[5])detail=viewer.point(r.item()).label();
            if(viewer.compare!=null)detail=r.value()+"  /  "+detail;
            parts.add(new Part(name,detail,r.cost(),i));sum+=r.cost();
        }
        total=sum;build(parts,Settings.values[5]);
    }
    void build(List<Part> parts,int limit){
        if(!(total>0)||!Double.isFinite(total))return;
        double sum=0;
        for(int i=0;i<Math.min(limit,parts.size());i++){
            boolean rest=i==limit-1&&parts.size()>limit;
            var p=rest?new Part("Other ("+(parts.size()-i)+")","Remaining entries",total-sum,-1):parts.get(i);
            if(p.cost<=0)continue;
            double start=sum/total;sum+=p.cost;
            int color=rest?0xff8292ad:shade(COLORS[i%COLORS.length],1f-.16f*(i/COLORS.length));
            slices.add(new Slice(p,start,sum/total,color,String.format(Locale.ROOT,"%.1f%%",100*p.cost/total)));
        }
    }
    static String label(String type){
        String s=type.substring(type.indexOf(':')+1).replace('_',' ');
        return s.isEmpty()?type:Character.toUpperCase(s.charAt(0))+s.substring(1);
    }
    int pick(double x,double y){
        if(step==0)return -1;
        if(x>=lx&&x<edge&&y>=ly&&y<ly+step*visible)return offset+(int)(y-ly)/step;
        double dx=x-cx,dy=(y-cy)/TILT;
        if(dx*dx+dy*dy>radius*radius)return -1;
        double angle=Math.atan2(dx,-dy)/TAU;
        if(angle<0)angle++;
        for(int i=0;i<slices.size();i++)if(angle<slices.get(i).end)return i;
        return -1;
    }
    void scroll(int delta){offset=Math.clamp(offset+delta,0,Math.max(0,slices.size()-visible));}
    static int shade(int c,float k){
        return 0xff000000|Math.min(255,(int)((c>>16&255)*k))<<16|Math.min(255,(int)((c>>8&255)*k))<<8|Math.min(255,(int)((c&255)*k));
    }
    void mesh(GuiGraphics g,int hover){
        g.flush();
        var pose=g.pose();
        pose.pushPose();
        pose.translate(cx,cy,160);
        pose.mulPose(com.mojang.math.Axis.XP.rotation((float)Math.acos(TILT)));
        Matrix4f m=pose.last().pose();
        float depth=radius*.24f;
        var b=Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_COLOR);
        for(int i=0;i<slices.size();i++){
            var s=slices.get(i);
            double gap=slices.size()==1?0:Math.min(.009,(s.end-s.start)*.18);
            double a=s.start*TAU+gap,z=s.end*TAU-gap;
            int n=Math.max(2,(int)Math.ceil((z-a)*radius*.85));
            float top=i==hover?radius*.075f:0;
            int c=shade(s.color,i==hover?1.18f:hover<0?1:.76f);
            for(int j=0;j<n;j++){
                double u=a+(z-a)*j/n,v=a+(z-a)*(j+1)/n;
                float x=(float)Math.sin(u)*radius,y=-(float)Math.cos(u)*radius;
                float X=(float)Math.sin(v)*radius,Y=-(float)Math.cos(v)*radius;
                b.addVertex(m,0,0,top).setColor(shade(c,1.12f));
                b.addVertex(m,x,y,top).setColor(shade(c,.94f-.1f*x/radius));
                b.addVertex(m,X,Y,top).setColor(shade(c,.94f-.1f*X/radius));
                wall(b,m,x,y,X,Y,top,-depth,shade(c,.61f-.19f*x/radius));
                if(j==0)wall(b,m,0,0,x,y,top,-depth,shade(c,.54f));
                if(j==n-1)wall(b,m,X,Y,0,0,top,-depth,shade(c,.46f));
            }
        }
        pose.popPose();
        RenderSystem.enableDepthTest();RenderSystem.disableCull();
        try{
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferUploader.drawWithShader(b.buildOrThrow());
        }finally{RenderSystem.enableCull();}
    }
    static void wall(BufferBuilder b,Matrix4f m,float x,float y,float X,float Y,float top,float bottom,int c){
        int dark=shade(c,.64f);
        b.addVertex(m,x,y,top).setColor(c);b.addVertex(m,X,Y,top).setColor(c);b.addVertex(m,x,y,bottom).setColor(dark);
        b.addVertex(m,X,Y,top).setColor(c);b.addVertex(m,X,Y,bottom).setColor(dark);b.addVertex(m,x,y,bottom).setColor(dark);
    }
    String draw(Controls ui,GuiGraphics g,int x,int y,int w,int h,int mx,int my){
        if(slices.isEmpty()){
            ui.text(g,"No timing data",x+8,y+h/2-4,Controls.MUTED,w-10);return null;
        }
        radius=Math.max(8,Math.min((h-6)/1.7f,w*.215f));
        cx=x+(int)(radius+5);cy=y+h/2-(int)(radius*.055f);lx=cx+(int)radius+8;edge=x+w-5;
        visible=Math.min(slices.size(),Math.max(1,h/12));
        step=Math.min(21,h/visible);ly=y+(h-step*visible)/2;
        int hover=pick(mx,my);
        mesh(g,hover);
        boolean wide=edge-lx>196;
        for(int i=0;i<visible;i++){
            var s=slices.get(i+offset);
            int top=ly+i*step,ty=top+(step-8)/2;
            if(hover==i+offset)ui.box(g,lx,top,edge-lx,step,Controls.HOVER);
            g.fill(lx+3,ty+1,lx+9,ty+7,s.color);
            ui.text(g,s.part.name,lx+14,ty,Controls.TEXT,edge-lx-(wide?128:56));
            if(wide)ui.text(g,Viewer.time(s.part.cost),edge-111,ty,Controls.MUTED,69);
            ui.text(g,s.percent,edge-39,ty,s.color,38);
        }
        if(visible<slices.size()){
            int bar=step*visible;
            g.fill(edge+1,ly,edge+3,ly+bar,Controls.HOVER);
            g.fill(edge+1,ly+bar*offset/slices.size(),edge+3,ly+bar*(offset+visible)/slices.size(),Controls.MINT);
        }
        if(hover<0)return null;
        var s=slices.get(hover);
        return s.part.name+"  /  "+s.part.detail+"  /  "+Viewer.time(s.part.cost)+"  /  "+s.percent+(s.part.row<0?"":"  /  Click to inspect");
    }
}
