package com.foom.road;

import java.util.ArrayList;
import java.util.List;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;

/** Each station owns one perpendicular strip. No column is billed by two stations. */
final class CivilPlan {
    enum Kind {
        APPROACH("Подъезд"), SURFACE("Полотно"), CLEARING("Просека"), CUTTING("Выемка"),
        EMBANKMENT("Насыпь"), TUNNEL("Тоннель"), BRIDGE("Мост"), VIADUCT("Виадук");
        final String label;
        Kind(String label) { this.label=label; }
        boolean span() { return this==BRIDGE || this==VIADUCT; }
    }

    enum Op {
        CLEAR(Blocks.AIR,"Расчистка"), DIG(Blocks.AIR,"Выемка"), BORE(Blocks.AIR,"Бурение"),
        FILL(Blocks.DIRT,"Насыпь"), PIER(Blocks.STONE_BRICKS,"Опоры"), BEAM(Blocks.STRIPPED_OAK_WOOD,"Балки"),
        WALL(Blocks.STONE_BRICKS,"Укрепление"), LINING(Blocks.STONE_BRICKS,"Обделка"),
        PAVE(Blocks.COBBLESTONE,"Мощение"), DECK(Blocks.OAK_PLANKS,"Настил"),
        RAIL(Blocks.COBBLESTONE_WALL,"Ограждение"), LAMP(Blocks.SHROOMLIGHT,"Освещение"),
        TRIM(Blocks.CHISELED_STONE_BRICKS,"Портал"), EDGE(Blocks.STONE_BRICKS,"Обочина");
        final Block block;
        final String label;
        Op(Block block,String label){this.block=block;this.label=label;}
    }
    static final Op[] OPS=Op.values();
    static final Kind[] TYPES=Kind.values();
    final boolean alongX;
    final int radius, height, spacing, light;
    final List<int[]> strips=new ArrayList<>();
    final List<Kind> kinds=new ArrayList<>();
    final int[] totals=new int[OPS.length];
    final List<Integer> starts=new ArrayList<>();
    int tunnels, spans, tunnelRows, spanRows, meters, tunnelMeters, spanMeters;
    int[] cumulative=new int[0];

    void finish(List<BlockPos> line){
        cumulative=new int[line.size()];
        double total=0,tube=0,deck=0;
        for(int i=0;i<line.size();i++){
            double length=i==0?0:Math.sqrt(line.get(i).distSqr(line.get(i-1)));
            total+=length;
            cumulative[i]=(int)Math.round(total);
            if(kinds.get(i).span())deck+=length;
            if(kinds.get(i)!=Kind.TUNNEL)continue;
            tube+=length;
            if(i+1<line.size()&&kinds.get(i+1)==Kind.TUNNEL)continue;
            // Exit portal uses the same protected cells as the original lining.
            int[] ops=strips.get(i);
            for(int j=0;j<ops.length;j++)if(action(ops[j])==Op.LINING){
                ops[j]=(ops[j]&~63)|Op.TRIM.ordinal();
                totals[Op.LINING.ordinal()]--;totals[Op.TRIM.ordinal()]++;
            }
        }
        meters=(int)Math.round(total);tunnelMeters=(int)Math.round(tube);spanMeters=(int)Math.round(deck);
    }
    long millis;
    int hits, chunks;
    int cursor;

