package com.foom.caravan;

import com.foom.Foom;
import com.foom.caravan.CaravanData.Caravan;
import com.foom.caravan.CaravanData.Phase;
import com.foom.caravan.CaravanData.Role;
import com.foom.entity.CaravanMountFixture;
import com.foom.entity.Caterpillar;
import com.foom.economy.TradeCatalog;
import com.foom.economy.FoomEconomy;
import com.foom.economy.TradePurchase;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.road.CaravanRoadFixture;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom_roads")
@PrefixGameTestTemplate(false)
public final class CaravanChecks {
    @GameTest(template = "caterpillar_check", timeoutTicks = 300)
    public static void npcMovesSegmentedGroupArrivesAndChoosesNextRoad(GameTestHelper helper) {
        var level = helper.getLevel();
        var trip = CaravanRoadFixture.runway(level, helper.absolutePos(new BlockPos(4, 0, 4)).atY(24), true);
        var newlyForced = forceRoadChunks(helper, trip);
        helper.runAfterDelay(12, () -> verifyPhysicalTrip(helper, trip, newlyForced));
    }

    private static List<ChunkPos> forceRoadChunks(GameTestHelper helper, CaravanRoadFixture.Trip trip) {
        var level = helper.getLevel();
        var chunks = new HashSet<ChunkPos>();
        for (BlockPos point : trip.road().points()) {
            for (int dx : new int[]{-3, 3}) {
                for (int dz : new int[]{-3, 3}) chunks.add(new ChunkPos(point.offset(dx, 0, dz)));
            }
        }
        var newlyForced = new ArrayList<ChunkPos>();
        for (ChunkPos chunk : chunks) if (level.setChunkForced(chunk.x, chunk.z, true)) newlyForced.add(chunk);
        return newlyForced;
    }

    private static void verifyPhysicalTrip(GameTestHelper helper, CaravanRoadFixture.Trip trip, List<ChunkPos> newlyForced) {
        var level = helper.getLevel();
        var data = CaravanData.get(level);
        var caravan = newTrip(helper, trip);
        helper.assertTrue(CaravanEntities.create(level, data, caravan, trip.road(), true, false), "Caravan could not spawn");
        var leader = (Caterpillar) level.getEntity(caravan.members.get(Role.LEADER).id);
        var follower = (Caterpillar) level.getEntity(caravan.members.get(Role.CARGO).id);
        CaravanMountFixture.standardize(leader);
        CaravanMountFixture.standardize(follower);
        double initialHead = leader.getX();
        double initialFollower = follower.getX();
        var arrivals = new AtomicInteger();
        Consumer<CaravanArrivalEvent> listener = event -> {
            if (event.caravan().equals(caravan.id) && event.settlement().equals(trip.to()) && !event.abstracted()) {
                arrivals.incrementAndGet();
            }
        };
        NeoForge.EVENT_BUS.addListener(listener);
        helper.succeedWhen(() -> {
            helper.assertTrue(caravan.phase == Phase.RESTING, "Caravan has not arrived, step=" + caravan.step
                    + ", phase=" + caravan.phase + ", head=" + leader.position() + ", cargo=" + follower.position());
            NeoForge.EVENT_BUS.unregister(listener);
            helper.assertTrue(arrivals.get() == 1, "Expected one physical arrival, found " + arrivals.get()
                    + ", abstracted=" + caravan.abstracted);
            helper.assertTrue(leader.getControllingPassenger() instanceof CaravanTrader && leader.isSaddled()
                    && leader.getX() - initialHead > 10 && follower.getX() - initialFollower > 8,
                    "Rider or formation failed to move");
            helper.assertTrue(leader.getSegmentCount() == 3 && leader.getParts()[2].distanceTo(leader) > 2.0
                            && leader.getParts()[2].getX() - initialHead > 7,
                    "The moving foom failed to trail its segments");
            var rider = (CaravanTrader) leader.getControllingPassenger();
            var previous = rider.stock.save(level.registryAccess());
            helper.assertTrue(!previous.isEmpty() && caravan.restockAt > level.getGameTime(),
                    "No original stock or restock delay on arrival");
            CaravanTravel.tick(level, data, trip.roads(), caravan, caravan.restockAt - 1);
            helper.assertTrue(previous.equals(rider.stock.save(level.registryAccess())),
                    "The assortment changed before the scheduled restock");
            long restock = ((caravan.restockAt + 19) / 20) * 20;
            CaravanTravel.tick(level, data, trip.roads(), caravan, restock);
            helper.assertTrue(caravan.restockAt == 0 && !previous.equals(rider.stock.save(level.registryAccess())),
                    "The trader did not restock after arrival");
            CaravanTravel.tick(level, data, trip.roads(), caravan, caravan.nextAction);
            helper.assertTrue(caravan.phase == Phase.TRAVELLING && caravan.origin.equals(trip.to())
                    && caravan.destination.equals(trip.onward()), "Caravan did not depart on the onward road");
            CaravanEntities.retire(level, data, caravan);
            for (ChunkPos chunk : newlyForced) level.setChunkForced(chunk.x, chunk.z, false);
        });
    }

