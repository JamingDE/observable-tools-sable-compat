package lens;

import java.nio.file.*;
import java.util.Properties;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class Settings extends Controls {
    private static final String[] keys={"reach","density","radius","links","transport","slices","liveSeconds","experimental"};
    private static final String[] labels={"Neighbour distance","Core neighbours","Machine radius","Shafts, belts & pipes","Transport radius","Pie slices","Live interval"};
    private static final String[] hints={
        "How far to look for neighbouring blocks. One block uses only faces.",
        "Minimum nearby cores needed to spread a group. Higher values split sparse chains.",
        "Maximum distance a core can grow from its seed, in blocks.",
        "Attach gives a connector one owner. Separate groups transport alone. Merge treats it like a core.",
        "Maximum radius of a transport-only group. Ignored in Merge mode.",
        "Maximum named segments and Other combined in report charts. Scroll the legend to see more.",
        "Live scans cover this many seconds. Each waits for the last result before starting. Hold Shift to step by 5."
    };
    static final int[] defaults={2,3,5,0,4,12,1,0},min={1,1,1,0,1,4,1,0},max={4,8,24,2,24,32,60,1};
    static final int[] values=defaults.clone();
    static Path file(){return History.game().resolve("config/observable-sable-tools.properties");}
    static {
        if(Files.isRegularFile(file()))try(var in=Files.newInputStream(file())){
            var props=new Properties();props.load(in);
            for(int i=0;i<keys.length;i++)
                values[i]=Math.clamp(Integer.parseInt(props.getProperty(keys[i],""+defaults[i])),min[i],max[i]);
        }catch(Exception e){History.log(e);}
    }
    static boolean experimental(){return values[7]==1;}
    static int seconds(){return values[6];}
    private void updateFeatures(){
        if(!experimental()){
            if(Scans.live)Scans.stop("");
            Scans.message="";
            Heatmap.clear();
        }
    }
    private int rows(){return experimental()?7:6;}
    private int top(int i){return y+26+i*((h-54)/7);}
    final Screen parent;
    int x,y,w,h;
    Settings(Screen parent){super("Settings");this.parent=parent;}
    protected void init(){w=Math.min(410,width-20);h=Math.min(224,height-20);x=(width-w)/2;y=(height-h)/2;}
    public void onClose(){
        var props=new Properties();
        for(int i=0;i<keys.length;i++)props.setProperty(keys[i],""+values[i]);
        try(var out=Files.newOutputStream(file())){props.store(out,"Observable Sable Tools");}
        catch(Exception e){History.log(e);History.warning="Settings could not be saved";}
        if(parent instanceof Viewer v&&v.local){v.area.machines=null;v.expanded.clear();}
        minecraft.setScreen(parent);
    }
    public void render(GuiGraphics g,int mx,int my,float dt){
        frame(g,x,y,w,h,mx,my);
        text(g,"Settings",x+8,y+8,MINT,w-142);
        chip(g,x+w-130,y+4,126,experimental()?"[x] Experimental":"[ ] Experimental",experimental(),true);
        String tip=hit(mx,my,x+w-130,y+4,126,16)?"Show Live mode and the OS heatmap in Xaero. Turning this off stops both.":null;
        for(int i=0;i<rows();i++){
            int t=top(i);
            box(g,x,t,w,20,ROW);
            text(g,labels[i],x+8,t+6,TEXT,w-140);
            chip(g,x+w-124,t+2,22,"−",false,values[i]>min[i]);
            String label=i==3?new String[]{"Attach","Separate","Merge"}[values[i]]:values[i]+(i==6?" s":"");
            g.drawCenteredString(font,label,x+w-65,t+6,MINT);
            chip(g,x+w-27,t+2,22,"+",false,values[i]<max[i]);
            if(hit(mx,my,x,t,w,20))tip=hints[i];
        }
        chip(g,x+4,y+h-22,82,"Defaults",false,true);
        chip(g,x+w-86,y+h-22,82,"Done",true,true);
        if(tip!=null)g.renderTooltip(font,font.split(Component.literal(tip),Math.min(w-25,250)),mx,my);
    }
    public boolean mouseClicked(double mx,double my,int b){
        if(b!=0)return false;
        press(mx,my);
        if(hit(mx,my,x+w-130,y+4,126,16)){values[7]=1-values[7];updateFeatures();return true;}
        if(hit(mx,my,x+4,y+h-22,82,16)){System.arraycopy(defaults,0,values,0,values.length);updateFeatures();return true;}
        if(hit(mx,my,x+w-86,y+h-22,82,16))onClose();
        for(int i=0;i<rows();i++){
            int t=top(i)+2;
            int delta=i==6&&hasShiftDown()?5:1;
            if(hit(mx,my,x+w-124,t,22,16)&&values[i]>min[i])values[i]=Math.max(min[i],values[i]-delta);
            if(hit(mx,my,x+w-27,t,22,16)&&values[i]<max[i])values[i]=Math.min(max[i],values[i]+delta);
        }
        return true;
    }
}
