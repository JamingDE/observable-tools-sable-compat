package lens;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

abstract class Controls extends Screen {
    static final int TEXT=0xffedf5ff,MUTED=0xff9aafc8,MINT=0xff63ebce,PANEL=0xff101823,ROW=0xff172332,HOVER=0xff22374b;
    int mouseX,mouseY;
    double pressedX,pressedY;
    long pressedAt;
    Controls(String name){super(Component.literal(name));}
    void press(double x,double y){pressedX=x;pressedY=y;pressedAt=System.nanoTime();}
    boolean down(int x,int y,int w,int h){
        return System.nanoTime()-pressedAt<160_000_000L&&pressedX>=x&&pressedX<x+w&&pressedY>=y&&pressedY<y+h;
    }
    void text(GuiGraphics g,String s,int x,int y,int color,int max){
        if(font.width(s)>max)s=font.plainSubstrByWidth(s,Math.max(1,max-9))+"…";
        g.drawString(font,s,x,y,color,false);
    }
    void chip(GuiGraphics g,int x,int y,int w,String label,boolean active,boolean enabled){
        boolean hover=enabled&&mouseX>=x&&mouseX<x+w&&mouseY>=y&&mouseY<y+16;
        boolean pressed=enabled&&down(x,y,w,16);
        int color=!enabled?0xff546679:pressed?PANEL:hover?TEXT:active?MINT:MUTED;
        g.fill(x,y,x+w,y+16,!enabled?0xff131e2a:pressed?MINT:hover?0xff316461:active?0xff21504e:ROW);
        if(hover&&!pressed)g.fill(x,y+15,x+w,y+16,MINT);
        text(g,label,x+Math.max(2,(w-font.width(label))/2),y+(pressed?5:4),color,w-3);
    }
    public boolean isPauseScreen(){return false;}
}
