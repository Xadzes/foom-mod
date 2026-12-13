package com.foom.client;

import com.foom.economy.FoomEconomy;
import com.foom.economy.TradeCatalog.Offer;
import com.foom.economy.TradePurchase.Result;
import com.foom.menu.TradeMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import org.lwjgl.glfw.GLFW;

final class TradeScreen extends AbstractContainerScreen<TradeMenu> {
    private static final int WIDTH = 314, HEIGHT = 230, TOP = 35, LIST = 106;
    private static final int ROWS = 6, CATS = 8, LINE = 24, CAT = 18;
    private static final int GOLD = 0xfff3cf86, TEXT = 0xffe6eceb, DIM = 0xffa1b4c6, RED = 0xffff9489;
    private static final int EDGE = 0xff475b70, WELL = 0xff0c1520, TILE = 0xff1a2636;
    private final ItemStack coin = new ItemStack(FoomEconomy.FOOM_COIN.get());
    private final ItemStack emblem;
    private final int accent;
    private List<Offer> catalog = List.of(), goods = List.of();
    private List<String> categories = List.of("");
    private String category = "", query = "";
    private Offer selected;
    private int firstProduct, firstCategory;
    private EditBox search;
    private Button buy;
    private Result receipt;
    private int receiptTicks;
    private boolean waiting;
    private final boolean master;
    private boolean building;
    private int project;
    private final ItemStack[] supplies = {new ItemStack(Items.COBBLESTONE), new ItemStack(Items.DIRT),
            new ItemStack(Items.OAK_LOG), coin};
    private static final String[] MATERIALS = {"Булыжник", "Земля", "Брёвна", "Оплата FM"};

    TradeScreen(TradeMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = WIDTH;
        imageHeight = HEIGHT;
        String shop = title.getContents() instanceof TranslatableContents t ? t.getKey() : "";
        master = shop.equals("foom.trade.master");
        emblem = switch (shop) {
            case "foom.trade.master" -> new ItemStack(FoomEconomy.CRYSTAL_WORKBENCH_ITEM.get());
            case "foom.trade.market" -> new ItemStack(FoomEconomy.CRYSTAL_TRADE_TERMINAL_ITEM.get());
            default -> new ItemStack(Items.CHEST);
        };
        accent = shop.equals("foom.trade.master") ? 0xffdbadff : 0xff6ce3d6;
    }

