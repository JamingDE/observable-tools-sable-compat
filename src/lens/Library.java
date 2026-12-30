package lens;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class Library extends Controls {
    final Screen parent;
    int x,y,w,h,hero,actions,list,row,foot;
    Report before,selected;
    Breakdown chart;
    boolean confirm,follow=true;
    Report lastSeen;
    int columns(){return Settings.experimental()?4:3;}
    int start(int i){return x+w*i/columns();}
    int action(int column){return column==0||Settings.experimental()?column:column+1;}
    int actionAt(double mx){
        for(int i=0;i<columns();i++)if(mx>=start(i)&&mx<start(i+1)-2)return action(i);
        return -1;
    }
    public boolean mouseScrolled(double mx,double my,double dx,double dy){
        if(chart!=null)chart.scroll(-(int)Math.signum(dy));return true;
    }
    public void tick(){
        if(before!=null&&!History.runs.contains(before))before=null;
        if(History.current!=lastSeen){
            lastSeen=History.current;
            if(lastSeen!=null&&follow){
                boolean keep=confirm;
                select(lastSeen);confirm=keep;
            }
        }
    }
    String status="";
    Library(Screen parent){super("Observable Sable Tools");this.parent=parent;History.start();Scans.check();}
    protected void init(){
        w=Math.min(560,width-22);x=(width-w)/2;
        h=Math.min(350,height-16);y=(height-h)/2;
        layoutRows();tick();
    }
    void layoutRows(){
        int standard=Math.clamp((h-174)/4,21,36);
        int slots=Scans.inProgress()?4:3;
        row=Math.max(18,3*standard/slots);
        foot=y+h-17;list=foot-slots*row-4;actions=list-21;hero=actions-y-48;
    }
    public void onClose(){minecraft.setScreen(parent);}
    boolean live(){return selected!=null&&selected==History.current&&minecraft.level!=null;}
    void select(Report r){selected=r;chart=new Breakdown(r.items);status="";confirm=false;}
    void open(boolean local,boolean advanced,String type){
        if(selected==null)return;
        var viewer=new Viewer(selected,this,null);
        viewer.live=live();
        viewer.advanced=advanced;
        viewer.query=type==null?"":"="+type;
        minecraft.setScreen(viewer);
        if(local)viewer.scope(true);
    }
    void progress(GuiGraphics g){
        double fraction=Scans.progress();
        int fill=(int)Math.round(w*fraction),mid=list+(row-2)/2;
        String label=fraction>=1?"Processing report…":Scans.liveRequest?"Live sample":"Scanning…";
        String value=fraction>=1?"Waiting for data":(int)(fraction*100)+"%   /   "+Math.max(1,(long)Math.ceil((Scans.finish-System.nanoTime())/1e9))+" s left";
        for(int pass=0;pass<2;pass++){
            if(pass==1){
                if(fill==0)break;
                g.enableScissor(x,list,x+fill,list+row-2);
            }
            box(g,x,list,w,row-2,pass==0?0xff303441:0xff194748);
            text(g,label,x+9,mid-4,pass==0?0xff9499a2:TEXT,w-130);
            text(g,value,x+w-10-font.width(value),mid-4,pass==0?0xffb0b3bc:MINT,120);
            if(pass==1)g.disableScissor();
        }
        if(fill>0)g.fill(x,list+row-4,x+fill,list+row-2,MINT);
        if(fill>0&&fill<w)g.fill(x+fill-1,list+1,x+fill,list+row-3,0x8858e4ca);
    }
    public void render(GuiGraphics g,int mx,int my,float dt){
        layoutRows();
        frame(g,x,y,w,h,mx,my);
        var runs=History.runs;
        if(!runs.isEmpty()&&!live()&&!runs.contains(selected))select(runs.getFirst());
        box(g,x+2,y+2,18,16,MINT);
        text(g,"OS",x+5,y+6,PANEL,14);
        text(g,w<355?"Reports":"Observable Sable Tools",x+26,y+6,TEXT,w-214);
        chip(g,x+w-184,y+2,64,"TPS graph",false,minecraft.level!=null);
        chip(g,x+w-117,y+2,92,"Clear waypoints",false,true);
        chip(g,x+w-22,y+2,22,"×",false,true);
        boolean overlay=observable.client.Overlay.INSTANCE.getEnabled();
        String[] bar={Scans.pending&&!Scans.live?"Scanning…":"Start scan",Scans.live?"Stop live":"Live mode",overlay?"Overlay on":"Overlay off","Settings"};
        boolean[] enabled={Scans.ready()&&!Scans.live,Scans.live||Scans.ready()&&overlay,minecraft.level!=null,true};
        for(int i=0;i<columns();i++){
            int id=action(i);
            chip(g,start(i),y+22,start(i+1)-start(i)-2,bar[id],id==1&&Scans.live||id==2&&overlay,enabled[id]);
        }
        int panel=y+43;
        box(g,x,panel,w,hero,ROW);
        String tip=null;
        if(selected==null&&Scans.inProgress()){
            text(g,"Collecting profiling data",x+12,panel+hero/2-12,MINT,w-20);
            text(g,"The report will open here when ready.",x+12,panel+hero/2+3,TEXT,w-20);
        }else if(selected==null){
            text(g,History.loading.isDone()?"No reports yet":"Reading reports…",x+12,panel+hero/2-13,MINT,w-20);
            text(g,"Run a scan with Observable, then press F8.",x+12,panel+hero/2+1,TEXT,w-20);
        }else{
            int side=w/3;
            text(g,live()?(Scans.live?"LIVE   /   "+Scans.sampleSeconds+" s":"LATEST"):"SAVED REPORT",x+9,panel+8,MINT,side-12);
            text(g,Viewer.time(selected.total),x+9,panel+hero/2-11,TEXT,side-12);
            text(g,selected.items.size()+" entries",x+9,panel+hero/2+1,MUTED,side-12);
            text(g,selected.ticks+" ticks",x+9,panel+hero-13,MUTED,side-12);
            g.fill(x+side,panel+6,x+side+1,panel+hero-6,0xff34435a);
            text(g,"Tick time by type",x+side+9,panel+6,MUTED,w-side-14);
            tip=chart.draw(this,g,x+side+2,panel+16,w-side-2,hero-16,mx,my);
        }
        int a=w/3;
        chip(g,x,actions,a-2,"Open report",true,selected!=null);
        chip(g,x+a,actions,a-1,"Local area",false,live()||selected!=null&&selected.radius>0);
        chip(g,x+2*a+1,actions,w-2*a-1,"Advanced",false,selected!=null);
        if(hit(mx,my,x+a,actions,a-1,16))tip=live()?"Filter to loaded chunks in render distance":"Use the loaded area saved at scan time";
        if(hit(mx,my,x+2*a+1,actions,w-2*a-1,16))tip="Show technical IDs, ticks, timing shares, traces and scan info";
        int shift=Scans.inProgress()?1:0;
        if(shift!=0)progress(g);
        for(int i=0;i<runs.size();i++){
            var r=runs.get(i);
            int top=list+(i+shift)*row,mid=top+(row-2)/2;
            boolean hover=hit(mx,my,x,top,w,row-2);
            box(g,x,top,w,row-2,hover?HOVER:selected==r?0xff20374a:ROW);
            g.fill(x+1,top+2,x+3,top+row-4,before==r?0xffffba77:selected==r?MINT:0xff435674);
            text(g,History.title(r),x+9,mid-4,TEXT,w-159);
            text(g,Viewer.time(r.total),x+w-147,mid-4,selected==r?MINT:MUTED,72);
            chip(g,x+w-72,mid-8,68,before==r?"Cancel":before==null?"Compare":"After",before==r,runs.size()>1);
            if(hover&&mx<x+w-72)tip=History.title(r)+"  /  Click to preview";
        }
        if(hit(mx,my,x,y+22,w,16)){
            int idx=actionAt(mx);
            tip=switch(idx){
                case 0->Scans.ready()?"Start a normal Observable profile":minecraft.level==null?"Join a world to scan":"Waiting for profiler availability or server permission";
                case 1->!overlay?"Enable the overlay first":"Repeat "+Settings.seconds()+"-second scans until stopped or the overlay is disabled";
                case 2->"Toggle Observable's block overlay";
                default->"Machine grouping and chart detail";
            };
        }
        if(!confirm&&!follow&&History.current!=null)chip(g,x+w-80,foot,80,"Latest",true,true);
        if(confirm){
            text(g,"Clear OS waypoints in all worlds?",x+4,foot+4,0xffffba77,w-121);
            chip(g,x+w-114,foot,54,"Remove",true,true);
            chip(g,x+w-57,foot,57,"Cancel",false,true);
        }else{
            String hint=before!=null?"Select the second report with After":runs.isEmpty()?"Recent scans will appear here":"Recent runs   /   Select a run to preview its tick time";
            if(before==null&&minecraft.level!=null&&!Scans.message.isEmpty())hint=Scans.message;
            text(g,!status.isEmpty()?status:History.warning.isEmpty()?hint:History.warning,x+4,foot+4,MUTED,w-(!follow&&History.current!=null?88:8));
        }
        if(tip!=null)g.renderTooltip(font,font.split(Component.literal(tip),Math.min(width-35,340)),mx,my);
    }
    public boolean mouseClicked(double mx,double my,int b){
        if(b!=0||mx<x||mx>=x+w)return false;
        layoutRows();
        press(mx,my);
        if(hit(mx,my,x+w-22,y+2,22,16)){onClose();return true;}
        if(hit(mx,my,x+w-117,y+2,92,16)){confirm=!confirm;before=null;return true;}
        if(confirm){
            if(hit(mx,my,x+w-114,foot,54,16))status=Markers.clear();
            confirm=false;return true;
        }
        if(hit(mx,my,x+w-184,y+2,64,16)&&minecraft.level!=null){
            minecraft.setScreen(new TpsGraph(this));return true;
        }
        if(!follow&&History.current!=null&&hit(mx,my,x+w-80,foot,80,16)){
            follow=true;select(History.current);return true;
        }
        if(my>=y+22&&my<y+38){
            status="";
            int id=actionAt(mx);
            if(id<0)return true;
            if(id==0){
                if(Scans.ready()&&!Scans.live){follow=true;Scans.start(false);}
            }else if(id==1){
                if(Scans.live)Scans.stop("Live stopped");
                else if(Scans.ready()&&observable.client.Overlay.INSTANCE.getEnabled()){
                    minecraft.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(ok->{
                        minecraft.setScreen(this);
                        if(ok){follow=true;Scans.start(true);}
                    },Component.literal("Start live profiling?"),Component.literal("Repeats "+Settings.seconds()+"-second server scans. Each may upload a report. Live notifications are hidden locally. Use with server permission. Stop here or turn the overlay off.")));
                }
            }else if(id==2){
                if(minecraft.level!=null){
                    var overlay=observable.client.Overlay.INSTANCE;
                    overlay.setEnabled(!overlay.getEnabled());
                    if(!overlay.getEnabled()&&Scans.live)Scans.stop("Live stopped • overlay disabled");
                }
            }else minecraft.setScreen(new Settings(this));
            return true;
        }
        if(selected==null)return false;
        int slice=chart.pick(mx,my);
        if(slice>=0){var part=chart.slices.get(slice).part();if(part.row()>=0)open(false,false,part.detail());return true;}
        if(my>=actions&&my<actions+16){
            int a=w/3;
            if(mx<x+a)open(false,false,null);
            else if(mx>=x+2*a+1)open(false,true,null);
            else if(live()||selected.radius>0)open(true,false,null);
            return true;
        }
        if(my<list||my>=foot-4)return false;
        int idx=(int)(my-list)/row-(Scans.inProgress()?1:0);
        if(idx<0)return true;
        if(idx>=History.runs.size())return false;
        var r=History.runs.get(idx);
        if(mx>=x+w-72){
            if(History.runs.size()<2)return true;
            if(before==null)before=r;
            else if(before==r)before=null;
            else{minecraft.setScreen(new Viewer(r,this,before));before=null;}
        }else {follow=r==History.current;select(r);}
        return true;
    }
}
