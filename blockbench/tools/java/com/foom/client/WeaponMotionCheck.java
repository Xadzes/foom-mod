package com.foom.client;

import com.foom.equipment.TurretWeapon;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;

/** Exercise the actual client bones without a window or a running world. */
public final class WeaponMotionCheck {
    private static List<Float> pose(ModelPart head) {
        List<Float> values = new ArrayList<>();
        head.getAllParts().forEach(p -> {
            for (float v : new float[]{p.x,p.y,p.z,p.xRot,p.yRot,p.zRot,p.xScale,p.yScale,p.zScale}) {
                if (!Float.isFinite(v)) throw new AssertionError("Invalid pose");
                values.add(v == 0 ? 0f : v);
            }
            values.add(p.visible ? 1f : 0f);
        });
        return values;
    }

    public static void main(String[] args) throws Exception {
        for (var weapon : TurretWeapon.values()) {
            var file = Path.of("src/main/resources/assets/foom/anatomy",weapon.geometry()+".json");
            var root = JsonParser.parseString(Files.readString(file)).getAsJsonObject().getAsJsonObject("root");
            var head = TurretGeometry.part(root).getChild("rotating_base").getChild("head");
            var lights = head.getChild("indicators");
            var rest = pose(head);
            boolean moved = false;
            for (int frame=0; frame<=180; frame++) {
                float t=frame*.25f;
                WeaponMotion.apply(weapon,head,lights,t,"FIRING");
                moved |= !pose(head).equals(rest);
                WeaponMotion.apply(weapon,head,lights,100,"IDLE");
                if (!pose(head).equals(rest)) throw new AssertionError(weapon+" leaked frame "+frame);
            }
            if (!moved) throw new AssertionError(weapon+" did not animate");
            System.out.println("Motion OK "+weapon);
        }
    }
}