    @Override protected void init() {
        super.init();
        search = new EditBox(font,leftPos+159,topPos+13,76,11,text("search"));
        search.setBordered(false);
        search.setHint(text("search").copy().withColor(DIM));
        search.setTextColor(TEXT);
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            receiptTicks=0;
            filter(category);
        });
        addRenderableWidget(search);
        buy = addRenderableWidget(new Button(leftPos+226,topPos+191,79,25,text("buy"), b -> {
            if (canBuy()) {
                waiting = true;
                receiptTicks = 0;
                menu.request(selected.id());
            }
        }, message -> message.get()) {
            @Override protected void renderWidget(GuiGraphics g, int x, int y, float tick) {
                int fill = !active ? 0xff303641 : isHoveredOrFocused() ? 0xffffe1a3 : GOLD;
                panel(g,getX(),getY(),width,height,fill,active ? 0xffffe8b3 : EDGE);
                g.drawCenteredString(font,getMessage(),getX()+width/2,getY()+9,active ? 0xff302315 : DIM);
            }
        });
    }

    private boolean canBuy() {
        return selected != null && selected.stock()!=0 && menu.balance()>=selected.price() && !menu.pending();
    }

    @Override protected void containerTick() {
        if (receiptTicks>0) receiptTicks--;
        if (waiting && !menu.pending()) {
            waiting=false;
            receipt=menu.status();
            receiptTicks=60;
        }
        if (catalog==menu.displayed()) return;
        catalog=menu.displayed();
        var choices=new ArrayList<String>();
        choices.add("");
        catalog.stream().map(Offer::category).distinct().forEach(choices::add);
        categories=List.copyOf(choices);
        firstCategory=Mth.clamp(firstCategory,0,Math.max(0,categories.size()-CATS));
        int scroll=firstProduct;
        filter(categories.contains(category) ? category : "");
        firstProduct=Mth.clamp(scroll,0,Math.max(0,goods.size()-ROWS));
    }

    private void filter(String key) {
        category=key;
        String needle=query.strip().toLowerCase(Locale.ROOT);
        goods=catalog.stream().filter(o -> key.isEmpty() || key.equals(o.category()))
                .filter(o -> needle.isEmpty() || name(o.result()).getString().toLowerCase(Locale.ROOT).contains(needle))
                .toList();
        var id=selected==null ? null : selected.id();
        selected=goods.stream().filter(o->o.id().equals(id)).findFirst().orElse(goods.isEmpty()?null:goods.getFirst());
        firstProduct=0;
    }

    private static void panel(GuiGraphics g,int x,int y,int w,int h,int fill,int border) {
        g.fill(x,y,x+w,y+h,fill);
        g.renderOutline(x,y,w,h,border);
    }

    private void label(GuiGraphics g,Component c,int x,int y,int w,int color) {
        String s=c.getString();
        int width=font.width(s);
        if (width>w*1.25F) s=font.plainSubstrByWidth(s,(int)(w*1.25F)-7)+"…";
        float scale=Math.min(1F,w/(float)Math.max(1,font.width(s)));
        g.pose().pushPose();
        g.pose().translate(x,y+4-4*scale,0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,s,0,0,color,false);
        g.pose().popPose();
    }

    @Override public void render(GuiGraphics g,int x,int y,float tick) {
        buy.visible=search.visible=!building;
        buy.active=!building && canBuy();
        super.render(g,x,y,tick);
        if (building) return;
        int row=productAt(x,y);
        if (row>=0 && hasShiftDown()) g.renderTooltip(font,goods.get(row).result(),x,y);
        else if (inside(x,y,244,6,63,22)) g.renderTooltip(font,coin,x,y);
        else if (selected!=null && inside(x,y,8,186,30,30)) g.renderTooltip(font,selected.result(),x,y);
        else if (inside(x,y,7,TOP,96,CATS*CAT)) {
            int i=firstCategory+((y-topPos-TOP)/CAT);
            if (i<categories.size() && font.width(categoryName(categories.get(i)))>94)
                g.renderTooltip(font,categoryName(categories.get(i)),x,y);
        }
    }

    @Override protected void renderBg(GuiGraphics g,float tick,int x,int y) {
        panel(g,leftPos,topPos,WIDTH,HEIGHT,0xff101823,0xffb3925e);
        g.renderOutline(leftPos+2,topPos+2,WIDTH-4,HEIGHT-4,0xff354657);
        if (building) return;
        panel(g,leftPos+7,topPos+183,300,40,0xff182536,EDGE);
        panel(g,leftPos+145,topPos+8,95,18,WELL,search.isFocused()?accent:EDGE);
        panel(g,leftPos+244,topPos+8,63,18,0xff292633,0xff7a6146);
    }

    private static Component categoryName(String key) {
        return key.isEmpty() ? text("all") : Component.translatableWithFallback("foom.trade.category."+key,key);
    }

    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {
        if (master) {
            for (int i=0;i<2;i++) {
                int x = i==0 ? 7 : 64;
                boolean selectedTab = building == (i==1);
                panel(g,x,7,i==0?55:79,20,selectedTab?0xff34294c:WELL,selectedTab?accent:EDGE);
                label(g,Component.literal(i==0?"Торговля":"Строительство"),x+4,13,i==0?47:71,selectedTab?GOLD:DIM);
            }
            if (building) { drawProjects(g,mx,my); return; }
        } else {
            g.renderItem(emblem,8,9);
            label(g,title,28,13,113,GOLD);
        }
        g.renderOutline(149,13,5,5,DIM);
        g.fill(154,18,156,20,DIM);
        g.renderItem(coin,246,9);
        label(g,text("price",menu.balance()),264,13,41,GOLD);
        g.fill(7,30,307,31,EDGE);
        for (int row=0;row<CATS && firstCategory+row<categories.size();row++) {
            String key=categories.get(firstCategory+row);
            int y=TOP+row*CAT;
            boolean on=key.equals(category);
            boolean hover=inside(mx,my,7,y,94,CAT);
            g.fill(7,y,100,y+CAT-1,on?0xff293949:hover?0xff223044:TILE);
            if (on) g.fill(7,y,9,y+CAT-1,accent);
            var categoryLabel = categoryName(key);
            if (font.width(categoryLabel)>103) {
                var lines=font.split(categoryLabel,102);
                g.pose().pushPose();
                g.pose().translate(13,y+1,0);
                g.pose().scale(.8F,.8F,1);
                for (int line=0;line<Math.min(lines.size(),2);line++)
                    g.drawString(font,lines.get(line),0,10*line,on?accent:TEXT,false);
                g.pose().popPose();
            } else label(g,categoryLabel,13,y+5,83,on?accent:TEXT);
        }
        scrollbar(g,101,firstCategory,categories.size(),CATS);
        if (categories.size()<CATS) label(g,text("hint"),9,TOP+Math.min(CATS,categories.size())*CAT+6,91,DIM);
        int hovered=productAt(mx,my);
        for (int row=0;row<ROWS && firstProduct+row<goods.size();row++) {
            int i=firstProduct+row, y=TOP+row*LINE;
            var offer=goods.get(i);
            var stack=offer.result();
            boolean on=offer==selected;
            panel(g,LIST,y,197,LINE-1,on?0xff253b46:hovered==i?0xff263247:TILE,on?accent:hovered==i?EDGE:TILE);
            panel(g,LIST+2,y+2,19,19,WELL,0xff344557);
            g.renderItem(stack,LIST+4,y+3);
            g.renderItemDecorations(font,stack,LIST+4,y+3);
            var price=text("price",offer.price());
            int space=Math.min(51,font.width(price));
            label(g,name(stack),LIST+25,y+8,161-space,on?accent:TEXT);
            label(g,price,298-space,y+8,space,offer.stock()==0?DIM:menu.balance()<offer.price()?RED:GOLD);
        }
        scrollbar(g,305,firstProduct,goods.size(),ROWS);
        if (goods.isEmpty()) label(g,text("empty"),116,TOP+12,177,DIM);


        if (selected==null) return;
        var item=selected.result();
        g.pose().pushPose();
        g.pose().translate(11,190,0);
        g.pose().scale(1.55F,1.55F,1);
        g.renderItem(item,0,0);
        g.pose().popPose();
        label(g,name(item),42,188,177,GOLD);
        var desc=Component.translatableWithFallback("foom.trade.description."+selected.id().toLanguageKey(),
                Component.translatable("foom.trade.description."+selected.category()).getString());
        label(g,desc,42,199,177,DIM);
        var line=Component.literal("×"+item.getCount()+"   ·   ").append(text("price",selected.price()));
        if (selected.stock()>=0) line.append("   ·   ").append(text("stock",selected.stock()));
        if (selected.stock()==0) label(g,text("stock",0),42,210,177,RED);
        else if (menu.pending()) label(g,text("pending"),42,210,177,DIM);
        else if (receiptTicks>0 && receipt!=null)
            label(g,text(receipt.name().toLowerCase(Locale.ROOT)),42,210,177,receipt==Result.SUCCESS?accent:RED);
        else if (menu.balance()<selected.price()) label(g,text("missing",selected.price()-menu.balance()),42,210,177,RED);
        else label(g,line,42,210,177,accent);
    }

    private void scrollbar(GuiGraphics g,int x,int first,int total,int visible) {
        if (total<=visible) return;
        int height=LINE*ROWS-1;
        int thumb=Math.max(12,height*visible/total);
        int y=TOP+(height-thumb)*first/(total-visible);
        g.fill(x,TOP,x+2,TOP+height,EDGE);
        g.fill(x,y,x+2,y+thumb,accent);
    }

    private void drawProjects(GuiGraphics g, int mx, int my) {
        g.renderItem(new ItemStack(Items.AMETHYST_SHARD),151,9);
        label(g,Component.literal("Артель"),171,13,67,accent);
        g.renderItem(coin,253,9);
        label(g,Component.literal(menu.balance()+" FM"),271,13,36,GOLD);
        g.fill(7,31,307,32,EDGE);
        var links = menu.projects();
        if (links.isEmpty()) {
            g.drawCenteredString(font,"Нет соседних поселений",157,98,GOLD);
            g.drawCenteredString(font,"Исследуйте окрестности деревни",157,116,DIM);
            return;
        }
        for (int i=0;i<links.size();i++) {
            var link=links.get(i);
            int y=39+i*49;
            panel(g,8,y,98,45,i==project?0xff292843:TILE,i==project?GOLD:EDGE);
            label(g,Component.literal(link.name()),14,y+6,86,GOLD);
            label(g,Component.literal(link.length()==0?"Разведка":link.length()+" бл.   "+link.percent()+"%"),14,y+21,86,TEXT);
            g.fill(14,y+35,100,y+38,WELL);
            g.fill(14,y+35,14+86*link.percent()/100,y+38,accent);
        }
        var link=links.get(project);
        panel(g,112,39,194,143,WELL,EDGE);
        label(g,Component.literal(link.name()),119,46,124,GOLD);
        label(g,Component.literal(link.percent()+" %"),267,46,34,accent);
        for (int i=0;i<4;i++) {
            int y=60+i*25;
            boolean enabled=!link.active() && !menu.pending() && link.deposits()[i]<link.cost()[i];
            panel(g,117,y,184,22,enabled && inside(mx,my,117,y,184,22)?0xff44355c:TILE,enabled?0xff92734b:EDGE);
            g.renderItem(supplies[i],120,y+3);
            label(g,Component.literal(MATERIALS[i]),140,y+7,58,TEXT);
            label(g,Component.literal(link.deposits()[i]+" / "+link.cost()[i]),206,y+7,68,enabled?GOLD:DIM);
            label(g,Component.literal(enabled?"+":"—"),285,y+7,10,accent);
        }
        label(g,Component.literal(link.state()),119,165,180,accent);
        panel(g,8,188,298,33,TILE,EDGE);
        if (!link.active() && link.ready()) {
            panel(g,13,193,288,23,GOLD,0xffffedc6);
            label(g,Component.literal("Начать строительство"),98,201,133,0xff302315);
        } else {
            String hint=link.active()?link.state():receiptTicks>0 && receipt==Result.UNAVAILABLE?
                    "Нет подходящих предметов":"Нажмите на материал, чтобы внести его из рюкзака";
            label(g,Component.literal(hint),16,201,282,TEXT);
        }
    }

    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (search.isFocused() && key!=GLFW.GLFW_KEY_ESCAPE && key!=GLFW.GLFW_KEY_TAB) {
            return search.keyPressed(key,scan,mods) || minecraft.options.keyInventory.matches(key,scan);
        }
        return super.keyPressed(key,scan,mods);
    }

    private static Component name(ItemStack stack) {
        var stored = stack.get(DataComponents.STORED_ENCHANTMENTS);
        if (stored != null && stored.size() == 1) {
            var enchantment = stored.entrySet().iterator().next();
            return Enchantment.getFullname(enchantment.getKey(), enchantment.getIntValue());
        }
        return stack.getHoverName();
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("foom.trade." + key, args);
    }

    private boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= leftPos + x && mouseX < leftPos + x + width
                && mouseY >= topPos + y && mouseY < topPos + y + height;
    }

    private int productAt(double mouseX, double mouseY) {
        if (!inside(mouseX, mouseY, LIST, TOP, WIDTH - LIST - 10, ROWS * LINE)) return -1;
        int index = firstProduct + (int) (mouseY - topPos - TOP) / LINE;
        return index < goods.size() ? index : -1;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (master && button==0 && inside(mouseX,mouseY,7,7,136,20)) {
            building = inside(mouseX,mouseY,64,7,79,20);
            search.setFocused(false);
            receiptTicks=0;
            return true;
        }
        if (building) {
            if (button!=0 || menu.projects().isEmpty() || menu.pending()) return true;
            for (int i=0;i<menu.projects().size();i++) {
                if (inside(mouseX,mouseY,8,39+i*49,98,45)) { project=i; receiptTicks=0; return true; }
            }
            var link=menu.projects().get(project);
            if (link.active()) return true;
            int action=-1;
            for (int i=0;i<4;i++) if (inside(mouseX,mouseY,117,60+i*25,184,22)
                    && link.deposits()[i]<link.cost()[i]) action=i;
            if (link.ready() && inside(mouseX,mouseY,13,193,288,23)) action=4;
            if (action>=0) { waiting=true; receiptTicks=0; menu.order(project,action); }
            return true;
        }
        if (button == 0) {
            int product = productAt(mouseX, mouseY);
            if (product >= 0) {
                selected = goods.get(product);
                receiptTicks=0;
                setFocused(null);
                return true;
            }
            if (inside(mouseX, mouseY, 8, TOP, 96, CATS * CAT)) {
                int index = firstCategory + (int) (mouseY - topPos - TOP) / CAT;
                if (index < categories.size()) filter(categories.get(index));
                receiptTicks=0;
                setFocused(null);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (building) return true;
        int delta = (int) -Math.signum(vertical);
        if (inside(mouseX, mouseY, 8, TOP, 96, ROWS * LINE)) {
            firstCategory = Mth.clamp(firstCategory + delta, 0, Math.max(0, categories.size() - CATS));
            return true;
        }
        if (inside(mouseX, mouseY, LIST, TOP, WIDTH - LIST - 9, ROWS * LINE)) {
            firstProduct = Mth.clamp(firstProduct + delta, 0, Math.max(0, goods.size() - ROWS));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }
}
