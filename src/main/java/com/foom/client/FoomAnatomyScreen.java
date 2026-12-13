package com.foom.client;

import static com.foom.client.EquipmentScreen.*;
import com.foom.entity.*;
import com.foom.entity.CaterpillarGenome.MutationSlot;
import com.foom.equipment.TurretWeapon;
import com.foom.menu.EquipmentMenu;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;

/** Details remain inside the open equipment container. */
final class FoomAnatomyScreen {
    private final EquipmentScreen ui;
    private final EquipmentMenu menu;
    int scroll;
    private int y;
    private Font font;

    FoomAnatomyScreen(EquipmentScreen parent) {
        ui = parent;
        menu = parent.getMenu();
    }

    void draw(int tab, Caterpillar mount, Font font) {
        this.font = font;
        ui.clip(6,30,308,201);
        y = 31 - scroll;
        if (tab == 1) genetics(mount);
        if (tab == 2) appearance(mount);
        if (tab == 3) status(mount);
        ui.canvas.disableScissor();
        int max = Math.max(0, y + scroll - 201);
        scroll = Math.min(max,scroll);
        if (max > 0) {
            int thumb = 31+146*scroll/max;
            ui.canvas.fill(306,thumb,308,thumb+22,JADE);
            ui.label(tr("wheel"),245,210,61,DIM);
        }
        if (tab != 1) return;
        if (mount.genome().supports(CaterpillarAbility.SCANNER)) {
            int wait = menu.scannerSeconds();
            ui.button(7,204,110,18,wait == 0 ? Component.translatable("foom.anatomy.scan")
                    : Component.translatable("foom.anatomy.scan_wait",wait),false,
                    () -> { if (menu.scannerSeconds()==0) ui.sendButton(EquipmentMenu.SCANNER_BUTTON); });
        }
        if (mount.genome().supports(CaterpillarAbility.DIGGING_JAWS))
            ui.button(120,204,119,18,Component.translatable(mount.diggingEnabled()
                    ? "foom.anatomy.dig_on" : "foom.anatomy.dig_off"),mount.diggingEnabled(),
                    () -> ui.sendButton(EquipmentMenu.DIGGING_BUTTON));
    }

    private void card(String icon, Component heading, Component name, Component body) {
        var lines = font.split(body,252);
        int height = 28 + Math.max(1,lines.size())*10;
        ui.panel(7,y,297,height,0xff192535,0xff3c5061);
        ui.icon(icon,11,y+5,28);
        ui.label(heading,44,y+4,icon.startsWith("element_") ? 232 : 255,GOLD);
        ui.label(name,44,y+15,255,JADE);
        int row = y+26;
        for (var line:lines) {
            ui.canvas.drawString(font,line,44,row,TEXT,false);
            row+=10;
        }
        y+=height+3;
    }

    private void genetics(Caterpillar mount) {
        var genome = mount.genome();
        var element = genome.element();
        boolean ascended = genome.lineage() == CaterpillarGenome.Lineage.ASCENDED_ETHER;
        String id = element.name().toLowerCase(Locale.ROOT);
        card("element_"+id,tr("innate").append("  /  ").append(anatomy("element",ascended ? "ascended_ether" : id)),
                tr("power."+id),tr("desc."+id,CaterpillarHud.POWER.getTranslatedKeyMessage()));
        ui.icon("power_"+id,278,34-scroll,20);
        for (var slot : MutationSlot.values()) {
            var organ = genome.mutations().get(slot);
            var heading = tr(slot == MutationSlot.ELEMENTAL ? "elemental" : "functional");
            if (organ == null) {
                card("empty",heading,tr("absent"),Component.empty());
                continue;
            }
            if (slot == MutationSlot.ELEMENTAL)
                heading.append("  /  ").append(anatomy("element",organ.element())).append(" · ")
                        .append(tr(organ.element()==element ? "native" : "foreign"));
            card(organ.name(),heading,Component.translatable(organ.key()),Component.translatable(organ.key()+".desc"));
        }
        card("form",tr("form"),Component.translatable(genome.form().key()),Component.translatable(genome.form().key()+".desc"));
    }

