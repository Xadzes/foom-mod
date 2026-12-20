package com.foom.crystal;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

public final class CrystalNetworkData extends SavedData {
    private static final Factory<CrystalNetworkData> FACTORY =
            new Factory<>(CrystalNetworkData::new, CrystalNetworkData::load);

    public record Node(UUID id, int number, ResourceKey<Level> dimension, BlockPos village,
                       BlockPos beacon, String style, String name, long lastChecked) {
        public boolean activated() { return beacon != null; }

        public Node(UUID id, int number, ResourceKey<Level> dimension, BlockPos village,
                    BlockPos beacon, String style, long lastChecked) {
            this(id, number, dimension, village, beacon, style, randomName(id, number), lastChecked);
        }
    }

    private static final String[] RANDOM_NAMES = {
            "Станичное", "Вишневое", "Зазалазино", "Вонино", "Смехово", "Ротово", "Ленивцево",
            "Кристальное", "Златово", "Дубровино", "Хрустальное", "Бельково", "Лесное", "Травино",
            "Речное", "Горелково", "Солнечное", "Медовое", "Скворцово", "Ягодное",
            "Красный Яр", "Веселенькое", "Камброд", "Хитрый", "Счастье", "Павловка", "Свердловка",
            "Гарбузное", "Ольховка", "Марьино", "Зеленая Роща", "Разъезд", "Большая Вергунка", "Малая Вергунка"
    };

    private final Map<UUID, Node> nodes = new HashMap<>();
    private final Map<GlobalPos, UUID> beacons = new HashMap<>();
    private final Map<GlobalPos, Set<BlockPos>> stationChunks = new HashMap<>();
    private int nextNumber = 1;

