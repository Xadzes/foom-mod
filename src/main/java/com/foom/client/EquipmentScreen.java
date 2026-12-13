package com.foom.client;

import com.foom.entity.*;
import com.foom.equipment.*;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.equipment.EquipmentLayout.Segment;
import com.foom.menu.EquipmentMenu;
import com.foom.menu.EquipmentMenu.EquipmentSlot;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class EquipmentScreen extends AbstractContainerScreen<EquipmentMenu> {
    static final int GOLD = 0xfff3cf86, TEXT = 0xffe6eceb, JADE = 0xff6ce3d6, DIM = 0xffa1b4c6;
    private static final int RIM = 0xff536375;
    private record Action(int x, int y, int w, int h, Runnable run) {}
    private final List<Action> actions = new ArrayList<>();
    private final FoomAnatomyScreen dossier = new FoomAnatomyScreen(this);
    private final int frontSegment;
    private int tab, mx, my;
    private float rotation, zoom = 1;
    private boolean rotating;
    private List<Component> tip;
    GuiGraphics canvas;

    EquipmentScreen(EquipmentMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = EquipmentMenu.WIDTH;
        imageHeight = menu.inventoryY() + 82;
        frontSegment = menu.layout().segments().stream().mapToInt(Segment::id).filter(i -> i >= 0).findFirst().orElse(-1);
    }

    static net.minecraft.network.chat.MutableComponent tr(String id, Object... args) { return Component.translatable("foom.ui." + id, args); }
    static Component anatomy(String family, Object key) {
        return Component.translatable("foom.anatomy." + family + "." + key.toString().toLowerCase(Locale.ROOT));
    }

    void sendButton(int id) {
        if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    boolean over(int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h; }
    void clip(int x1,int y1,int x2,int y2) {
        canvas.enableScissor(leftPos+x1,topPos+y1,leftPos+x2,topPos+y2);
    }

    void panel(int x, int y, int w, int h, int bg, int edge) {
        canvas.fill(x,y,x+w,y+h,bg);
        canvas.renderOutline(x,y,w,h,edge);
    }
    void icon(String id, int x, int y, int size) {
        var path = ResourceLocation.fromNamespaceAndPath("foom","textures/gui/genetics/" + id.toLowerCase(Locale.ROOT) + ".png");
        canvas.blit(path,x,y,size,size,0,0,32,32,32,32);
    }
    void label(Component c, int x, int y, int width, int color) {
        String s = c.getString();
        if (font.width(s) > width && font.width(s) * .8F <= width) {
            float fit = (float)width / font.width(s);
            canvas.pose().pushPose();
            canvas.pose().translate(x,y+4-4*fit,0);
            canvas.pose().scale(fit,fit,1);
            canvas.drawString(font,s,0,0,color,false);
            canvas.pose().popPose();
            return;
        }
        if (font.width(s) > width) {
            if (over(x,y,width,10)) tip = List.of(c);
            s = font.plainSubstrByWidth(s, width-6) + "…";
        }
        canvas.drawString(font,s,x,y,color,false);
    }
    void button(int x, int y, int w, int h, Component name, boolean selected, Runnable action) {
        boolean hover = over(x,y,w,h);
        panel(x,y,w,h,selected ? 0xff244248 : hover ? 0xff314056 : 0xff202c3c,selected ? JADE : hover ? GOLD : RIM);
        int width = Math.min(w-6, font.width(name));
        label(name,x+(w-width)/2,y+(h-8)/2,width,selected ? JADE : TEXT);
        actions.add(new Action(x,y,w,h,action));
    }

    @Override public void render(GuiGraphics graphics, int x, int y, float partial) {
        mx = x-leftPos;
        my = y-topPos;
        tip = null;
        actions.clear();
        super.render(graphics,x,y,partial);
        if (hoveredSlot instanceof EquipmentSlot slot && tab == 0) {
            var lines = new ArrayList<Component>();
            if (slot.hasItem()) lines.add(slot.getItem().getHoverName());
            lines.add(slot.definition().label());
            var point = slot.address().point();
            var size = menu.socket(point);
            if (size != null) {
                lines.add(tr("class", Component.translatable("foom.rack." + size.name())));
                if (size == WeaponRack.Size.MEDIUM) lines.add(tr("small_ok"));
                if (slot.hasItem()) lines.add(Component.translatable("foom.turret.energy", slot.energy(),
                        TurretWeapon.of(slot.getItem().getItem()).capacity()));
            }
            var stack = menu.getCarried();
            var weapon = TurretWeapon.of(stack.getItem());
            if (!slot.definition().editable()) lines.add(tr("locked"));
            else if (point == Point.TOP && EquipmentMenu.SOCKETS.stream().anyMatch(menu::selectedTurret)) lines.add(tr("detach"));
            else if (!stack.isEmpty()) {
                if (slot.hasItem()) lines.add(tr("occupied"));
                else if (size != null && (weapon == null || !size.accepts(weapon.size()))) lines.add(tr("wrong_class"));
                else if (!(stack.getItem() instanceof FoomEquipmentItem item) ||
                        !slot.definition().accepts().contains(item.equipmentCategory())) lines.add(tr("wrong_slot"));
            }
            tip = lines;
        }
        if (tip != null) graphics.renderComponentTooltip(font,tip,x,y);
        else if (tab == 0) renderTooltip(graphics,x,y);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int x, int y) {}

    @Override protected void renderBg(GuiGraphics graphics, float partial, int x, int y) {
        canvas = graphics;
        graphics.pose().pushPose();
        graphics.pose().translate(leftPos, topPos, 0);
        panel(0,0,imageWidth,imageHeight,0xff101823,0xffb3925e);
        graphics.renderOutline(2,2,imageWidth-4,imageHeight-4,0xff354657);
        var mount = minecraft.level != null && minecraft.level.getEntity(menu.mountId()) instanceof Caterpillar c ? c : null;
        int[] stops = {6, 81, 146, 242, 308};
        for (int i=0; i<4; i++) {
            int idx=i, start=stops[i], w=stops[i+1]-start-1;
            var name=tr("tab"+i);
            boolean on=tab==i;
            panel(start,6,w,20,on ? 0xff244248 : over(start,6,w,20) ? 0xff324152 : 0xff1a2532, on ? JADE : RIM);
            icon("tab"+i,start+2,8,16);
            float fit = Math.min(1F,(w-21F)/font.width(name));
            graphics.pose().pushPose();
            graphics.pose().translate(start+19,16-4*fit,0);
            graphics.pose().scale(fit,fit,1);
            graphics.drawString(font,name,0,0,on ? JADE : GOLD,false);
            graphics.pose().popPose();
            actions.add(new Action(start,6,w,20,()->{
                if (!menu.getCarried().isEmpty()) return;
                tab=idx;
                menu.inspect(tab!=0);
                dossier.scroll=0;
                rotating=false;
            }));
        }
        if (tab==0) equipment(mount);
        else if (mount!=null) dossier.draw(tab,mount,font);
        graphics.pose().popPose();
    }

    private void equipment(Caterpillar mount) {
        var segments=menu.layout().segments();
        int w=Math.min(36,302/segments.size());
        for (int i=0; i<segments.size(); i++) {
            int idx=i, id=segments.get(i).id(), x=157-w*segments.size()/2+i*w;
            button(x,30,w-1,15,id<0 ? Component.translatable("foom.equipment.head_short") : Component.literal(""+(id+1)),
                    i==menu.selectedIndex(),()->sendButton(EquipmentMenu.FIRST_SEGMENT_BUTTON+idx));
        }
        panel(6,49,190,92,0xff0a121c,RIM);
        for (int i=15;i<195;i+=16) canvas.fill(i,51,i+1,139,0xff142330);
        for (int i=61;i<140;i+=16) canvas.fill(8,i,194,i+1,0xff142330);
        if (mount!=null) drawPreview(canvas,mount,7,50,195,140);
        panel(199,49,109,92,0xff182332,RIM);
        var current=segments.get(menu.selectedIndex());
        var top=menu.equipmentSlots().stream().filter(s->s.isActive() && s.address().point()==Point.TOP).findFirst();
        label(top.isPresent() && top.get().hasItem() ? top.get().getItem().getHoverName() :
                current.id()<0 ? Component.translatable("foom.equipment.head") : Component.translatable("foom.equipment.segment",current.id()+1),
                204,53,99,GOLD);
        for (int i=0;i<3;i++) {
            int index=i;
            Point point=EquipmentMenu.SOCKETS.get(i);
            var size=menu.socket(point);
            if (size==null) continue;
            int x=i==0 ? 222 : i==1 ? 270 : 246;
            icon(size.name(),x-14,101,14);
            var side=Component.translatable("foom.equipment.slot."+point.id());
            label(side.copy().append(" · ").append(Component.translatable("foom.rack."+size.name())),x-16,89,46,JADE);
            if (menu.selectedTurret(point)) button(i==0 ? 203 : i==1 ? 266 : 236,121,35,15,tr("open"),false,()->sendButton(EquipmentMenu.OPEN_TURRET_BUTTON+index));
        }
        if (menu.canMirror() && over(244,121,19,15)) tip=List.of(Component.translatable("foom.equipment.mirror"));
        if (menu.canMirror()) button(244,121,19,15,Component.literal("⇄"),false,()->sendButton(EquipmentMenu.MIRROR_BUTTON));
        if (!menu.selectedCargo().isEmpty()) button(204,111,99,19,Component.translatable("foom.equipment.open_cargo"),
                false,()->sendButton(EquipmentMenu.OPEN_CARGO_BUTTON));
        if (mount!=null) {
            label(mount.getDisplayName(),9,151,61,GOLD);
            icon("health",9,165,14);
            label(Component.literal((int)menu.health()+"/"+(int)menu.maxHealth()),24,169,46,TEXT);
            icon("stamina",9,183,14);
            label(Component.literal(mount.stamina()+"%"),24,187,46,JADE);
            label(tr("rotate"),244,155,63,DIM);
            label(tr("drag"),244,168,63,TEXT);
            label(tr("zoom"),244,190,63,DIM);
            label(tr("wheel"),244,203,63,TEXT);
        }
        for (var slot : menu.slots) if (slot.isActive())
            panel(slot.x-1,slot.y-1,18,18,0xff0b111c,slot instanceof EquipmentSlot ? 0xffceac69 : RIM);
    }

    @Override public boolean mouseClicked(double x,double y,int b) {
        mx=(int)x-leftPos; my=(int)y-topPos;
        if (b==0) {
            for (var a:actions) if (over(a.x,a.y,a.w,a.h)) { a.run.run(); return true; }
            if (tab==0 && over(7,50,188,90) && menu.getCarried().isEmpty()) return rotating=true;
        }
        return tab!=0 || super.mouseClicked(x,y,b);
    }

    @Override public boolean mouseReleased(double x,double y,int b) {
        rotating=false;
        return tab!=0 || super.mouseReleased(x,y,b);
    }

    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy) {
        if (rotating) { rotation+= (float)dx*.025F; return true; }
        return tab!=0 || super.mouseDragged(x,y,b,dx,dy);
    }

    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if (tab!=0) { dossier.scroll=Math.max(0,dossier.scroll-(int)Math.signum(dy)*12); return true; }
        if (x-leftPos>=7 && x-leftPos<195 && y-topPos>=50 && y-topPos<140) {
            zoom=Mth.clamp(zoom+(float)dy*.12F,.55F,2.4F); return true;
        }
        return super.mouseScrolled(x,y,dx,dy);
    }

    void drawPreview(GuiGraphics graphics, Caterpillar mount, int x1, int y1, int x2, int y2) {
        var head = mount.getPosition(1);
        float yaw = mount.yBodyRot * Mth.DEG_TO_RAD;
        if (frontSegment >= 0 && frontSegment < mount.getSegmentCount()) {
            var front = head.subtract(mount.getSegmentPosition(frontSegment, 1));
            if (front.horizontalDistanceSqr() > 0.0001) {
                yaw = (float) Mth.atan2(-front.x, front.z);
            }
        }
        Quaternionf pose = new Quaternionf().rotateZ(Mth.PI).rotateX(0.25F).rotateY(yaw + 1.14F + rotation);
        Vector3f point = new Vector3f();
        float minX = 0;
        float maxX = 0;
        float minY = 0;
        float maxY = 0;
        for (Segment segment : menu.layout().segments()) {
            if (segment.id() < 0 || segment.id() >= mount.getSegmentCount()) {
                continue;
            }
            var offset = mount.getSegmentPosition(segment.id(), 1).subtract(head);
            pose.transform(point.set((float) offset.x, (float) offset.y, (float) offset.z));
            minX = Math.min(minX, point.x);
            maxX = Math.max(maxX, point.x);
            minY = Math.min(minY, point.y);
            maxY = Math.max(maxY, point.y);
        }
        boolean guardian = mount instanceof BoneGuardianFoom;
        float scale = Math.min((x2 - x1 - 10) / (maxX - minX + (guardian ? 3.5F : 2.9F)),
                (y2 - y1 - 8) / (maxY - minY + (guardian ? 4.8F : 3.4F)));
        Vector3f offset = new Vector3f(-(minX + maxX) * 0.5F, 1.0F - (minY + maxY) * 0.5F, 0);
        scale *= zoom;
        clip(x1,y1,x2,y2);
        InventoryScreen.renderEntityInInventory(graphics, (x1 + x2) / 2F, (y1 + y2) / 2F + (guardian ? 4 : 0),
                scale, offset, pose, null, mount);
        if (tab == 0) {
            var id = menu.layout().segments().get(menu.selectedIndex()).id();
            var pos = id < 0 ? head : mount.getSegmentPosition(id,1);
            var delta = pos.subtract(head);
            pose.transform(point.set((float)delta.x,(float)delta.y+1,(float)delta.z));
            int cx = Math.round((x1+x2)/2F + scale*(point.x+offset.x));
            int cy = Math.round((y1+y2)/2F + scale*(point.y+offset.y));
            graphics.pose().pushPose();
            graphics.pose().translate(0,0,650);
            for (int i=0;i<5;i++) graphics.fill(cx-4+i,cy-23+i,cx+5-i,cy-22+i,JADE);
            for (int i : new int[]{-1,1}) {
                int edge = cx + i * Math.round(scale*.55F);
                graphics.fill(edge-1,cy+13,edge+1,cy+18,JADE);
                graphics.fill(edge,cy+16,edge-i*6,cy+18,JADE);
            }
            graphics.pose().popPose();
        }
        graphics.disableScissor();
    }

}