    private void appearance(Caterpillar mount) {
        var g=mount.genome();
        ui.panel(7,y,139,112,0xff0a131d,0xff374c60);
        ui.drawPreview(ui.canvas,mount,8,y+1,145,y+110);
        int row=y;
        field("color",anatomy("color",mount.getVariant().id()));
        field("eyes",anatomy("eye",mount.getEyeShape().id()));
        field("pigment",anatomy("pigment",g.eyeColor()));
        field("pattern",anatomy("pattern",g.pattern()));
        field("glow",anatomy("pigment",g.visibleGlowColor()));
        field("scale",Component.literal(Math.round(g.scale()*100)+"%"));
        field("body",anatomy("body",g.body()));
        field("nature",anatomy("temperament",mount.temperament()));
        y=row+117;
        ui.label(tr("traits"),9,y,280,GOLD);
        y+=11;
        if (mount.getVisualTraits().isEmpty()) ui.label(tr("absent"),9,y,250,DIM);
        int n=0;
        for (var trait : mount.getVisualTraits()) {
            int x=8+(n%2)*148;
            ui.icon(trait.id(),x,y,18);
            ui.label(anatomy("trait",trait.id()),x+20,y+5,127,TEXT);
            if (++n%2==0) y+=19;
        }
        if (n%2==1) y+=19;
    }

    private void field(String key, Component value) {
        ui.label(tr(key),151,y+3,64,GOLD);
        ui.label(value,217,y+3,87,TEXT);
        y+=14;
    }

    private void stat(String id,String value,int x) {
        ui.icon(id,x,y,17);
        ui.label(tr(id),x+20,y+5,71,GOLD);
        ui.label(Component.literal(value),x+92,y+5,54,TEXT);
    }

    private static String num(double v) { return String.format(Locale.ROOT,"%.2f",v); }

    private void status(Caterpillar mount) {
        stat("health",Math.round(menu.health())+"/"+Math.round(menu.maxHealth()),8);
        stat("stamina",mount.stamina()+"/"+mount.maxStamina(),157);
        y+=20;
        stat("land",num(menu.landSpeed()),8);
        stat("swim",num(menu.swimSpeed())+"×",157);
        y+=20;
        stat("damage",num(menu.attackDamage()),8);
        if (menu.flightSpeed()>0) stat("flight",num(menu.flightSpeed()),157);
        y+=23;
        ui.label(tr("effects"),10,y,290,GOLD);
        y+=13;
        boolean any=false;
        for (var effect : BuiltInRegistries.MOB_EFFECT) {
            if (!menu.hasEffect(BuiltInRegistries.MOB_EFFECT.getId(effect))) continue;
            ui.label(effect.getDisplayName(),11,y,280,switch(effect.getCategory()) {
                case BENEFICIAL -> JADE;
                case HARMFUL -> 0xffff9084;
                default -> TEXT;
            });
            any=true;
            y+=11;
        }
        if (!any) { ui.label(tr("absent"),11,y,280,DIM); y+=11; }
        y+=5;
        ui.label(tr("weapons"),10,y,280,GOLD);
        y+=12;
        any=false;
        for (var slot:menu.equipmentSlots()) {
            var weapon=TurretWeapon.of(slot.getItem().getItem());
            if (weapon==null) continue;
            any=true;
            ui.panel(7,y,297,21,0xff192535,0xff3c5061);
            ui.canvas.renderItem(slot.getItem(),10,y+2);
            ui.label(Component.literal("#"+(slot.address().segment()+1)+" · ").append(slot.definition().label()),30,y+7,62,JADE);
            ui.label(slot.getItem().getHoverName(),93,y+7,149,TEXT);
            ui.label(Component.literal(slot.energy()+"/"+weapon.capacity()),248,y+7,54,GOLD);
            y+=23;
        }
        if (!any) ui.label(tr("absent"),11,y,280,DIM);
    }
}
