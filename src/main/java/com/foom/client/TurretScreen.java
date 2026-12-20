package com.foom.client;

import com.foom.equipment.TurretWeapon;
import com.foom.menu.TurretMenu;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;

final class TurretScreen extends AbstractContainerScreen<TurretMenu> {
    private static final int GOLD=0xffffd783, JADE=0xff67f5e1, WHITE=0xffe6ecfa, MUTED=0xffa4b7cf,
            RIM=0xff50627c, DARK=0xff0a1120;
    private static final String[] STATES = {"disabled","standby","no_energy","idle","tracking","charging","firing","cooldown"};
    private Button convert, toggle;
    private float yaw=-128, pitch=-15, zoom=1;
    private boolean rotating;
    private int extra;
    private Component tip;

    TurretScreen(TurretMenu menu, Inventory inventory, Component title) {
        super(menu,inventory,title);
    }

    private static Component tr(String id,Object... args) {
        return Component.translatable("foom.weapon."+id,args);
    }

    private String state() {
        return STATES[Mth.clamp(menu.state(),0,STATES.length-1)];
    }

    @Override protected void init() {
        imageWidth=Mth.clamp(width-12,TurretMenu.WIDTH,390);
        extra=Mth.clamp(height-248,0,66);
        imageHeight=TurretMenu.HEIGHT+extra;
        super.init();
        // Keep vanilla slots and hit testing at 1:1. Only the upper panels grow.
        topPos+=extra;
        convert=action(38,125,135,22,"convert",TurretMenu.REFUEL_BUTTON,JADE);
        toggle=action(180,179,imageWidth-190,22,"power",TurretMenu.TOGGLE_BUTTON,GOLD);
        action(180,205,imageWidth-190,22,"back",TurretMenu.BACK_BUTTON,WHITE);
    }

    @Override protected boolean hasClickedOutside(double x,double y,int left,int top,int button) {
        return x<left || x>=left+imageWidth || y<top-extra || y>=top+TurretMenu.HEIGHT;
    }

    private Button action(int x,int y,int w,int h,String icon,int id,int color) {
        Component text=id==TurretMenu.BACK_BUTTON ? tr("back") :
                Component.translatable(id==TurretMenu.REFUEL_BUTTON?"foom.turret.refuel":"foom.turret.disable");
        return addRenderableWidget(new Button(leftPos+x,topPos+y,w,h,text,b->{
            if (minecraft.gameMode!=null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
        },s->s.get()) {
            @Override protected void renderWidget(GuiGraphics g,int mx,int my,float delta) {
                int ink=active?color:MUTED;
                boolean focus=active && isHoveredOrFocused();
                int bx=getX(),by=getY();
                panel(g,bx,by,width,height,focus?0xff28535d:active && color==JADE?0xff163d44:0xff1a273b,
                        focus?WHITE:active && color==JADE?JADE:RIM);
                int start=bx+(width-font.width(getMessage())-16)/2;
                WeaponPixels.icon(g,icon,start,by+6,ink);
                g.drawString(font,getMessage(),start+16,by+7,ink,false);
                WeaponPixels.shard(g,bx+width-2,by+height-2,-1,-1,false);
            }
        });
    }

    private boolean overPreview(double x,double y) {
        return x>=leftPos+10 && x<leftPos+173 && y>=topPos+26-extra && y<topPos+102;
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if (button==0 && overPreview(x,y) && menu.getCarried().isEmpty()) return rotating=true;
        return super.mouseClicked(x,y,button);
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (rotating && button==0) {
            yaw+=dx*1.6f;
            pitch=Mth.clamp(pitch-(float)dy,-75,75);
            return true;
        }
        return super.mouseDragged(x,y,button,dx,dy);
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        if (rotating && button==0) { rotating=false; return true; }
        return super.mouseReleased(x,y,button);
    }

    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if (!overPreview(x,y)) return super.mouseScrolled(x,y,horizontal,vertical);
        zoom=Mth.clamp(zoom+(float)vertical*.12f,.55f,2.4f);
        return true;
    }

    @Override public void render(GuiGraphics g,int x,int y,float partial) {
        tip=null;
        convert.active=menu.energy()+TurretWeapon.ENERGY_PER_PACK<=menu.weapon().capacity()
                && menu.getSlot(0).getItem().is(menu.weapon().ammo());
        toggle.setMessage(Component.translatable(menu.enabled()?"foom.turret.disable":"foom.turret.enable"));
        super.render(g,x,y,partial);
        if (hoveredSlot==menu.getSlot(0) && !hoveredSlot.hasItem())
            tip=tr("fuel",menu.weapon().ammo().getDescription(),TurretWeapon.ENERGY_PER_PACK);
        if (tip!=null) g.renderTooltip(font,tip,x,y);
        else renderTooltip(g,x,y);
    }

