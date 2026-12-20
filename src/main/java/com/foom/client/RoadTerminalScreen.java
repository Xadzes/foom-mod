package com.foom.client;

import static com.foom.client.CrystalPalette.panel;

import com.foom.economy.FoomEconomy;
import com.foom.economy.TradePurchase.Result;
import com.foom.menu.TradeMenu;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

final class RoadTerminalScreen extends AbstractContainerScreen<TradeMenu> {
    private static final int GOLD = 0xfff3cf86, TEXT = 0xffedf4fa, DIM = 0xffbbcede, RED = 0xffff9489;
    private static final int EDGE = 0xff475b70, WELL = 0xff0c1520, TILE = 0xff1a2636;
    private java.util.UUID project;
    private int firstRoad;
    private int errorLine, maxErrorLine;
    private String lastError="";
    private String roadQuery="";
    private List<com.foom.road.RoadProject.View> roads=List.of(), sourceRoads=List.of();

    private void updateRoads() {
        if (sourceRoads==menu.projects()) return;
        sourceRoads=menu.projects();
        String needle=roadQuery.strip().toLowerCase(Locale.ROOT).replace(","," ").replaceAll(" +"," ");
        roads=sourceRoads.stream().filter(r -> (r.name()+" "+r.x()+" "+r.z()).toLowerCase(Locale.ROOT)
                .contains(needle)).toList();
        if (!roads.isEmpty() && roads.stream().noneMatch(r->r.id().equals(project))) project=roads.getFirst().id();
        firstRoad=Mth.clamp(firstRoad,0,Math.max(0,roads.size()-3));
    }

    private com.foom.road.RoadProject.View current() {
        for (var road:roads) if (road.id().equals(project)) return road;
        return null;
    }
    private final ItemStack coin=new ItemStack(FoomEconomy.FOOM_COIN.get());
    private final ItemStack[] supplies = {new ItemStack(Items.COBBLESTONE), new ItemStack(Items.DIRT),
            new ItemStack(Items.OAK_LOG), coin};
    private static final String[] MATERIALS = {"Булыжник", "Земля", "Брёвна", "Оплата FM"};

