package com.foom.equipment;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

public record EquipmentLayout(List<Segment> segments) {
    public static final int HEAD = -1;

    public EquipmentLayout {
        segments = List.copyOf(segments);
    }

    public enum Category {
        SADDLE, CARGO, RACK, WEAPON, ARMOR, SPECIAL, UPGRADE
    }

    public enum Point {
        SADDLE("saddle"), TOP("top"), LEFT("left"), RIGHT("right"),
        PORT("port"), STARBOARD("starboard"), CENTER("center");

        public boolean socket() {
            return this == PORT || this == STARBOARD || this == CENTER;
        }

        private final String id;

        Point(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        public static Point byId(String id) {
            for (Point point : values()) {
                if (point.id.equals(id)) {
                    return point;
                }
            }
            return null;
        }
    }

    public record Address(int segment, Point point) {}

    public record Mount(Point point, Set<Category> accepts, boolean editable) {
        public Mount {
            accepts = Set.copyOf(accepts);
        }

        public Component label() {
            return Component.translatable("foom.equipment.slot." + point.id());
        }
    }

    public record Segment(int id, List<Mount> mounts) {
        public Segment {
            mounts = List.copyOf(mounts);
        }

        public Mount mount(Point point) {
            for (Mount mount : mounts) {
                if (mount.point == point) {
                    return mount;
                }
            }
            return null;
        }
    }

    private static final List<Mount> BODY_MOUNTS = List.of(
            new Mount(Point.LEFT, Set.of(Category.UPGRADE), true),
            new Mount(Point.TOP, Set.of(Category.CARGO, Category.RACK, Category.ARMOR, Category.SPECIAL), true),
            new Mount(Point.RIGHT, Set.of(Category.UPGRADE), true),
            new Mount(Point.PORT, Set.of(Category.WEAPON), true),
            new Mount(Point.STARBOARD, Set.of(Category.WEAPON), true),
            new Mount(Point.CENTER, Set.of(Category.WEAPON), true));

    private static final EquipmentLayout BONE_GUARDIAN = new EquipmentLayout(List.of(
            new Segment(HEAD, List.of(new Mount(Point.SADDLE, Set.of(Category.SADDLE), false),
                    new Mount(Point.LEFT, Set.of(Category.UPGRADE), true))),
            new Segment(0, List.of(new Mount(Point.LEFT, Set.of(Category.UPGRADE), true)))));

    public static EquipmentLayout boneGuardian() {
        return BONE_GUARDIAN;
    }

    public static EquipmentLayout standardFoom(int segmentCount) {
        List<Segment> segments = new ArrayList<>(segmentCount + 1);
        segments.add(new Segment(HEAD, List.of(new Mount(Point.SADDLE, Set.of(Category.SADDLE), false))));
        for (int segment = 0; segment < segmentCount; segment++) {
            segments.add(new Segment(segment, BODY_MOUNTS));
        }
        return new EquipmentLayout(segments);
    }

    public Segment segment(int id) {
        for (Segment segment : segments) {
            if (segment.id == id) {
                return segment;
            }
        }
        return null;
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeCollection(segments, (segmentBuffer, segment) -> {
            segmentBuffer.writeVarInt(segment.id);
            segmentBuffer.writeCollection(segment.mounts, (mountBuffer, mount) -> {
                mountBuffer.writeEnum(mount.point);
                EnumSet<Category> categories = EnumSet.noneOf(Category.class);
                categories.addAll(mount.accepts);
                mountBuffer.writeEnumSet(categories, Category.class);
                mountBuffer.writeBoolean(mount.editable);
            });
        });
    }

    public static EquipmentLayout read(FriendlyByteBuf buffer) {
        return new EquipmentLayout(buffer.readList(segmentBuffer -> new Segment(segmentBuffer.readVarInt(),
                segmentBuffer.readList(mountBuffer -> new Mount(mountBuffer.readEnum(Point.class),
                        mountBuffer.readEnumSet(Category.class), mountBuffer.readBoolean())))));
    }
}
