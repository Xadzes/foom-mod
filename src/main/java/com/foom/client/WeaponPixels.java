package com.foom.client;

import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;

final class WeaponPixels {
    private static final String[] CORNER = {
        "011100000110", "143100001321", "132100113210", "111001321100",
        "000014431000", "000144432100", "001343321000", "001332210000",
        "011232100000", "132111000000", "121000000000", "010000000000"
    };
    private static final int[] FACETS={0xff16152c,0xff603a96,0xff9a5ae8,0xffd69aff,0xfffaf0ff};
    private static final Map<String,String> ICONS=Map.ofEntries(
        Map.entry("energy","0080180300600fc018030060040"),
        Map.entry("range","0000820820fe0820820000fe000"),
        Map.entry("damage","00300700e01c0b80300680c4000"),
        Map.entry("burst","022011088044022011088044022"),
        Map.entry("reload","03c0420810810e100104203c000"),
        Map.entry("cost","018024042081081042024018000"),
        Map.entry("state","0000200200500d900a00a004000"),
        Map.entry("target","0100380540921d7092054038010"),
        Map.entry("shot","00300f01d03a074028090040100"),
        Map.entry("convert","0040020ff0020240400ff040020"),
        Map.entry("power","010054092092092082044038000"),
        Map.entry("back","0200400fe04102100100207c000"),
        Map.entry("gem","00c01a0350690d2094028010000")
    );

    static void icon(GuiGraphics g,String name,int x,int y,int color) {
        String data=ICONS.get(name);
        for(int i=0;i<9;i++) {
            int bits=Integer.parseInt(data,i*3,i*3+3,16);
            for (int j=0;j<9;j++) if ((bits & (256>>j))!=0)
                g.fill(x+j,y+i,x+j+1,y+i+1,color);
        }
    }

    static void shard(GuiGraphics g,int x,int y,int sx,int sy,boolean large) {
        for(int i=0;i<(large?12:6);i++) {
            for(int j=0;j<(large?CORNER[i].length():6-i);j++) {
                int px=x+j*sx,py=y+i*sy;
                if (!large) {
                    int facet=i+j==5?1:i==1?4:j==1?3:2;
                    g.fill(px,py,px+1,py+1,FACETS[facet]);
                    continue;
                }
                g.fill(px,py,px+1,py+1,FACETS[CORNER[i].charAt(j)-'0']);
            }
        }
    }

    static void rune(GuiGraphics g,int x,int y) {
        for(int s:new int[]{-1,1}) {
            for(int i=5;i<21;i++) {
                int u=x+s*i;
                g.fill(u,y-1,u+1,y+2,0x354f1d86);
                g.fill(u,y,u+1,y+1,((21-i)*15<<24)|0xd4a0ff);
            }
            for(int i=-3;i<=3;i++) {
                int u=x+s*(3-Math.abs(i));
                g.fill(u,y+i,u+1,y+i+1,0xffd5a5ff);
            }
        }
        g.fill(x,y,x+1,y+1,0xfffbecff);
    }
}
