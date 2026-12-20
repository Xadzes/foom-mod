package com.foom.entity;

import com.foom.Foom;
import com.foom.caravan.CaravanTravel;
import com.foom.crystal.CrystalRegistry;
import com.foom.economy.FoomEconomy;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.equipment.TurretWeapon;
import com.foom.road.RoadNetwork;
import com.foom.road.RoadTerrain;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class BanditRaids {
    private static final String MOUNT = "FoomBanditMount";

    record Patrol(UUID mount, BlockPos camp, long expires) {}

    private static final class Population extends SavedData {
        private static final Factory<Population> FACTORY = new Factory<>(Population::new, Population::load);
        final LinkedHashMap<UUID, Patrol> patrols = new LinkedHashMap<>();
        String spawnStatus = "ожидание первой попытки";

        static Population get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(FACTORY, "foom_bandits");
        }

        static Population load(CompoundTag tag, HolderLookup.Provider registries) {
            var data = new Population();
            for (Tag item : tag.getList("Patrols", Tag.TAG_COMPOUND)) {
                var entry = (CompoundTag) item;
                if (entry.hasUUID("Rider") && entry.hasUUID("Mount")) {
                    data.patrols.put(entry.getUUID("Rider"), new Patrol(entry.getUUID("Mount"),
                            BlockPos.of(entry.getLong("Camp")), entry.getLong("Expires")));
                }
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            var entries = new ListTag();
            patrols.forEach((rider, patrol) -> {
                var entry = new CompoundTag();
                entry.putUUID("Rider", rider);
                entry.putUUID("Mount", patrol.mount());
                entry.putLong("Camp", patrol.camp().asLong());
                entry.putLong("Expires", patrol.expires());
                entries.add(entry);
            });
            tag.put("Patrols", entries);
            return tag;
        }
    }

    public static boolean isBandit(Entity entity) {
        return entity instanceof BanditRider || entity instanceof Caterpillar && entity.getPersistentData().getBoolean(MOUNT);
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(Level.OVERWORLD)
                || level.getGameTime() % BanditConfig.INTERVAL.get() != 0) return;
        var data = Population.get(level);
        int limit = level.getDifficulty() == Difficulty.PEACEFUL ? 0 : BanditConfig.LIMIT.get();
        var iterator = data.patrols.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Patrol patrol = entry.getValue();
            if (patrol.expires() > level.getGameTime() && data.patrols.size() <= limit) continue;
            iterator.remove();
            data.setDirty();
            discard(level.getEntity(entry.getKey()));
            discard(level.getEntity(patrol.mount()));
        }
        if (limit == 0) data.spawnStatus = "мирная сложность или нулевой лимит";
        else if (data.patrols.size() >= limit) data.spawnStatus = "достигнут лимит";
        else if (!level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || !level.getServer().isSpawningMonsters()) data.spawnStatus = "появление мобов отключено";
        else if (level.random.nextInt(100) >= BanditConfig.CHANCE.get()) data.spawnStatus = "проверка вероятности";
        else data.spawnStatus = spawnPatrol(level, data, limit);
    }

    public static String diagnostics(ServerLevel level) {
        var data = Population.get(level);
        long loaded = data.patrols.keySet().stream().filter(id -> level.getEntity(id) instanceof BanditRider rider
                && rider.isAlive()).count();
        return "Разбойники в мире: " + loaded + ", патрулей в учёте: " + data.patrols.size()
                + ", лимит: " + BanditConfig.LIMIT.get() + ". Последняя попытка: " + data.spawnStatus;
    }

    private static String spawnPatrol(ServerLevel level, Population data, int limit) {
        var players = level.players().stream().filter(player -> player.isAlive() && !player.isSpectator() && !player.isCreative()).toList();
        if (players.isEmpty()) return "нет путешествующих игроков";
        var player = players.get(level.random.nextInt(players.size()));
        BlockPos focus = level.random.nextBoolean() ? CaravanTravel.ambushPosition(level) : null;
        if (focus == null || focus.distSqr(player.blockPosition()) > 112 * 112) focus = player.blockPosition();
        int spacing = BanditConfig.DENSITY_RADIUS.get();
        int tier = BanditConfig.chooseTier(level.random);
        if (tier < 0) return "веса уровней равны нулю";
        var roads = RoadNetwork.get(level);
        var candidates = roads.nearbyRoutePoints(focus, 18, 88).stream()
                .filter(point -> point.road().open()).toList();
        if (candidates.isEmpty()) return "рядом нет завершённых проходимых дорог";
        int first = level.random.nextInt(candidates.size());
        String status = "точки заняты ближайшими патрулями";
        for (int attempt = 0; attempt < Math.min(20, candidates.size()); attempt++) {
            BlockPos probe = candidates.get((first + attempt) % candidates.size()).position();
            if (data.patrols.values().stream().anyMatch(patrol -> patrol.camp().distSqr(probe) < spacing * spacing)) continue;
            status = "точки в неактивных чанках, у деревни, рядом с игроком или перекрыты";
            BlockPos site = site(level, roads, probe);
            if (site == null || !RoadTerrain.passable(level, site)) continue;
            status = "нет места для всадника или создание отклонено";
            if (spawn(level, site, tier, null) == null) continue;
            if (tier == 2 && data.patrols.size() < limit && level.random.nextInt(100) < BanditConfig.ACCOMPANIMENT.get()) {
                BlockPos escort = site(level, roads, site.offset(5, 0, 0));
                if (escort != null) spawn(level, escort, 0, null);
            }
            return "патруль появился";
        }
        return status;
    }

    private static BlockPos site(ServerLevel level, RoadNetwork roads, BlockPos probe) {
        if (!level.isPositionEntityTicking(probe)) return null;
        int y = RoadTerrain.roadHeight(level, probe);
        if (y < level.getMinBuildHeight()) return null;
        BlockPos site = probe.atY(y);
        if (level.isVillage(site) || !roads.nearbySettlements(site, BanditConfig.SETTLEMENT_RADIUS.get()).isEmpty()
                || level.getNearestPlayer(site.getX() + 0.5, site.getY(), site.getZ() + 0.5, 18, false) != null) return null;
        return site;
    }

    static BanditRider spawn(ServerLevel level, BlockPos site, int tier, TurretWeapon preferred) {
        var rider = Foom.BANDIT_RIDER.get().create(level);
        var mount = Foom.CATERPILLAR.get().create(level);
        if (rider == null || mount == null) return null;
        Vec3 pos = Vec3.atBottomCenterOf(site);
        float yaw = level.random.nextFloat() * 360;
        mount.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        rider.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        if (!CaravanFooms.equip(level, mount, rider.getUUID(), true, false)) return null;
        var settings = BanditConfig.TIERS[tier];
        var random = level.random;
        var form = tier == 2
                ? (random.nextBoolean() ? CaterpillarGenome.Form.ARMORED : CaterpillarGenome.Form.BOMBARDIER)
                : CaterpillarGenome.Form.LAND;
        var mutation = tier > 0 ? CaterpillarGenome.randomMutation(form, random) : null;
        var primary = preferred == null ? BanditConfig.chooseWeapon(random) : preferred;
        var glow = switch (primary.element) {
            default -> CaterpillarMarkings.Color.PURPLE;
            case "fire", "earth", "lightning" -> CaterpillarMarkings.Color.AMBER;
            case "water", "ice" -> CaterpillarMarkings.Color.TURQUOISE;
        };
        mount.setGenome(new CaterpillarGenome(tier == 0 ? CaterpillarGenome.Body.NARROW : CaterpillarGenome.Body.LARGE,
                form, mutation, 0.90F + tier * 0.08F + random.nextFloat() * 0.08F, CaterpillarMarkings.Pattern.RINGS,
                glow, CaterpillarMarkings.Color.random(random)));
        mount.setAppearance(CaterpillarVariant.random(random), CaterpillarAppearance.randomTraits(random));
        int min = settings.minimumSegments().get();
        int segments = random.nextIntBetweenInclusive(min, Math.max(min, settings.maximumSegments().get()));
        mount.setSegmentCounts(segments, segments);
        mount.setHealth(mount.getMaxHealth());
        AABB box = mount.getBoundingBox().expandTowards(0, 2, 0).deflate(0.001);
        if (!level.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ)) || !level.noCollision(mount, box)) return null;
        var slots = new ArrayList<Address>();
        for (int i = 0; i < mount.getSegmentCount(); i++) slots.add(new Address(i, Point.TOP));
        int count = tier == 2 ? Math.max(2, settings.maximumTurrets().get())
                : random.nextIntBetweenInclusive(1, settings.maximumTurrets().get());
        int installed = 0;
        double range = TurretWeapon.CRYSTAL.range;
        for (int i = 0; i < count && !slots.isEmpty(); i++) {
            var weapon = i == 0 ? primary : BanditConfig.chooseWeapon(random);
            var address = slots.remove(random.nextInt(slots.size()));
            if (mount.equipment().equipTurret(address, item(weapon), settings.energy().get())) {
                range = Math.min(range, weapon.range);
                installed++;
            }
        }
        if (installed == 0) return null;
        if (random.nextInt(100) < settings.equipmentChance().get()) {
            var upgrade = random.nextBoolean() ? FoomEconomy.WATER_WALKERS.get() : FoomEconomy.LAVA_WALKERS.get();
            mount.equipment().install(new Address(random.nextInt(mount.getSegmentCount()), Point.RIGHT), new ItemStack(upgrade));
        }
        rider.initialize(site, tier, range);
        mount.getPersistentData().putBoolean(MOUNT, true);
        var data = Population.get(level);
        data.patrols.put(rider.getUUID(), new Patrol(mount.getUUID(), site, level.getGameTime() + BanditConfig.LIFETIME.get()));
        data.setDirty();
        if (level.addFreshEntity(mount) && level.addFreshEntity(rider) && rider.startRiding(mount)) return rider;
        data.patrols.remove(rider.getUUID());
        discard(rider);
        discard(mount);
        return null;
    }

    static ItemStack item(TurretWeapon weapon) {
        return switch (weapon) {
            case CRYSTAL -> Foom.CRYSTAL_TURRET.get().getDefaultInstance();
            case FIRE -> Foom.FIRE_TURRET.get().getDefaultInstance();
            case WATER -> Foom.WATER_TURRET.get().getDefaultInstance();
            case EARTH -> Foom.EARTH_TURRET.get().getDefaultInstance();
            default -> Foom.ARMAMENT.get(weapon).get().getDefaultInstance();
        };
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();
        if (!(event.getLevel() instanceof ServerLevel level) || !isBandit(entity)) return;
        UUID rider = entity instanceof BanditRider ? entity.getUUID() : ((Caterpillar) entity).getOwnerUUID();
        Patrol patrol = Population.get(level).patrols.get(rider);
        if (patrol == null || patrol.expires() <= level.getGameTime() || level.getDifficulty() == Difficulty.PEACEFUL
                || entity instanceof Caterpillar mount && !entity.getUUID().equals(patrol.mount())) {
            event.setCanceled(true);
            return;
        }
        if (entity instanceof Caterpillar mount) CaravanFooms.manage(mount);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (!(dead.level() instanceof ServerLevel level) || !isBandit(dead)) return;
        var data = Population.get(level);
        UUID riderId = dead instanceof BanditRider ? dead.getUUID() : ((Caterpillar) dead).getOwnerUUID();
        Patrol patrol = data.patrols.remove(riderId);
        if (patrol == null) return;
        data.setDirty();
        var rider = dead instanceof BanditRider bandit ? bandit : level.getEntity(riderId) instanceof BanditRider bandit ? bandit : null;
        var mount = dead instanceof Caterpillar foom ? foom : level.getEntity(patrol.mount()) instanceof Caterpillar foom ? foom : null;
        var settings = BanditConfig.TIERS[rider == null ? 0 : rider.tier()];
        boolean loot = level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT);
        if (mount != null) {
            mount.equipment().banditTrophy(dead, loot ? settings.trophyChance().get() : 0);
            mount.setSaddle(ItemStack.EMPTY);
        }
        if (loot) {
            dead.spawnAtLocation(new ItemStack(FoomEconomy.FOOM_COIN.get(),
                    level.random.nextIntBetweenInclusive(1, settings.reward().get())));
            dead.spawnAtLocation(level.random.nextBoolean() ? Foom.SMALL_MAGIC_CRYSTAL.get() : Items.IRON_INGOT);
            if (level.random.nextInt(4) == 0) {
                dead.spawnAtLocation(level.random.nextBoolean() ? FoomEconomy.TURRET_MOUNT.get() : CrystalRegistry.ETHER_CORE.get());
            }
        }
        if (rider != dead) discard(rider);
        if (mount != dead) discard(mount);
    }

    @SubscribeEvent
    public static void onTravel(EntityTravelToDimensionEvent event) {
        if (isBandit(event.getEntity())) event.setCanceled(true);
    }

    private static void discard(Entity entity) {
        if (entity != null) entity.discard();
    }

    private BanditRaids() {}
}
