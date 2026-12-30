package lens;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

final class Viewer extends Controls {
    final String[] tabs;
    final Library parent;
    final Comparison compare;
    final Set<List<Report.Item>> expanded=Collections.newSetFromMap(new IdentityHashMap<>());
    boolean live,advanced,pie;
    boolean graph(){return pie&&!meta();}
    public void tick(){
        if(!live||History.current==null||report==History.current)return;
        var next=History.current;
        int old=topRow;
        var anchors=new HashSet<net.minecraft.core.BlockPos>();
        for(var group:expanded)anchors.add(group.getFirst().pos());
        expanded.clear();
        var previous=subset;
        report=next;subset=null;
        if(local){
            area=new Area(report);
            if(tab==5&&!anchors.isEmpty())for(var group:area.machines())
                if(group.stream().anyMatch(i->anchors.contains(i.pos())))expanded.add(group);
        }
        rebuild();
        if(previous!=null&&!previous.isEmpty()){
            // Keep a drill-down open across live samples, including claims with duplicate names.
            String name=drillKey;
            var anchor=previous.getFirst();
            for(var row:rows){
                if(row.group==null||!row.name.equals(name))continue;
                if(tab==6&&row.group.stream().noneMatch(i->i.pos().equals(anchor.pos())))continue;
                subset=row.group;drillKey=row.name;drill=row.name+"  /  "+row.value;break;
            }
            if(subset!=null)rebuild();
        }
        scroll(old);
    }
    Breakdown chart;
    boolean snapshot(){return parent!=null&&!live;}
    int[] pages(){
        if(compare!=null)return new int[]{0,1,2,3};
        return advanced?new int[]{0,1,2,5,6,3,4}:new int[]{0,1,2,5,6};
    }
    boolean hasArea(){return !snapshot()||report.radius>0&&(compare==null||compare.before.radius>0);}
    WorldPoint point(Report.Item item){
        if(!snapshot())return WorldPoint.resolve(item);
        var loc=report.location(item);
        return loc==null?new WorldPoint(item.pos(),false,null):loc.point();
    }
    boolean canSave(Report.Item item){
        return point(item).pos()!=null&&(!snapshot()||report.waypointFile!=null);
    }
    static final int TOP=96,H=27;
    record Row(String name,String detail,String value,double cost,Report.Item item,List<Report.Item> group){}
    Report report;
    Area area;
    boolean local;
    boolean meta(){return compare==null&&(tab==3||tab==4);}
    double total(){return local?area.total():report.total;}
    void scope(boolean nearby){
        if(nearby&&!hasArea())return;
        local=nearby;chart=null;
        expanded.clear();
        if(compare!=null){reset();return;}
        if(local){
            if(meta())tab=0;
            area=new Area(report,snapshot());
        }else if(tab==5)tab=0;
        kind=0;
        reset();
    }
    List<Row> rows=new ArrayList<>();
    int left,right,topRow,tab,visible,kind;
    String status="",query="";
    EditBox search;
    List<Report.Item> subset;
    String drill="",drillKey="";
    boolean dragging;
    Viewer(Report report){this(report,null,null);}
    Viewer(Report report,Library parent,Report before){
        super("Sable Observable");
        this.report=report;
        this.parent=parent;
        compare=before==null?null:new Comparison(before,report);
        tabs=compare==null?new String[]{"Items","Chunks","Types","Traces","Info","Machines","Bases"}:Comparison.TABS;
    }
    public void onClose(){minecraft.setScreen(parent);}
    void download(String id,String page){
        tab=switch(Objects.toString(page,"")){case "chunks"->1;case "aggregated"->2;case "traces"->3;case "info"->4;default->0;};
        if(meta())advanced=true;
        status="Loading "+id+"…";rebuild();
        var client=minecraft;
        CompletableFuture.supplyAsync(()->Report.fetch(id)).whenCompleteAsync((result,error)->{
            if(client.screen!=this)return;
            if(error==null){report=result;scope(local);}
            else status="Download failed  /  "+(report.items.isEmpty()?"No local scan":"Showing latest local scan");
        },client);
    }
    protected void init(){
        left=Math.max(7,(width-660)/2);right=width-left;
        visible=Math.max(1,(height-TOP-24)/H);
        search=new EditBox(font,left+9,74,right-left-174,16,Component.literal("Filter report"));
        search.setBordered(false);search.setMaxLength(256);search.setHint(Component.literal("Filter by name or dimension…"));
        search.setValue(query);
        search.setResponder(q->{query=q;rebuild();});
        addRenderableWidget(search);
        rebuild();
    }
    boolean matchesItem(Report.Item e){
        if(query.startsWith("="))return e.type().equalsIgnoreCase(query.substring(1));
        return matches(e.type())||matches(e.dim())||matches(Breakdown.label(e.type()));
    }
    boolean matches(String text){return query.isBlank()||text.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));}
    static String time(double us){return String.format(Locale.ROOT,us>=1000?"%.2f ms/t":"%.2f μs/t",us>=1000?us/1000:us);}
    void rebuild(){
        chart=null;rows.clear();topRow=0;
        if(compare!=null){
            compare.compute(tab,local,kind);
            compare.costs.forEach((name,v)->{
                if(!matches(name))return;
                double change=v[1]-v[0];
                String detail=time(v[0])+" → "+time(v[1])+"   /   "+(int)v[2]+" → "+(int)v[3]+" entries";
                rows.add(new Row(name,detail,Comparison.delta(change),Math.abs(change),null,null));
            });
            rows.sort(Comparator.comparingDouble(Row::cost).reversed());
            return;
        }
        if(tab==6&&subset==null){
            var entries=local?area.items:report.items;
            var claims=snapshot()?report.claims:new HashMap<Long,Bases.Claim>();
            var dim=snapshot()?report.dimension:minecraft.level.dimension().location().toString();
            for(var base:Bases.group(entries,this::point,claims,dim,!snapshot())){
                if(!matches(base.name())&&base.items().stream().noneMatch(i->matches(i.type())))continue;
                double cost=base.items().stream().mapToDouble(Report.Item::us).sum();
                rows.add(new Row(base.name(),base.detail(),time(cost),cost,null,base.items()));
            }
            rows.sort(Comparator.comparingDouble(Row::cost).reversed());
            return;
        }
        if(meta()){
            for(var line:tab==3?report.traces:report.info)
                if(matches(line.title())||matches(line.detail()))rows.add(new Row(line.title(),line.detail(),"",0,null,null));
            return;
        }
        if(tab==5&&subset==null){
            for(var group:area.machines()){
                if(!query.isBlank()&&group.stream().noneMatch(i->matches(i.type())))continue;
                var first=group.getFirst();
                double cost=group.stream().mapToDouble(Report.Item::us).sum();
                String name=(group.size()==1?"Single  /  ":"")+first.type();
                String detail=group.size()+" blocks   ·   "+area.points.get(first).label() + (snapshot()?"":"   ·   Highlight");
                rows.add(new Row((expanded.contains(group)?"−  ":"+  ")+name,detail,time(cost),cost,null,group));
            }
            rows.sort(Comparator.comparingDouble(Row::cost).reversed());
            var headers=new ArrayList<>(rows);
            rows.clear();
            for(var header:headers){
                rows.add(header);
                if(expanded.contains(header.group))for(var item:header.group)
                    rows.add(new Row("    └ "+item.type(),"","",item.us(),item,null));
            }
            return;
        }
        var groups=new LinkedHashMap<String,List<Report.Item>>();
        for(var e:subset==null?(local?area.items:report.items):subset){
            if(kind==1&&!e.block()||kind==2&&e.block()||!matchesItem(e))continue;
            if(tab==0||subset!=null)rows.add(new Row(e.type(),"","",e.us(),e,null));
            else{
                String key=e.type();
                if(tab==1){
                    var point=local?area.points.get(e):point(e);
                    var pos=point.pos();
                    key=e.dim()+"  /  "+(pos==null?point.error():"Chunk "+(pos.getX()>>4)+", "+(pos.getZ()>>4));
                }
                groups.computeIfAbsent(key,k->new ArrayList<>()).add(e);
            }
        }
        groups.forEach((name,entries)->{
            double us=entries.stream().mapToDouble(Report.Item::us).sum();
            rows.add(new Row(name,entries.size()+" entries   ·   "+String.format(Locale.ROOT,"%.2f%%",100*us/Math.max(.0001,total()))+"   ·   View blocks and entities",time(us),us,null,entries));
        });
        if(!groups.isEmpty())rows.sort(Comparator.comparingDouble(Row::cost).reversed());
    }
    int tabX(int i){return left+(right-left)*i/pages().length;}
    void scroll(int value){topRow=Math.clamp(value,0,Math.max(0,rows.size()-visible));}
    public void render(GuiGraphics g,int mx,int my,float dt){
        frame(g,left,9,right-left,height-18,mx,my);
        g.fill(left+4,12,left+7,24,MINT);
        chip(g,left+10,10,39,"Full",!local,true);
        chip(g,left+51,10,50,"Local",local,hasArea());
        String summary=compare==null?(local?area.items.size():report.items.size())+" entries   /   "+time(total()):
            time(compare.previous)+" → "+time(compare.current)+"  "+Comparison.delta(compare.current-compare.previous);
        if(font.width(summary)>right-left-(compare==null?255:195))summary=compare==null?time(total()):Comparison.delta(compare.current-compare.previous);
        if(compare==null&&font.width(summary)>right-left-255)summary=String.format(Locale.ROOT,"%.1fms",total()/1000);
        text(g,summary,left+108,14,TEXT,right-left-(compare==null?255:191));
        if(compare!=null)text(g,History.title(compare.before)+" → "+History.title(report),left+5,31,MINT,right-left-10);
        else if(local){
            String counts="Blocks "+time(area.blocks)+"   •   Entities "+time(area.entities)+"   •   Ships "+time(area.ships);
            text(g,counts,left+5,31,MINT,right-left-(tab==5?80:10));
        }else text(g,snapshot()?History.title(report):"Sable Observable    /    "+report.source,left+5,31,MUTED,right-left-10);
        if(compare==null)chip(g,right-146,10,64,advanced?"Basic":"Advanced",advanced,true);
        chip(g,right-80,10,57,"Menu",false,true);
        chip(g,right-20,10,20,"×",false,true);
        var order=pages();
        for(int j=0;j<order.length;j++){
            int i=order[j];
            int x=tabX(j),end=tabX(j+1)-1;
            String label=tabs[i];
            if(compare==null&&font.width(label)>end-x-4)label=new String[]{"List","Area","Type","Trace","Info","Build","Base"}[i];
            chip(g,x,46,end-x,label,i==tab,i!=5||hasArea());
            if(i==tab)g.fill(x,62,end,63,MINT);
        }
        g.fill(left,69,right-158,88,ROW);
        if(search.isFocused())g.fill(left,87,right-158,88,MINT);
        search.render(g,mx,my,dt);
        chip(g,right-154,70,60,graph()?"Table":"Pie chart",graph(),!meta());
        if(tab==5)chip(g,right-67,29,67,"Settings",false,true);
        String action=subset!=null?"‹ Back":tab==5?"Collapse all":tab==6||meta()?"Clear filter":new String[]{"All types","Blocks","Entities"}[kind];
        chip(g,right-91,70,91,action,kind!=0&&tab<3,true);
        String tooltip=null;
        if(local&&compare==null&&my>=28&&my<=42&&(tab!=5||mx<right-67))tooltip="Blocks "+time(area.blocks)+"  /  Entities "+time(area.entities)+"  /  Ships (included) "+time(area.ships)+"  /  "+area.radius+" chunks render distance";
        if(my>=10&&my<27&&mx>=left+51&&mx<left+101)tooltip=!hasArea()?"Older exports have no local snapshot":snapshot()?"Loaded area at scan time":"Click to refresh loaded chunks in render distance";
        if(compare!=null&&my>=28&&my<=42)tooltip=History.title(compare.before)+" → "+History.title(report)+"  /  "+time(compare.previous)+" → "+time(compare.current);
        if(graph()){
            if(chart==null)chart=new Breakdown(this);
            String title=compare!=null?"Absolute change by "+tabs[tab]:subset!=null?drill:"Tick time by "+tabs[tab];
            text(g,title,left+7,TOP+1,MINT,right-left-14);
            tooltip=chart.draw(this,g,left,TOP+12,right-left,height-TOP-36,mx,my);
        }else if(rows.isEmpty())text(g,!query.isEmpty()?"No matches":report.items.isEmpty()?"Run an Observable scan to see results.":tab==3?"This scan contains no trace samples.":local?"No loaded entries in range":"No entries",left+9,TOP+9,MUTED,right-left-15);
        for(int i=0;!graph()&&i<visible&&i+topRow<rows.size();i++){
            int y=TOP+i*H;
            var row=rows.get(i+topRow);
            boolean hover=mx>=left&&mx<right&&my>=y&&my<y+H-1;
            g.fill(left,y,right-4,y+H-1,row.group!=null&&down(left,y,right-left,H)?0xff376663:hover?HOVER:ROW);
            if(tab==5&&row.item!=null)g.fill(left+9,y,left+11,y+H,0xff3ea89d);
            String detail=row.detail;
            String name=row.name;
            if(!advanced&&compare==null&&(row.item!=null||tab==2)){
                name=(tab==5?"    └ ":"")+Breakdown.label(name);
            }
            int edge=right-10;
            if(row.item!=null){
                var item=row.item;
                var point=point(item);
                detail=(item.block()?"Block":"Entity")+"  ·  "+point.label();
                if(advanced)detail+="  ·  "+item.ticks()+" ticks  ·  "+String.format(Locale.ROOT,"%.2f%%",100*row.cost/Math.max(.0001,total()))+"  ·  "+item.dim();
                if(hover&&mx<right-107)tooltip=item.type()+"  /  "+item.dim()+"  /  "+point.label()+"  /  "+item.ticks()+" ticks";
                chip(g,right-107,y+5,55,"Waypoint",true,canSave(item));
                chip(g,right-49,y+5,41,"Xaero",true,!snapshot()&&point.error()==null);
                if(hover&&mx>=right-49&&snapshot())tooltip="Map is only available in a live report";
                if(hover&&mx>=right-107&&mx<right-52&&!canSave(item))tooltip=point.error()==null?"No saved Xaero world":point.error();
                edge=right-111;
            }else if(hover)tooltip=row.name+"  /  "+detail;
            if(!meta()){
                String value=row.item==null?row.value:time(row.cost);
                int valueX=edge-font.width(value);
                text(g,value,valueX,y+9,compare!=null&&value.startsWith("+")?0xffff9a83:MINT,edge-valueX);
                edge=valueX-6;
                int bar=(int)((right-left-5)*row.cost/Math.max(.0001,rows.getFirst().cost));
                g.fill(left,y+25,left+bar,y+26,0xff3ea89d);
            }
            text(g,name,left+7,y+3,TEXT,edge-left-8);
            text(g,detail,left+7,y+14,MUTED,(row.item!=null?right-111:right-9)-left-8);
        }
        if(!graph()&&rows.size()>visible){
            int h=visible*H,thumb=Math.max(8,h*visible/rows.size());
            int start=TOP+(h-thumb)*topRow/(rows.size()-visible);
            g.fill(right-3,TOP,right,TOP+h,ROW);g.fill(right-3,start,right,start+thumb,MINT);
        }
        String foot=compare!=null?"Change by "+tabs[tab]+"  /  + slower    − faster":status.isEmpty()?(subset!=null?drill:local?area.radius+" chunk radius  /  "+area.chunks+" active chunks"+(snapshot()?"  /  Saved area":"  /  Click Local to refresh"):report.source):status;
        if(OverlayPass.selected()){
            chip(g,left,height-21,78,"Clear glow",true,true);
        }
        int pad=OverlayPass.selected()?82:4;
        text(g,foot,left+pad,height-17,status.isEmpty()?MUTED:MINT,right-left-85-pad);
        String count=graph()?time(chart.total):Math.min(topRow+visible,rows.size())+" / "+rows.size();
        text(g,count,right-5-font.width(count),height-17,MUTED,85);
        if(tooltip!=null&&!dragging)g.renderTooltip(font,font.split(Component.literal(tooltip),Math.min(width-35,340)),mx,my);
    }
    void reset(){subset=null;status="";if(search.getValue().isEmpty())rebuild();else search.setValue("");}
    public boolean mouseClicked(double x,double y,int button){
        if(button!=0||x<left||x>=right)return super.mouseClicked(x,y,button);
        press(x,y);
        if(compare==null&&hit(x,y,right-146,10,64,16)){
            advanced=!advanced;
            if(!advanced&&meta()){tab=0;reset();}
            return true;
        }
        if(hit(x,y,right-80,10,57,16)){minecraft.setScreen(parent!=null?parent:new Library(this));return true;}
        if(y>=10&&y<27&&x>=right-20){onClose();return true;}
        if(y>=height-21&&x<left+78&&OverlayPass.selected()){OverlayPass.deselect();status="";return true;}
        if(y>=10&&y<27&&x>=left+10&&x<left+101){scope(x>=left+51);return true;}
        if(y>=46&&y<64){
            var order=pages();
            for(int j=order.length-1;j>=0;j--)if(x>=tabX(j)){
                int i=order[j];
                if(i==5&&!hasArea())return true;
                tab=i;
                if(compare!=null){reset();return true;}
                if(tab==5)scope(true);
                else if(meta())scope(false);
                else if(local)scope(true);
                else reset();
                break;
            }
            return true;
        }
        if(tab==5&&hit(x,y,right-67,29,67,16)){minecraft.setScreen(new Settings(this));return true;}
        if(!meta()&&hit(x,y,right-154,70,60,16)){pie=!pie;return true;}
        if(y>=69&&y<88&&x>=right-91){
            if(subset!=null||meta()||tab==6)reset();else if(tab==5){expanded.clear();reset();}else{kind=(kind+1)%3;rebuild();}return true;
        }
        if(graph()&&y>=TOP){
            int index=chart==null?-1:chart.pick(x,y);
            if(index>=0){
                int idx=chart.slices.get(index).part().row();
                if(idx<0)return true;
                var row=rows.get(idx);
                pie=false;
                if(row.group!=null&&tab==5){
                    expanded.add(row.group);
                    if(!snapshot())OverlayPass.select(row.group);
                    rebuild();scroll(idx);
                }else if(row.group!=null){
                    subset=row.group;drillKey=row.name;drill=row.name+"  /  "+row.value;
                    if(tab==6)search.setValue("");
                    rebuild();
                }else scroll(idx);
            }
            return true;
        }
        if(y>=TOP&&y<TOP+visible*H){
            setFocused(null);
            if(x>=right-4){dragging=true;drag(y);return true;}
            int idx=topRow+(int)(y-TOP)/H;
            if(idx<rows.size()){
                var row=rows.get(idx);
                if(row.group!=null){
                    if(tab==5){
                        int old=topRow;
                        if(!expanded.remove(row.group)){
                            expanded.add(row.group);
                            if(!snapshot())OverlayPass.select(row.group);
                        }else if(!snapshot())OverlayPass.deselect();
                        rebuild();
                        scroll(idx==old+visible-1&&visible>1?old+1:old);
                    }else{
                        subset=row.group;drillKey=row.name;drill=row.name+"  /  "+row.value;status="";
                        if(tab==6)search.setValue("");
                        rebuild();
                    }
                }
                else if(row.item!=null&&y>=TOP+(idx-topRow)*H+5&&y<TOP+(idx-topRow)*H+21){
                    if(x>=right-107&&x<right-52&&canSave(row.item))status=snapshot()?History.waypoint(report,row.item):WorldPoint.save(row.item,point(row.item));
                    if(x>=right-49&&x<right-8&&!snapshot()&&point(row.item).pos()!=null)status=WorldPoint.map(point(row.item),this);
                }
            }
            return true;
        }
        return super.mouseClicked(x,y,button);
    }
    void drag(double y){scroll((int)((y-TOP)*rows.size()/(visible*H))-visible/2);}
    public boolean mouseDragged(double x,double y,int b,double dx,double dy){
        if(dragging){drag(y);return true;}return super.mouseDragged(x,y,b,dx,dy);
    }
    public boolean mouseReleased(double x,double y,int b){dragging=false;return super.mouseReleased(x,y,b);}
    public boolean mouseScrolled(double x,double y,double dx,double dy){if(graph()&&chart!=null){chart.scroll(-(int)Math.signum(dy));return true;}scroll(topRow-(int)Math.signum(dy)*3);return true;}
    public boolean keyPressed(int key,int scan,int mods){
        if(key==GLFW.GLFW_KEY_ESCAPE&&subset!=null){reset();return true;}
        if(key==GLFW.GLFW_KEY_PAGE_DOWN||key==GLFW.GLFW_KEY_PAGE_UP){scroll(topRow+(key==GLFW.GLFW_KEY_PAGE_DOWN?visible:-visible));return true;}
        return super.keyPressed(key,scan,mods);
    }
}
