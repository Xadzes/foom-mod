package com.foom.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import org.joml.Matrix4f;

/** Pixel art shared by world billboards and the HUD. Bake adjacent pixels once. */
final class ContractArt {
    private static final int INK=0xff100c25, NAVY=0xff1a2050, BLUE=0xff0d1436;
    private static final int BRONZE=0xff87401b, GOLD=0xffec9927, LIGHT=0xffffd66b, WHITE=0xfffff4bf;
    private static final int[] AQUA={0xff07596d,0xff069eac,0xff27f5ee,0xffc7ffff};
    private static final int[] AMBER={BRONZE,GOLD,LIGHT,WHITE};
    private static final int[] VIOLET={0xff591395,0xff9727e9,0xffd96aff,0xffffceff};
    static final Sprite SENDER=badge(true), RECIPIENT=badge(false), DIAL=dial(), NEEDLE=needle();
    private record Run(int x,int y,int end,int color) {}

    static final class Sprite {
        private final Run[] runs;
        Sprite(int[][] pixels) {
            var list=new ArrayList<Run>();
            for(int y=0;y<49;y++) {
                for(int x=0;x<49;) {
                    int start=x, color=pixels[y][x++];
                    while(x<49 && pixels[y][x]==color) x++;
                    if(color!=0) list.add(new Run(start-24,y-24,x-24,color));
                }
            }
            runs=list.toArray(Run[]::new);
        }

        void draw(Matrix4f matrix,VertexConsumer target) {
            for(var r:runs) {
                target.addVertex(matrix,r.x,r.y,0).setColor(r.color);
                target.addVertex(matrix,r.x,r.y+1,0).setColor(r.color);
                target.addVertex(matrix,r.end,r.y+1,0).setColor(r.color);
                target.addVertex(matrix,r.end,r.y,0).setColor(r.color);
            }
        }
    }

    private static int stone(int x,int y,int size,int[] colors) {
        if(Math.abs(x)+Math.abs(y)==size) return colors[y<0?3:0];
        return colors[x<y ? (x+y<0?2:1) : (x+y<0?3:0)];
    }

    private static int[][] frame(boolean round) {
        int[][] pixels=new int[49][49];
        for(int y=-24;y<=24;y++) for(int x=-24;x<=24;x++) {
            int a=Math.abs(x), b=Math.abs(y);
            double radius=round ? Math.hypot(x,y) : a+b;
            int color=0;
            if(radius<=22) {
                color=radius>21?INK:radius>20?BRONZE:radius>19?(x+y<0?WHITE:LIGHT):
                        radius>18?GOLD:radius>17?BRONZE:radius>16?INK:y<0?NAVY:BLUE;
                if(round && radius<16 && radius>=11 && (a==0 || b==0)) color=LIGHT;
                if(round && radius<16 && a==b) color=0xff484273;
                if(!round && ((a==9 && b==3)||(a==6 && b==8))) color=LIGHT;
            }
            int dx=a>b?a-19:x, dy=a>b?y:b-19;
            int d=Math.abs(dx)+Math.abs(dy);
            if(d<=5) color=d==5?INK:d==4?BRONZE:d==3?LIGHT:stone(dx,dy,2,AQUA);
            pixels[y+24][x+24]=color;
        }
        return pixels;
    }

    private static Sprite dial() { return new Sprite(frame(true)); }

    private static Sprite badge(boolean sender) {
        int[][] pixels=frame(false);
        String[] glyph=sender ? new String[]{
                "...###...", "..#####..", "..#####..", "..#####..", "...###...",
                "...###...", "...###...", "....#...."
        } : new String[]{
                "..#####..", ".#######.", "###...###", "##....###", ".....###.",
                "...####..", "...##....", "...##...."
        };
        int[] colors=sender?VIOLET:AMBER;
        for(int y=0;y<16;y++) for(int x=0;x<18;x++) {
            if(glyph[y/2].charAt(x/2)!='#') continue;
            int dx=x-8, dy=y-11;
            boolean edge=x%2==0 && (x==0 || glyph[y/2].charAt(x/2-1)!='#');
            boolean rim=x%2==1 && (x==17 || glyph[y/2].charAt(x/2+1)!='#');
            int shade=edge || y==0 ? 3 : rim ? 0 : y<3 || (x+2*y)%13<4 ? 2 : 1;
            pixels[24+dy][24+dx]=colors[shade];
        }
        for(int y=-3;y<=3;y++) for(int x=-3;x<=3;x++)
            if(Math.abs(x)+Math.abs(y)<=3) pixels[33+y][24+x]=stone(x,y,3,colors);
        return new Sprite(pixels);
    }

    private static Sprite needle() {
        int[][] pixels=new int[49][49];
        for(int y=-16;y<=15;y++) for(int x=-4;x<=4;x++) {
            int w=(16-Math.abs(y))/3;
            if(Math.abs(x)>w) continue;
            pixels[24+y][24+x]=y<0 ? x<0?0xff06bdcc:x==0?0xffdbffff:0xff59fff5
                    : x<0?0xffff6266:x==0?0xffed2843:0xffa81142;
        }
        for(int y=-4;y<=4;y++) for(int x=-4;x<=4;x++) {
            double r=Math.hypot(x,y);
            if(r<=4) pixels[24+y][24+x]=r>3?INK:r>2?GOLD:x+y<0?WHITE:LIGHT;
        }
        return new Sprite(pixels);
    }

    private ContractArt() {}
}