    public static CrystalNetworkData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "foom_crystal_network");
    }

    public static UUID nodeId(ResourceKey<Level> dimension, BlockPos village) {
        String id = dimension.location() + ":" + village.getX() + ":" + village.getZ();
        return UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8));
    }

    public Node node(ResourceKey<Level> dimension, BlockPos village) {
        return nodes.get(nodeId(dimension, village));
    }

    public Node node(UUID id) {
        return nodes.get(id);
    }

    public java.util.List<Node> nodes() {
        return java.util.List.copyOf(nodes.values());
    }

    public int latestSettlementNumber() {
        return nextNumber - 1;
    }

    public void rename(UUID id, String name) {
        Node previous = nodes.get(id);
        if (previous == null) return;
        String cleaned = name == null ? "" : name.strip();
        if (cleaned.isEmpty()) cleaned = previous.name;
        if (cleaned.length() > 32) cleaned = cleaned.substring(0, 32);
        if (cleaned.equals(previous.name)) return;
        nodes.put(id, new Node(previous.id, previous.number, previous.dimension, previous.village,
                previous.beacon, previous.style, cleaned, previous.lastChecked));
        setDirty();
    }

    private static String randomName(UUID id, int number) {
        long hash = id.getMostSignificantBits() ^ id.getLeastSignificantBits() ^ (long) number * 31L;
        int index = (int) ((hash & 0x7fffffffL) % RANDOM_NAMES.length);
        return RANDOM_NAMES[index];
    }

    public Node station(ServerLevel level, BlockPos beacon) {
        return nodes.get(beacons.get(GlobalPos.of(level.dimension(), beacon)));
    }

    public Node nearestStation(ResourceKey<Level> dimension, Vec3 position, int radius) {
        BlockPos center = BlockPos.containing(position);
        Node nearest = null;
        double best = (double) radius * radius;
        for (int x = (center.getX() - radius) >> 4; x <= (center.getX() + radius) >> 4; x++) {
            for (int z = (center.getZ() - radius) >> 4; z <= (center.getZ() + radius) >> 4; z++) {
                var nearby = stationChunks.get(GlobalPos.of(dimension, new BlockPos(x, 0, z)));
                if (nearby == null) continue;
                for (BlockPos beacon : nearby) {
                    double distance = position.distanceToSqr(Vec3.atCenterOf(beacon));
                    if (distance > best) continue;
                    Node candidate = nodes.get(beacons.get(GlobalPos.of(dimension, beacon)));
                    if (nearest == null || distance < best || candidate.number() < nearest.number()) {
                        nearest = candidate;
                        best = distance;
                    }
                }
            }
        }
        return nearest;
    }

    public boolean nearStation(ServerLevel level, BlockPos pos) {
        for (int x = (pos.getX() - 7) >> 4; x <= (pos.getX() + 7) >> 4; x++) {
            for (int z = (pos.getZ() - 7) >> 4; z <= (pos.getZ() + 7) >> 4; z++) {
                var nearby = stationChunks.get(GlobalPos.of(level.dimension(), new BlockPos(x, 0, z)));
                if (nearby == null) continue;
                for (BlockPos beacon : nearby) {
                    if (Math.abs(beacon.getX() - pos.getX()) <= 7 && Math.abs(beacon.getZ() - pos.getZ()) <= 7
                            && Math.abs(beacon.getY() - pos.getY()) <= 7) return true;
                }
            }
        }
        return false;
    }

    private static GlobalPos stationChunk(ResourceKey<Level> dimension, BlockPos beacon) {
        return GlobalPos.of(dimension, new BlockPos(beacon.getX() >> 4, 0, beacon.getZ() >> 4));
    }

    private void indexBeacon(Node node) {
        beacons.put(GlobalPos.of(node.dimension, node.beacon), node.id);
        stationChunks.computeIfAbsent(stationChunk(node.dimension, node.beacon), key -> new HashSet<>()).add(node.beacon);
    }

    public Node detect(ServerLevel level, BlockPos village, String style) {
        UUID id = nodeId(level.dimension(), village);
        Node previous = nodes.get(id);
        Node node;
        if (previous == null) {
            int number = nextNumber++;
            node = new Node(id, number, level.dimension(), village, null, style,
                    randomName(id, number), level.getGameTime());
        } else {
            node = new Node(id, previous.number, previous.dimension, previous.village, previous.beacon, previous.style,
                    previous.name, level.getGameTime());
        }
        nodes.put(id, node);
        setDirty();
        return node;
    }

    public void activate(ServerLevel level, CrystalBeacon beacon) {
        Node node = node(level.dimension(), beacon.village());
        if (node == null) node = detect(level, beacon.village(), beacon.style());
        BlockPos pos = beacon.getBlockPos();
        if (node.beacon != null && !node.beacon.equals(pos)) return;
        Node active = new Node(node.id, node.number, node.dimension, node.village, pos, beacon.style(),
                node.name, level.getGameTime());
        nodes.put(node.id, active);
        indexBeacon(active);
        setDirty();
    }

    public void deactivate(ServerLevel level, BlockPos pos) {
        Node node = nodes.get(beacons.remove(GlobalPos.of(level.dimension(), pos)));
        if (node != null) {
            GlobalPos chunk = stationChunk(node.dimension, pos);
            var nearby = stationChunks.get(chunk);
            if (nearby != null && nearby.remove(pos) && nearby.isEmpty()) stationChunks.remove(chunk);
            nodes.put(node.id, new Node(node.id, node.number, node.dimension, node.village, null,
                    node.style, node.name, level.getGameTime()));
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Node node : nodes.values()) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Id", node.id);
            entry.putInt("Number", node.number);
            entry.putString("Dimension", node.dimension.location().toString());
            entry.putLong("Village", node.village.asLong());
            if (node.beacon != null) entry.putLong("Beacon", node.beacon.asLong());
            entry.putString("Style", node.style);
            entry.putString("Name", node.name);
            entry.putLong("LastChecked", node.lastChecked);
            list.add(entry);
        }
        tag.put("Nodes", list);
        tag.putInt("NextNumber", nextNumber);
        return tag;
    }

    public static CrystalNetworkData load(CompoundTag tag, HolderLookup.Provider registries) {
        CrystalNetworkData data = new CrystalNetworkData();
        data.nextNumber = Math.max(1, tag.getInt("NextNumber"));
        for (Tag value : tag.getList("Nodes", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) value;
            ResourceLocation dimension = ResourceLocation.tryParse(entry.getString("Dimension"));
            if (dimension == null || !entry.hasUUID("Id")) continue;
            UUID id = entry.getUUID("Id");
            int number = entry.getInt("Number");
            String name = entry.getString("Name");
            if (name.isEmpty()) name = randomName(id, number);
            Node node = new Node(id, number, ResourceKey.create(Registries.DIMENSION, dimension),
                    BlockPos.of(entry.getLong("Village")), entry.contains("Beacon") ? BlockPos.of(entry.getLong("Beacon")) : null,
                    entry.getString("Style"), name, entry.getLong("LastChecked"));
            data.nodes.put(node.id, node);
            data.nextNumber = Math.max(data.nextNumber, node.number + 1);
            if (node.beacon != null) data.indexBeacon(node);
        }
        return data;
    }
}