    private static void panel(GuiGraphics g,int x,int y,int w,int h,int fill,int edge) {
        g.fillGradient(x,y,x+w,y+h,fill,0xff101928);
        g.renderOutline(x,y,w,h,edge);
    }

    @Override protected void renderLabels(GuiGraphics g,int x,int y) {}

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        var weapon=menu.weapon();
        int top=-extra, w=imageWidth;
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        panel(g,0,top,w,imageHeight,0xff0c1525,0xffd5ab63);
        g.renderOutline(2,top+2,w-4,imageHeight-4,0xff54637b);
        g.fill(12,top+22,w-12,top+23,RIM);
        g.fill(16,top+23,50,top+24,weapon.glow);
        var icon=ResourceLocation.fromNamespaceAndPath("foom","textures/gui/genetics/element_"+weapon.element+".png");
        g.blit(icon,18,top+4,17,17,0,0,32,32,32,32);
        var heading=menu.turretStack().getHoverName();
        var location=tr("location",Component.translatable("foom.rack."+weapon.size()),menu.address().segment()+1,
                Component.translatable("foom.equipment.slot."+menu.address().point().name().toLowerCase(Locale.ROOT)));
        int right=w-19-font.width(location);
        g.drawString(font,location,right,top+9,MUTED,false);
        text(g,heading,39,top+9,right-45,GOLD,mx,my);
        if (right-39-font.width(heading)>44) WeaponPixels.rune(g,(right+39+font.width(heading))/2,top+12);
        preview(g,weapon,top+26);
        energy(g,weapon);
        details(g,weapon,mx,my);
        for (var slot:menu.slots) {
            int x=slot.x-1,y=slot.y-1;
            panel(g,x,y,18,18,0xff0a101d,slot.index==0?GOLD:RIM);
            if (slot.index==0 && !slot.hasItem()) {
                g.renderItem(weapon.ammo().getDefaultInstance(),slot.x,slot.y);
                g.fill(slot.x,slot.y,slot.x+16,slot.y+16,200,0x990a101d);
            }
        }
        WeaponPixels.rune(g,w/2,231);
        for(int sx:new int[]{1,-1}) for(int sy:new int[]{1,-1})
            WeaponPixels.shard(g,sx>0?3:w-4,sy>0?top+3:232,sx,sy,true);
        g.pose().popPose();
    }

    private void preview(GuiGraphics g,TurretWeapon weapon,int y) {
        int h=102-y;
        panel(g,10,y,163,h,DARK,0xff917758);
        for(int i=18;i<172;i+=13) g.fill(i,y+1,i+1,101,0xff1d3046);
        for(int i=y+8;i<101;i+=13) g.fill(11,i,172,i+1,0xff1d3046);
        for(int sx:new int[]{1,-1}) for(int sy:new int[]{1,-1}) {
            WeaponPixels.shard(g,sx>0?11:171,sy>0?y+1:100,sx,sy,false);
            int x=sx>0?21:161, t=sy>0?y+11:90;
            g.fill(x,t,x+sx*7,t+1,JADE);
            g.fill(x,t,x+1,t+sy*7,JADE);
        }
        g.flush();
        g.enableScissor(leftPos+11,topPos+y+1,leftPos+172,topPos+101);
        var pose=g.pose();
        pose.pushPose();
        pose.translate(91,y+h*.5f,150);
        try {
            var buffers=minecraft.renderBuffers().bufferSource();
            CaterpillarEquipmentRenderer.turretModel(weapon).preview(pose,buffers,124,h-24,zoom,yaw,pitch,
                    state().toUpperCase(Locale.ROOT),menu.energy());
            buffers.endBatch();
        } finally {
            pose.popPose();
            g.disableScissor();
        }
    }

    private void energy(GuiGraphics g,TurretWeapon weapon) {
        WeaponPixels.icon(g,"energy",12,105,GOLD);
        g.drawString(font,tr("energy"),26,106,GOLD,false);
        String amount=menu.energy()+" / "+weapon.capacity();
        g.drawString(font,amount,171-font.width(amount),106,JADE,false);
        g.fill(11,116,172,122,0xff34465d);
        g.fill(12,117,171,121,DARK);
        int end=12+159*menu.energy()/weapon.capacity();
        g.fillGradient(12,117,end,121,0xffb3fff9,0xff18b9bc);
        for (int n=TurretWeapon.ENERGY_PER_PACK;n<weapon.capacity();n+=TurretWeapon.ENERGY_PER_PACK) {
            int mark=12+159*n/weapon.capacity();
            g.fill(mark,117,mark+1,121,DARK);
        }
        String percent=Math.round(menu.energy()*100f/weapon.capacity())+"%";
        g.drawString(font,percent,108-font.width(percent)/2,106,MUTED,false);
    }

    private void text(GuiGraphics g,Component label,int x,int y,int max,int color,int mx,int my) {
        int length=font.width(label);
        float fit=length>max?(float)max/length:1;
        if (fit<.78f) {
            if (mx>=leftPos+x && mx<leftPos+x+max && my>=topPos+y && my<topPos+y+10) tip=label;
            g.drawString(font,font.plainSubstrByWidth(label.getString(),max-7)+"…",x,y,color,false);
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x,y+4-4*fit,0);
        g.pose().scale(fit,fit,1);
        g.drawString(font,label,0,0,color,false);
        g.pose().popPose();
    }

    private static String number(double value) {
        return value==(int)value?Integer.toString((int)value):Double.toString(value);
    }

    private Component seconds(int ticks) { return tr("seconds",number(ticks/20.0)); }

    private void details(GuiGraphics g,TurretWeapon weapon,int mx,int my) {
        int w=imageWidth-190, y=26-extra, split=extra/3;
        String key=weapon.model+".";
        panel(g,180,y,w,42+split,0xff1c2b42,weapon.glow);
        WeaponPixels.icon(g,"shot",186,y+5,weapon.glow);
        text(g,tr(key+"title"),201,y+6,w-26,GOLD,mx,my);
        text(g,tr(key+"effect"),186,y+18+split/2,w-12,WHITE,mx,my);
        if (split>8) g.fill(186,y+25+split,180+w-6,y+26+split,0xff35495e);
        WeaponPixels.icon(g,"target",186,y+29+split,JADE);
        text(g,tr("targets"),201,y+30+split,w-26,JADE,mx,my);
        y+=45+split;
        int line=(78+extra-split)/5;
        panel(g,180,y,w,5*line,0xff19283e,RIM);
        Component damage=weapon.damageInterval>0?tr("rate",number(weapon.damage),seconds(weapon.damageInterval)):
                Component.literal(number(weapon.damage));
        row(g,y,line,"range",tr("blocks",number(weapon.range)),mx,my);
        row(g,y+line,line,"damage",damage,mx,my);
        row(g,y+2*line,line,"burst",weapon.durationTicks>0?seconds(weapon.durationTicks):
                Component.literal(Integer.toString(weapon.volleys)),mx,my);
        row(g,y+3*line,line,"reload",seconds(weapon.cooldown),mx,my);
        row(g,y+4*line,line,"cost",Component.literal(Integer.toString(weapon.cost)),mx,my);
        y+=5*line+3;
        boolean charging=state().equals("charging"), cooling=state().equals("cooldown");
        int color=!menu.enabled() || state().equals("no_energy")?GOLD:JADE;
        panel(g,180,y,w,175-y,0xff1a3040,RIM);
        int textY=y+(175-y-8)/2;
        WeaponPixels.icon(g,"state",186,textY-1,color);
        g.fill(180,y+2,182,173,color);
        Component status=Component.translatable("foom.turret.state."+state());
        if (cooling) status=status.copy().append(" ").append(seconds((menu.cooldown()+1)/2*2));
        if (charging) status=tr("charging",menu.charge()*100/Math.max(1,weapon.charge));
        text(g,status,201,textY,w-26,color,mx,my);
        if (charging || cooling) {
            int length=(w-8)*(charging?menu.charge():weapon.cooldown-menu.cooldown())/
                    Math.max(1,charging?weapon.charge:weapon.cooldown);
            g.fill(184,172,184+length,174,color);
        }
    }

    private void row(GuiGraphics g,int y,int h,String id,Component value,int mx,int my) {
        int right=imageWidth-17, start=right-font.width(value);
        int base=y+(h-8)/2;
        g.fill(185,y+h-1,right,y+h,0xff324158);
        WeaponPixels.icon(g,id,186,base-1,0xff94d8ed);
        text(g,tr(id.equals("damage") && menu.weapon().volleys>1?"max_damage":id),201,base,start-204,WHITE,mx,my);
        g.drawString(font,value,start,base,JADE,false);
    }
}
