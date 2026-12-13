package com.foom.client;

import com.foom.Foom;
import com.foom.entity.CompanionNetwork;
import com.foom.entity.CompanionNetwork.*;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=Foom.MOD_ID,value=Dist.CLIENT)
public final class CompanionScreen extends Screen {
    private static final KeyMapping CALL = new KeyMapping("key.foom.companions",KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_H,"key.categories.foom");
    private static final int GOLD=0xfff3cf86, MINT=0xff6ce3d6, TEXT=0xffe6eceb, DIM=0xff9caec2;
    private final View view;
    private final boolean naming;
    private int x,y,selected;
    private EditBox field;
    private Button submit;

    @SubscribeEvent public static void register(RegisterKeyMappingsEvent event) { event.register(CALL); }

    @SubscribeEvent public static void key(ClientTickEvent.Post event) {
        while (CALL.consumeClick()) if (Minecraft.getInstance().screen==null) list(0);
    }

    private static void list(int page) {
        PacketDistributor.sendToServer(new Request(Action.LIST,CompanionNetwork.NONE,page,""));
    }

    public static void open(View view) {
        var mc=Minecraft.getInstance();
        if (mc.player!=null && (mc.screen==null || mc.screen instanceof CompanionScreen))
            mc.setScreen(new CompanionScreen(view));
    }

    private static Component tr(String id,Object... args) { return Component.translatable("foom.pet."+id,args); }

    private CompanionScreen(View view) {
        super(tr(view.naming().equals(CompanionNetwork.NONE) ? "title" : "name"));
        this.view=view;
        naming=!view.naming().equals(CompanionNetwork.NONE);
        for (int i=0;i<view.rows().size();i++) if (view.rows().get(i).here()) { selected=i; break; }
    }

    private Button button(int dx,int dy,int w,Component label,Runnable action) {
        return addRenderableWidget(new Button(x+dx,y+dy,w,20,label,b->action.run(),message->message.get()) {
            @Override protected void renderWidget(GuiGraphics g,int mx,int my,float delta) {
                int edge=!active ? 0xff39485a : isHoveredOrFocused()?GOLD:MINT;
                g.fill(getX(),getY(),getX()+width,getY()+20,active?0xff213d44:0xff182536);
                g.renderOutline(getX(),getY(),width,20,edge);
                g.drawCenteredString(font,getMessage(),getX()+width/2,getY()+6,active?TEXT:DIM);
            }
        });
    }

    @Override protected void init() {
        x=(width-276)/2;
        y=(height-(naming?110:222))/2;
        if (naming) {
            String value=field==null ? "" : field.getValue();
            field=addRenderableWidget(new EditBox(font,x+13,y+42,250,20,title));
            field.setMaxLength(32);
            field.setHint(tr("hint"));
            submit=button(141,77,122,tr("save"),this::save);
            submit.active=false;
            field.setResponder(s->submit.active=!s.isBlank());
            field.setValue(value);
            button(13,77,122,tr("skip"),this::onClose);
            setInitialFocus(field);
        } else {
            button(213,7,24,Component.literal("‹"),()->list(view.page()-1)).active=view.page()>0;
            button(241,7,24,Component.literal("›"),()->list(view.page()+1)).active=(view.page()+1)*CompanionNetwork.PAGE<view.total();
            submit=button(10,190,125,tr("one"),()->call(Action.ONE));
            submit.active=!view.rows().isEmpty() && view.rows().get(selected).here();
            button(141,190,125,tr("all"),()->call(Action.ALL)).active=view.rows().stream().anyMatch(Row::here)
                    || view.total()>view.rows().size();
        }
    }

    private void save() {
        if (!submit.active) return;
        PacketDistributor.sendToServer(new Request(Action.NAME,view.naming(),0,field.getValue().strip()));
        onClose();
    }

    private void call(Action action) {
        var id=action==Action.ALL ? CompanionNetwork.NONE : view.rows().get(selected).id();
        PacketDistributor.sendToServer(new Request(action,id,0,""));
        onClose();
    }

    @Override public boolean mouseClicked(double mx,double my,int b) {
        if (!naming && b==0 && mx>=x+10 && mx<x+266 && my>=y+33 && my<y+33+24*view.rows().size()) {
            selected=(int)(my-y-33)/24;
            submit.active=view.rows().get(selected).here();
            return true;
        }
        return super.mouseClicked(mx,my,b);
    }

    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (naming && field.isFocused() && (key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER)) {
            save();
            return true;
        }
        if (!naming && CALL.matches(key,scan)) { onClose(); return true; }
        return super.keyPressed(key,scan,mods);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void renderBackground(GuiGraphics g,int mx,int my,float partial) {
        g.fill(0,0,width,height,0x77050913);
        int h=naming?110:222;
        g.fill(x,y,x+276,y+h,0xff101823);
        g.renderOutline(x,y,276,h,0xffb3925e);
        g.renderOutline(x+2,y+2,272,h-4,0xff354657);
        g.drawString(font,title,x+12,y+13,GOLD,false);
        if (naming) {
            g.drawString(font,tr("public"),x+13,y+28,DIM,false);
            return;
        }
        g.drawString(font,(view.page()+1)+" / "+Math.max(1,(view.total()+5)/6),x+158,y+13,DIM,false);
        if (view.rows().isEmpty()) g.drawCenteredString(font,tr("empty"),x+138,y+99,DIM);
        for (int i=0;i<view.rows().size();i++) {
            var row=view.rows().get(i);
            int top=y+33+i*24;
            boolean hovered=mx>=x+10 && mx<x+266 && my>=top && my<top+23;
            g.fill(x+10,top,x+266,top+22,i==selected?0xff244248:hovered?0xff314056:0xff192535);
            if (i==selected) g.renderOutline(x+10,top,256,22,MINT);
            String element=row.element().toLowerCase(Locale.ROOT);
            var icon=ResourceLocation.fromNamespaceAndPath(Foom.MOD_ID,"textures/gui/genetics/element_"+element+".png");
            g.blit(icon,x+13,top+2,18,18,0,0,32,32,32,32);
            String name=row.name().isBlank()?tr("unnamed").getString():row.name();
            g.drawString(font,font.plainSubstrByWidth(name,125),x+34,top+7,TEXT,false);
            var kind=row.here()?Component.translatable("foom.anatomy.element."+element):tr("elsewhere");
            g.drawString(font,kind,x+163,top+7,row.here()?GOLD:DIM,false);
            g.drawString(font,"#"+row.id().toString().substring(0,4),x+230,top+7,DIM,false);
        }
    }
}
