package com.foom.client;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;

/** Matches oriented quads, allowing different cyclic starting vertices and render-group traversal. */
public final class GeometryParity {
    private static boolean sameQuad(List<float[]> original, int offset, List<float[]> actual, int start) {
        for (int rotation=0; rotation<4; rotation++) {
            boolean same=true;
            for (int i=0;i<4 && same;i++) {
                float[] a=original.get(offset+i), b=actual.get(start+(i+rotation)%4);
                for (int j=0;j<a.length;j++) {
                    if (Math.abs(a[j]-b[j])>0.00001F) { same=false; break; }
                }
            }
            if (same) return true;
        }
        return false;
    }

    private static int compare(ModelPart legacy, ModelPart imported, String name) {
        var expected=ClientProbe.draw(legacy.getChild(name));
        var actual=ClientProbe.draw(imported.getChild(name));
        if (expected.size()!=actual.size()) throw new AssertionError(name+" vertex count");
        var unmatched=new ArrayList<Integer>();
        for (int i=0;i<actual.size();i+=4) unmatched.add(i);
        for (int i=0;i<expected.size();i+=4) {
            final int start=i;
            int match=unmatched.stream().filter(j->sameQuad(expected,start,actual,j)).findFirst()
                    .orElseThrow(()->new AssertionError(name+" unmatched oriented quad "+start/4));
            unmatched.remove(Integer.valueOf(match));
        }
        return actual.size();
    }

    public static void main(String[] args) throws Exception {
        var old=new CaterpillarModel();
        var body=(ModelPart) Capture.field(old,"root");
        var face=(ModelPart) Capture.field(Capture.field(old,"face"),"root");
        try (var reader=Files.newBufferedReader(Path.of(args[0]))) {
            var land=LandGeometry.read(reader);
            int count=0;
            for (String name : List.of("belly","left_feet","right_feet","head_shell","head_fur","head_spots","antennae","antenna_tips"))
                count+=compare(body,land.head(),name);
            for (String name : List.of("mouth","labrum","left_jaw","right_jaw","ROUND"))
                count+=compare(face,land.head(),name);
            for (String name : List.of("belly","left_feet","right_feet","segment_shell","segment_fur","front_spots","rear_spots"))
                count+=compare(body,land.segment(),name);
            System.out.println("Matched "+count+" vertices including transformed position, normal, winding and UV.");
        }
    }
}
