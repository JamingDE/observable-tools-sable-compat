package lens;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

final class Library extends Controls {
    final Screen parent;
    int x,y,w,h;
    Report before;
    Library(Screen parent){super("Saved reports");this.parent=parent;History.start();}
    protected void init(){
        w=Math.min(490,width-22);x=(width-w)/2;
        h=Math.min(50,(height-60)/3);y=(height-3*h)/2;
    }
    public void onClose(){minecraft.setScreen(parent);}
    public void render(GuiGraphics g,int mx,int my,float dt){
        mouseX=mx;mouseY=my;
        g.fillGradient(0,0,width,height,0xf409111d,0xf40c1621);
        g.fill(x-5,y-27,x+w+5,y+h*3+27,PANEL);
        text(g,"Sable Observable   /   Last three runs",x+4,y-18,MINT,w-38);
        chip(g,x+w-24,y-22,24,"×",false,true);
        var runs=History.runs;
        if(runs.isEmpty())text(g,History.loading.isDone()?"No reports yet. Run an Observable scan.":"Reading reports…",x+5,y+10,MUTED,w-10);
        for(int i=0;i<runs.size();i++){
            var r=runs.get(i);
            int top=y+i*h;
            boolean hover=mx>=x&&mx<x+w&&my>=top&&my<top+h-3;
            g.fill(x,top,x+w,top+h-3,hover?HOVER:ROW);
            g.fill(x,top,x+2,top+h-3,before==r?MINT:0xff2e4659);
            text(g,History.title(r),x+8,top+h/2-12,TEXT,w-135);
            text(g,r.items.size()+" entries  /  "+Viewer.time(r.total),x+8,top+h/2+1,MUTED,w-135);
            chip(g,x+w-122,top+h/2-9,46,"Open",false,true);
            chip(g,x+w-73,top+h/2-9,68,before==r?"Cancel":before==null?"Compare":"After",before==r,runs.size()>1);
        }
        String hint=before==null?"Choose Compare on the earlier run, then After on the later one.":"Before  /  "+History.title(before);
        text(g,History.warning.isEmpty()?hint:History.warning,x+4,y+3*h+7,MUTED,w-8);
    }
    public boolean mouseClicked(double mx,double my,int b){
        if(b!=0||mx<x||mx>=x+w)return false;
        press(mx,my);
        if(my>=y-22&&my<y-6&&mx>=x+w-24){onClose();return true;}
        if(my<y||my>=y+3*h)return false;
        int idx=(int)(my-y)/h;
        if(idx>=History.runs.size())return false;
        var r=History.runs.get(idx);
        if(mx>=x+w-73){
            if(History.runs.size()<2)return true;
            if(before==null)before=r;
            else if(before==r)before=null;
            else{minecraft.setScreen(new Viewer(r,this,before));before=null;}
        }else minecraft.setScreen(new Viewer(r,this,null));
        return true;
    }
}