    private int mouseX, mouseY;
    private Component fullText;

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        mouseX=mx;
        mouseY=my;
        fullText=null;
        super.render(g,mx,my,partial);
        if(fullText!=null) g.renderTooltip(font,font.split(fullText,Math.min(240,width-32)),mx,my);
    }

    // Keep the bitmap font on the pixel grid even when the counters change width.
    private String fit(Component c,int x,int y,int w) {
        String s=c.getString();
        if(font.width(s)<=w) return s;
        if(inside(mouseX,mouseY,x,y,w,font.lineHeight)) fullText=c;
        return font.plainSubstrByWidth(s,Math.max(0,w-font.width("…")))+"…";
    }

    private void label(GuiGraphics g,Component c,int x,int y,int w,int color) {
        g.drawString(font,fit(c,x,y,w),x,y,color,false);
    }

    private void right(GuiGraphics g,String value,int x,int y,int w,int color) {
        String s=fit(Component.literal(value),x,y,w);
        g.drawString(font,s,x+w-font.width(s),y,color,false);
    }

    private void buttonText(GuiGraphics g,String value,int x,int w,int color) {
        String s=fit(Component.literal(value),x+3,200,w-6);
        g.drawString(font,s,x+(w-font.width(s))/2,200,color,false);
    }

    private static String shortState(String state) {
        return switch(state) {
            case "Маршрут недоступен" -> "Недоступен";
            case "Разведка приостановлена" -> "Пауза разведки";
            case "Стройка приостановлена" -> "Пауза стройки";
            case "Стройка отключена сервером" -> "Отключено";
            case "Готов к строительству" -> "Всё внесено";
            case "Ожидает материалов" -> "Нужны ресурсы";
            case "Маршрут рассчитан" -> "Рассчитан";
            default -> state;
        };
    }

    private final int accent=0xff68e4d8;
    private final com.foom.entity.RoadBuilder bot;
    private EditBox search;
    private boolean waiting;
    private int receiptTicks;
    private Result receipt;

    RoadTerminalScreen(TradeMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title);
        imageWidth=314;
        imageHeight=230;
        bot=com.foom.Foom.ROAD_BUILDER.get().create(inventory.player.level());
        if(bot!=null)bot.setCustomName(null);
    }

    @Override protected void init(){
        super.init();
        search=new EditBox(font,leftPos+159,topPos+13,76,11,Component.literal("Имя или X Z"));
        search.setBordered(false);
        search.setHint(Component.literal("Имя или X Z").withColor(DIM));
        search.setTextColor(TEXT);
        search.setValue(roadQuery);
        search.setResponder(value->{
            roadQuery=value;
            sourceRoads=null;
            firstRoad=0;
            updateRoads();
        });
        addRenderableWidget(search);
    }

    @Override protected void containerTick(){
        if(receiptTicks>0)receiptTicks--;
        if(waiting&&!menu.pending()){
            waiting=false;
            receipt=menu.status();
            receiptTicks=60;
        }
        if(bot!=null){
            bot.tickCount++;
            var link=current();
            bot.workTicks=link!=null&&link.active()&&link.ready()&&link.percent()<100?10-bot.tickCount%16:0;
        }
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        int x=leftPos,y=topPos;
        panel(g,x,y,314,230,0xff101823,0xffb3925e);
        g.renderOutline(x+2,y+2,310,226,0xff354657);
        panel(g,x+145,y+8,95,18,WELL,search.isFocused()?accent:EDGE);
        panel(g,x+244,y+8,63,18,0xff292633,0xff7a6146);
        panel(g,x+7,y+36,98,61,0xff14182e,0xff9575b7);
        g.enableScissor(x+8,y+37,x+104,y+96);
        try{
            for(int i=14;i<104;i+=10)g.fill(x+i,y+37,x+i+1,y+96,0xff1d2540);
            for(int i=41;i<96;i+=10)g.fill(x+8,y+i,x+104,y+i+1,0xff1d2540);
            g.fill(x+34,y+89,x+78,y+91,0xff513878);
            g.fill(x+42,y+88,x+70,y+89,accent);
            if(bot!=null){
                float angle=.48F+.38F*Mth.sin((bot.tickCount+partial)*.028F);
                var pose=new org.joml.Quaternionf().rotateZ(Mth.PI).rotateX(.23F).rotateY(angle);
                net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventory(
                        g,x+56F,y+65F,11.8F,new org.joml.Vector3f(0,bot.getBbHeight()*.5F,0),pose,null,bot);
            }
        }finally{g.disableScissor();}
    }

    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        updateRoads();
        g.renderItem(new ItemStack(Items.AMETHYST_SHARD),9,9);
        label(g,title,28,13,113,GOLD);
        g.renderOutline(149,13,5,5,DIM);
        g.fill(154,18,156,20,DIM);
        g.renderItem(coin,246,9);
        right(g,menu.balance()+" FM",262,13,42,GOLD);
        g.fill(7,31,307,32,EDGE);
        if(roads.isEmpty()){
            label(g,Component.literal(menu.projects().isEmpty()?"Нет соседних поселений":"Ничего не найдено"),124,105,171,GOLD);
            return;
        }
        for(int i=0;i<3 && firstRoad+i<roads.size();i++){
            var r=roads.get(firstRoad+i);
            int y=101+i*41;
            boolean selected=r.id().equals(project);
            panel(g,7,y,98,39,selected?0xff20363f:inside(mx,my,7,y,98,39)?0xff292843:TILE,selected?accent:EDGE);
            label(g,Component.literal(r.name()),10,y+2,92,GOLD);
            label(g,Component.literal(r.x()+"  "+r.z()),10,y+11,92,DIM);
            label(g,Component.literal(r.distance()+" бл."),10,y+20,r.length()>0?62:92,TEXT);
            if(r.length()>0) right(g,r.percent()+"%",73,y+20,29,TEXT);
            label(g,Component.literal(shortState(r.state())),10,y+29,92,accent);
            if(inside(mx,my,10,y+29,92,9) && !shortState(r.state()).equals(r.state())) fullText=Component.literal(r.state());
        }
        if(roads.size()>3){
            g.fill(107,101,110,221,EDGE);
            int h=Math.max(9,360/roads.size()),top=101+(120-h)*firstRoad/(roads.size()-3);
            g.fill(107,top,110,top+h,accent);
        }
        var link=current();
        if (link==null) return;
        panel(g,112,37,194,145,WELL,EDGE);
        String[] lines=link.detail().split("\n",-1);
        maxErrorLine=0;
        label(g,Component.literal(lines[0]+" →"),119,40,179,DIM);
        label(g,Component.literal(link.name()),119,51,126,GOLD);
        right(g,(link.length()>0?link.length():link.distance())+" бл.",249,51,51,TEXT);
        panel(g,112,188,194,33,TILE,EDGE);
        if (link.length()==0) {
            if(link.control()==9){
                if(!lastError.equals(link.detail())){lastError=link.detail();errorLine=0;}
                var wrapped=font.split(Component.literal(lastError.substring(lastError.indexOf('\n')+1)),174);
                maxErrorLine=Math.max(0,wrapped.size()-11);
                errorLine=Mth.clamp(errorLine,0,maxErrorLine);
                for(int j=0;j<11 && errorLine+j<wrapped.size();j++)
                    g.drawString(font,wrapped.get(errorLine+j),119,65+j*10,j==0&&errorLine==0?RED:TEXT,false);
                if(maxErrorLine>0){
                    g.fill(299,64,301,176,EDGE);
                    int top=64+100*errorLine/maxErrorLine;
                    g.fill(299,top,301,top+12,accent);
                }
            }else{
                label(g,Component.literal("X "+link.x()+"   Z "+link.z()),119,65,177,TEXT);
                for(int i=1;i<lines.length&&i<4;i++)label(g,Component.literal(lines[i]),119,66+i*11,179,accent);
                if (link.control()==6) {
                    int pulse=(int)(net.minecraft.Util.getMillis()/18%150);
                    g.fill(119,112,299,115,TILE);
                    g.fill(119+pulse,112,149+pulse,115,accent);
                }
                label(g,Component.literal("Стоимость будет рассчитана"),119,126,180,DIM);
                label(g,Component.literal("после разведки"),119,139,180,DIM);
            }
            if (link.control()==0) {
                label(g,Component.literal("Разведкой управляет другой игрок"),116,200,186,TEXT);
                return;
            }
            boolean cancel=link.control()!=5;
            panel(g,117,193,cancel?116:184,23,GOLD,0xffffedc6);
            String action=link.control()==6?"Приостановить":link.control()==8?
                    "Возобновить":link.control()==9?"Повторить":"Начать разведку";
            buttonText(g,action,117,cancel?116:184,0xff302315);
            if (cancel) {
                panel(g,237,193,64,23,WELL,EDGE);
                buttonText(g,"Отменить",237,64,RED);
            }
            return;
        }
        for (int i=0;i<4;i++) {
            int y=62+i*21;
            boolean enabled=!link.active() && !menu.pending() && link.deposits()[i]<link.cost()[i];
            panel(g,117,y,184,20,enabled && inside(mx,my,117,y,184,20)?0xff44355c:TILE,enabled?0xff92734b:EDGE);
            g.renderItem(supplies[i],120,y+3);
            label(g,Component.literal(MATERIALS[i]),140,y+6,58,TEXT);
            right(g,link.deposits()[i]+"/"+link.cost()[i],201,y+6,79,enabled?GOLD:DIM);
            label(g,Component.literal(enabled?"+":"—"),287,y+6,10,accent);
        }
        if(lines.length>1){
            var detail=Component.literal(link.detail().substring(link.detail().indexOf('\n')+1));
            var wrapped=font.split(detail,180);
            for(int i=0;i<Math.min(3,wrapped.size());i++)
                g.drawString(font,wrapped.get(i),119,147+i*9,TEXT,false);
            if(wrapped.size()>3 && inside(mx,my,117,146,184,28)) fullText=detail;
        }
        g.fill(119,174,299,177,TILE);
        g.fill(119,174,119+180*link.percent()/100,177,accent);
        if (!link.active() && link.ready()) {
            panel(g,117,193,184,23,GOLD,0xffffedc6);
            buttonText(g,link.state().contains("приостановлена")?"Повторить проверку":"Начать строительство",117,184,0xff302315);
        } else {
            String hint=link.active()?(link.percent()==100?
                    "Путь открыт для караванов":link.state()):receiptTicks>0 && receipt==Result.UNAVAILABLE?
                    "Нет подходящих предметов":"Выберите материал для взноса";
            label(g,Component.literal(hint),119,201,181,TEXT);
        }
    }

    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (search.isFocused() && key!=GLFW.GLFW_KEY_ESCAPE && key!=GLFW.GLFW_KEY_TAB) {
            return search.keyPressed(key,scan,mods) || minecraft.options.keyInventory.matches(key,scan);
        }
        return super.keyPressed(key,scan,mods);
    }

    private boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= leftPos + x && mouseX < leftPos + x + width
                && mouseY >= topPos + y && mouseY < topPos + y + height;
    }

    @Override public boolean mouseClicked(double mouseX,double mouseY,int button){
        if (inside(mouseX,mouseY,145,8,95,18)) return super.mouseClicked(mouseX,mouseY,button);
        search.setFocused(false);
        setFocused(null);
        updateRoads();
        if (button!=0 || roads.isEmpty() || menu.pending()) return true;
        for (int i=0;i<3 && firstRoad+i<roads.size();i++) {
            if (inside(mouseX,mouseY,7,101+i*41,98,39)) { project=roads.get(firstRoad+i).id(); receiptTicks=0; return true; }
        }
        var link=current();
        if (link==null) return true;
        if (link.control()>0) {
            boolean cancel=link.control()!=5;
            if (inside(mouseX,mouseY,117,193,cancel?116:184,23)) menu.order(project,link.control()==6 ? 6 : 5);
            if (cancel && inside(mouseX,mouseY,237,193,64,23)) menu.order(project,7);
            return true;
        }
        if (link.active()) return true;
        int action=-1;
        for (int i=0;i<4;i++) if (inside(mouseX,mouseY,117,62+i*21,184,20)
                && link.deposits()[i]<link.cost()[i]) action=i;
        if (link.ready() && inside(mouseX,mouseY,117,193,184,23)) action=4;
        if (action>=0) { waiting=true; receiptTicks=0; menu.order(project,action); }
        return true;
    }
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if(maxErrorLine>0 && inside(mouseX,mouseY,112,37,194,145)){
            errorLine=Mth.clamp(errorLine-(int)Math.signum(vertical),0,maxErrorLine);
            return true;
        }
        firstRoad=Mth.clamp(firstRoad-(int)Math.signum(vertical),0,Math.max(0,roads.size()-3));
        return true;
    }
}