    @GameTest(template = "caterpillar_check")
    public static void unloadRestoresEquipmentOnceAndKeepsDeadMemberGone(GameTestHelper helper) {
        var level = helper.getLevel();
        var trip = CaravanRoadFixture.runway(level, helper.absolutePos(new BlockPos(4, 0, 4)).atY(35), false);
        var forced = forceRoadChunks(helper, trip);
        helper.runAfterDelay(12, () -> verifyUnload(helper, trip, forced));
    }

    private static void verifyUnload(GameTestHelper helper, CaravanRoadFixture.Trip trip, List<ChunkPos> forced) {
        var level = helper.getLevel();
        var data = CaravanData.get(level);
        var caravan = newTrip(helper, trip);
        helper.assertTrue(CaravanEntities.create(level, data, caravan, trip.road(), true, true), "Guarded caravan could not spawn");
        UUID leadId = caravan.members.get(Role.LEADER).id;
        UUID cargoId = caravan.members.get(Role.CARGO).id;
        UUID traderId = caravan.members.get(Role.TRADER).id;
        UUID guardId = caravan.members.get(Role.GUARD).id;
        var leader = (Caterpillar) level.getEntity(leadId);
        var stale = leader.saveWithoutId(new CompoundTag());
        stale.putString("id", EntityType.getKey(leader.getType()).toString());
        stale.remove("Passengers");
        var cargo = (Caterpillar) level.getEntity(cargoId);
        var guard = level.getEntity(guardId);
        var trader = (CaravanTrader) level.getEntity(traderId);
        trader.restock(level, TradeCatalog.caravanSettings(level.getServer()));
        var inventory = helper.makeMockPlayer(GameType.SURVIVAL).getInventory();
        for (int slot = 0; slot < 10; slot++) inventory.setItem(slot, new ItemStack(FoomEconomy.FOOM_COIN.get(), 64));
        helper.assertTrue(trader.stock.buy(inventory, trader.stock.offers().iterator().next().id())
                == TradePurchase.Result.SUCCESS, "Caravan purchase failed");
        var assortment = trader.stock.save(level.registryAccess());
        guard.kill();
        cargo.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        helper.assertTrue(CaravanEntities.park(level, data, caravan), "The chunk-unloaded cargo could not be parked");
        helper.assertTrue(caravan.abstracted && !caravan.members.containsKey(Role.GUARD), "A dead guard remained in the roster");
        var lookup = level.registryAccess();
        var persisted = CaravanData.load(data.save(new CompoundTag(), lookup), lookup).caravans.get(caravan.id);
        helper.assertTrue(persisted.abstracted && persisted.step == caravan.step && persisted.members.size() == 3
                && persisted.members.get(Role.CARGO).parked != null, "Caravan state did not round-trip");
        var remote = CaravanRoadFixture.remoteCopy(level, trip, 2048);
        int parkedStep = caravan.step;
        var unloaded = caravan.point(caravan.road(remote), parkedStep);
        companionChunkUnloaded(helper, unloaded);
        CaravanTravel.tick(level, data, remote, caravan, level.getGameTime());
        helper.assertTrue(caravan.abstracted && caravan.step == parkedStep + 5, "Abstract caravan did not progress");
        companionChunkUnloaded(helper, unloaded);
        caravan.step = parkedStep;
        var duplicate = EntityType.create(stale, level).orElseThrow();
        helper.assertTrue(!level.addFreshEntity(duplicate), "A stale copy was accepted while the caravan was abstracted");
        helper.assertTrue(CaravanEntities.materialize(level, data, caravan, trip.road()), "Caravan did not materialize");
        var restoredLead = (Caterpillar) level.getEntity(leadId);
        var restoredCargo = (Caterpillar) level.getEntity(cargoId);
        helper.assertTrue(restoredLead != leader && restoredCargo != cargo && restoredLead.isSaddled()
                && restoredLead.getControllingPassenger().getUUID().equals(traderId), "Rider or saddle was lost");
        helper.assertTrue(assortment.equals(((CaravanTrader) restoredLead.getControllingPassenger())
                .stock.save(level.registryAccess())), "Materializing the caravan changed its stock");
        helper.assertTrue(restoredCargo.equipment().display(new Address(restoredCargo.getSegmentCount() - 1, Point.TOP))
                .is(Foom.CARGO_MODULE.get()), "The original cargo module was not restored");
        helper.assertTrue(!CaravanEntities.materialize(level, data, caravan, trip.road())
                && (level.getEntity(guardId) == null || !level.getEntity(guardId).isAlive()), "Members were duplicated or revived");
        CaravanEntities.retire(level, data, caravan);
        for (ChunkPos chunk : forced) level.setChunkForced(chunk.x, chunk.z, false);
        helper.succeed();
    }