    CivilPlan(boolean alongX,int radius,int height,int spacing,int light) {
        this.alongX=alongX;this.radius=radius;this.height=height;this.spacing=spacing;this.light=light;
    }
    BlockPos lane(BlockPos center,int side){
        return alongX?center.offset(0,0,side):center.offset(side,0,0);
    }
    static int encode(int side,int dy,Op op){return (dy<<12)|((side+32)<<6)|op.ordinal();}
    static Op action(int code){return OPS[code&63];}
    BlockPos at(BlockPos center,int code){return lane(center,((code>>6)&63)-32).above(code>>12);}
    void append(Kind kind,int[] strip){
        int i=kinds.size();
        Kind last=i==0?null:kinds.getLast();
        if (kind!=last) starts.add(i);
        if (kind==Kind.TUNNEL){tunnelRows++;if(last!=kind)tunnels++;}
        if (kind.span()){spanRows++;if(last==null||!last.span())spans++;}
        for(int code:strip) totals[code&63]++;
        strips.add(strip);kinds.add(kind);
    }
    void truncate(int count){
        while(kinds.size()>count){
            Kind kind=kinds.removeLast();
            for(int code:strips.removeLast())totals[code&63]--;
            if(starts.getLast()==kinds.size())starts.removeLast();
            if(kind==Kind.TUNNEL){tunnelRows--;if(kinds.isEmpty()||kinds.getLast()!=kind)tunnels--;}
            if(kind.span()){spanRows--;if(kinds.isEmpty()||!kinds.getLast().span())spans--;}
        }
    }
    int number(int index){
        int i=java.util.Collections.binarySearch(starts,index);
        return i>=0?i+1:-i-1;
    }
    int count(Op op){return totals[op.ordinal()];}
    int excavation(){return count(Op.BORE)+count(Op.DIG);}
    int[] estimate(){
        int masonry=count(Op.WALL)+count(Op.LINING)+count(Op.TRIM)+count(Op.PIER)+count(Op.EDGE)+count(Op.RAIL);
        int wood=count(Op.BEAM)+count(Op.DECK);
        int labor=excavation()*RoadConfig.CUT.get()+count(Op.FILL)*RoadConfig.FILL.get()
                +(wood+count(Op.PIER))*RoadConfig.BRIDGE.get()+count(Op.LINING)*RoadConfig.TUNNEL.get()
                +count(Op.CLEAR)+masonry+10*count(Op.LAMP);
        return new int[]{(count(Op.PAVE)+masonry+9)/10,(count(Op.FILL)+7)/8,
                (wood+7)/8+count(Op.LAMP)+(meters+31)/32,5+(meters+9)/10+(labor+99)/100};
    }
    String summary(){
        return "Тонн. "+tunnels+" / "+tunnelMeters+" бл. · Мосты "+spans+" / "+spanMeters+" бл.\nВыемка "+excavation()+" · Насыпь "+count(Op.FILL);
    }
    CompoundTag save(){
        var t=new CompoundTag();
        t.putBoolean("X",alongX);t.putInt("Radius",radius);t.putInt("Height",height);
        t.putInt("Piers",spacing);t.putInt("Light",light);t.putInt("Cursor",cursor);
        t.putIntArray("Distance",cumulative);t.putInt("Tube",tunnelMeters);t.putInt("Deck",spanMeters);
        t.putInt("Meters",meters);t.putLong("Time",millis);t.putInt("Hits",hits);t.putInt("Chunks",chunks);
        int[] rows=new int[kinds.size()],codes=new int[Arrays.stream(totals).sum()];
        int offset=0;
        for(int i=0;i<rows.length;i++){
            int[] ops=strips.get(i);
            rows[i]=ops.length<<4|kinds.get(i).ordinal();
            System.arraycopy(ops,0,codes,offset,ops.length);offset+=ops.length;
        }
        t.putIntArray("Rows",rows);t.putIntArray("Ops",codes);
        return t;
    }
    static CivilPlan load(CompoundTag t){
        var p=new CivilPlan(t.getBoolean("X"),t.getInt("Radius"),t.getInt("Height"),t.getInt("Piers"),t.getInt("Light"));
        int[] codes=t.getIntArray("Ops");int offset=0;
        for(int row:t.getIntArray("Rows")){
            int end=offset+(row>>>4);
            p.append(TYPES[row&15],Arrays.copyOfRange(codes,offset,end));offset=end;
        }
        p.cumulative=t.getIntArray("Distance");p.tunnelMeters=t.getInt("Tube");p.spanMeters=t.getInt("Deck");
        p.cursor=t.getInt("Cursor");p.meters=t.getInt("Meters");p.millis=t.getLong("Time");
        p.hits=t.getInt("Hits");p.chunks=t.getInt("Chunks");
        return p;
    }
}
