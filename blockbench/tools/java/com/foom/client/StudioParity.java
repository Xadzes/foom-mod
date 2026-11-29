package com.foom.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;

public final class StudioParity {
    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        int total = 0;
        for (var entry : StudioCapture.modelParts().entrySet()) {
            var path = Path.of(args[0], entry.getKey() + ".json");
            try (var reader = Files.newBufferedReader(path)) {
                ModelPart model = LandGeometry.readStudio(reader);
                var groups = (Map<String, ModelPart>) Capture.field(model, "children");
                int count = 0;
                for (String group : groups.keySet()) {
                    count += GeometryParity.compare(entry.getValue(), model, group);
                }
                total += count;
                System.out.println(entry.getKey() + ": " + count + " rendered vertices");
            }
        }
        System.out.println("Matched " + total + " rendered vertices across all studio bindings.");
    }
}
