package com.foom.client;

final class CrystalPalette {
    static final int INK = 0xFF100B1D;
    static final int PANEL = 0xFF211431;
    static final int SIDEBAR = 0xFF29183D;
    static final int PURPLE = 0xFF754895;
    static final int RED = 0xFFC14668;
    static final int GOLD = 0xFFF2BE66;
    static final int TURQUOISE = 0xFF77E8D8;
    static final int TEXT = 0xFFF0DEF8;

    static void panel(net.minecraft.client.gui.GuiGraphics g,int x,int y,int w,int h,int fill,int border) {
        g.fill(x,y,x+w,y+h,fill);
        g.renderOutline(x,y,w,h,border);
    }

    private CrystalPalette() {}
}