    @GameTest(template = "elemental_turret_range", batch = "caravan_raids", timeoutTicks = 160)
    public static void mountedBanditsAttackLoadedCaravansAndRecordTheRaid(GameTestHelper helper) {
        var level = helper.getLevel();
        var trip = CaravanRoadFixture.runway(level, helper.absolutePos(new BlockPos(5, 0, 8)).atY(49), false);
        var forced = forceRoadChunks(helper, trip);
        helper.runAfterDelay(12, () -> verifyAttack(helper, trip, forced));
    }

    private static void verifyAttack(GameTestHelper helper, CaravanRoadFixture.Trip trip, List<ChunkPos> forced) {
        var level = helper.getLevel();
        var caravan = newTrip(helper, trip);
        var data = CaravanData.get(level);
        helper.assertTrue(CaravanEntities.create(level, data, caravan, trip.road(), true, false), "Caravan failed to form");
        var leader = (Caterpillar) level.getEntity(caravan.members.get(Role.LEADER).id);
        var bandit = CaravanMountFixture.bandit(level, leader.blockPosition().south(3));
        helper.assertTrue(bandit != null, "Bandit failed to mount near the caravan");
        CaravanMountFixture.acquireCaravan(level, bandit);
        var mount = (Caterpillar) bandit.getVehicle();
        var target = bandit.getTarget();
        helper.assertTrue(target != null && CaravanTravel.isCaravanMember(target)
                && CaravanMountFixture.canFireAt(mount, target), "Bandit did not arm against a loaded caravan member");
        helper.assertTrue(target.hurt(mount.damageSources().mobAttack(mount), 4), "Mounted attack did no damage");
        helper.assertTrue(caravan.lastAttacker != null && caravan.lastAttackPosition != null,
                "Mounted damage was not registered as a caravan attack");
        var saved = CaravanData.load(data.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        helper.assertTrue(caravan.lastAttacker.equals(saved.caravans.get(caravan.id).lastAttacker),
                "Attack vanished from the saved caravan");
        bandit.kill();
        CaravanEntities.retire(level, data, caravan);
        for (ChunkPos chunk : forced) level.setChunkForced(chunk.x, chunk.z, false);
        helper.succeed();
    }

    private static Caravan newTrip(GameTestHelper helper, CaravanRoadFixture.Trip trip) {
        var caravan = new Caravan(UUID.randomUUID(), trip.from(), trip.to());
        caravan.expires = helper.getLevel().getGameTime() + 4000;
        caravan.waypointSince = helper.getLevel().getGameTime();
        return caravan;
    }

    private static void companionChunkUnloaded(GameTestHelper helper, BlockPos pos) {
        helper.assertTrue(helper.getLevel().getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null,
                "Abstract travel forced a chunk to load");
    }
}
