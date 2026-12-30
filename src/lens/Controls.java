package lens;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

abstract class Controls extends Screen {
    static final int TEXT=0xffedf5ff,MUTED=0xff9aafc8,MINT=0xff58e4ca,PANEL=0xff101627,ROW=0xff1a243a,HOVER=0xff283a56;
    int mouseX,mouseY;
    double pressedX,pressedY;
    long pressedAt;
    Controls(String name){super(Component.literal(name));}
    void press(double x,double y){pressedX=x;pressedY=y;pressedAt=System.nanoTime();}
    boolean down(int x,int y,int w,int h){
        return System.nanoTime()-pressedAt<160_000_000L&&pressedX>=x&&pressedX<x+w&&pressedY>=y&&pressedY<y+h;
    }
    void text(GuiGraphics g,String s,int x,int y,int color,int max){
        if(max<6)return;
        if(font.width(s)>max)s=font.plainSubstrByWidth(s,Math.max(1,max-9))+"…";
        g.drawString(font,s,x,y,color,false);
    }
    net.minecraft.client.gui.Font fontForChart(){return font;}
    void box(GuiGraphics g,int x,int y,int w,int h,int color){
        g.fill(x+2,y,x+w-2,y+h,color);
        g.fill(x,y+2,x+2,y+h-2,color);
        g.fill(x+w-2,y+2,x+w,y+h-2,color);
    }
    boolean hit(double mx,double my,int x,int y,int w,int h){
        return mx>=x&&mx<x+w&&my>=y&&my<y+h;
    }
    void frame(GuiGraphics g,int x,int y,int w,int h,int mx,int my){
        mouseX=mx;mouseY=my;
        g.fillGradient(0,0,width,height,0xdb070b1b,0xf0081222);
        box(g,x-5,y-3,w+10,h+10,0x88040712);
        box(g,x-5,y-5,w+10,h+10,0xff32425a);
        box(g,x-4,y-4,w+8,h+8,PANEL);
    }
    void chip(GuiGraphics g,int x,int y,int w,String label,boolean active,boolean enabled){
        boolean hover=enabled&&mouseX>=x&&mouseX<x+w&&mouseY>=y&&mouseY<y+16;
        boolean pressed=enabled&&down(x,y,w,16);
        int color=!enabled?0xff546679:pressed?PANEL:hover?TEXT:active?MINT:MUTED;
        box(g,x,y,w,16,!enabled?0xff151d2b:pressed?MINT:hover?0xff315472:active?0xff194748:0xff24324c);
        if(hover&&!pressed)g.fill(x,y+15,x+w,y+16,MINT);
        text(g,label,x+Math.max(2,(w-font.width(label))/2),y+(pressed?5:4),color,w-3);
    }
    public boolean isPauseScreen(){return false;}
}
