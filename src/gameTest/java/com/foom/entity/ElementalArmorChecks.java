package com.foom.entity;

import com.foom.Foom;
import com.foom.crystal.CrystalRegistry;
import com.foom.economy.FoomEconomy;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder(Foom.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ElementalArmorChecks {
    private static final String TEMPLATE = "caterpillar_check";
    private static final String BATCH = "elemental_armor";

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void elementalRecipesConsumeEachIngredientAtVanillaTable(GameTestHelper helper) {
        var player = survivalPlayer(helper);
        var relative = new BlockPos(4, 1, 4);
        helper.setBlock(relative, Blocks.CRAFTING_TABLE);
        var menu = new CraftingMenu(1, player.getInventory(),
                ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(relative)));
        player.containerMenu = menu;
        var iron = Items.IRON_INGOT;
        var crystal = FoomEconomy.FOOM_CRYSTAL.get();
        var ether = CrystalRegistry.ETHER_CRYSTAL.get();
        var fire = CrystalRegistry.FIRE_CRYSTAL.get();
        var etherCore = CrystalRegistry.ETHER_CORE.get();
        var fireCore = CrystalRegistry.FIRE_CORE.get();
        var water = CrystalRegistry.WATER_CRYSTAL.get();
        var waterCore = CrystalRegistry.WATER_CORE.get();
        craft(helper, menu, player, etherCore,
                null, ether, null, ether, iron, ether, null, null, null);
        craft(helper, menu, player, fireCore,
                null, fire, null, fire, iron, fire, null, null, null);
        craft(helper, menu, player, FoomEconomy.ETHER_BOOTS.get(),
                iron, etherCore, iron, null, crystal, null, null, etherCore, null);
        craft(helper, menu, player, FoomEconomy.FIRE_ARMOR.get(),
                iron, fireCore, iron, fireCore, crystal, fireCore, null, Items.EMERALD, null);
        craft(helper, menu, player, waterCore,
                null, water, null, water, iron, water, null, null, null);
        craft(helper, menu, player, FoomEconomy.WATER_HELMET.get(),
                iron, Items.EMERALD, iron, waterCore, null, waterCore, null, null, null);
        reject(helper, menu, iron, ether, iron, null, crystal, null, null, Items.EMERALD, null);
        reject(helper, menu, iron, fire, iron, iron, crystal, iron, null, Items.EMERALD, null);
        reject(helper, menu, null, ether, null, ether, iron, fire, null, null, null);
        reject(helper, menu, iron, etherCore, iron, null, crystal, null, null, null, null);
        reject(helper, menu, iron, fireCore, iron, fireCore, crystal, null, null, Items.EMERALD, null);
        reject(helper, menu, iron, Items.EMERALD, iron, water, null, water, null, null, null);

        var level = helper.getLevel();
        CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), false, level.registryAccess());
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(ResourceLocation.parse("foom:foom"));
        var items = tab.getDisplayItems().stream().map(ItemStack::getItem).toList();
        helper.assertTrue(items.contains(ether) && items.indexOf(etherCore) == items.indexOf(ether) + 1
                && items.contains(fire) && items.indexOf(fireCore) == items.indexOf(fire) + 1
                && new ItemStack(etherCore).getMaxStackSize() == 64 && new ItemStack(fireCore).getMaxStackSize() == 64,
                "Each core must stack to 64 and follow its crystal in the FOOM tab");
        fill(menu, 1, new Item[9]);
        disconnect(player);
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 130)
    public static void waterHelmetUsesFractionalArmorAndPreservesPotionEffects(GameTestHelper helper) {
        var player = survivalPlayer(helper);
        var level = helper.getLevel();
        helper.onEachTick(player::doTick);
        equip(helper, player, savedGear(helper, "foom:water_helmet"), EquipmentSlot.HEAD);
        helper.runAfterDelay(65, () -> {
            helper.assertTrue(player.hasEffect(MobEffects.NIGHT_VISION) && player.hasEffect(MobEffects.WATER_BREATHING),
                    "Helmet did not grant both effects or keep them active");
            helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.ARMOR) - 2.5) < 1e-6,
                    "Helmet must provide exactly 2.5 armor points");
            float health = player.getHealth();
            var hit = level.damageSources().mobAttack(EntityType.ZOMBIE.create(level));
            float expected = CombatRules.getDamageAfterAbsorb(player, 4, hit, 2.5F, 0);
            helper.assertTrue(player.hurt(hit, 4) && Math.abs(health - player.getHealth() - expected) < 1e-5,
                    "Helmet combat damage: expected " + expected + ", got " + (health - player.getHealth()));
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        });
        helper.runAfterDelay(68, () -> {
            helper.assertTrue(!player.hasEffect(MobEffects.NIGHT_VISION) && !player.hasEffect(MobEffects.WATER_BREATHING)
                    && player.getAttributeValue(Attributes.ARMOR) == 0,
                    "Removing the helmet must promptly clear both granted effects and its armor");
            player.setItemSlot(EquipmentSlot.HEAD, savedGear(helper, "foom:water_helmet"));
        });
        helper.runAfterDelay(72, () -> {
            helper.assertTrue(player.hasEffect(MobEffects.WATER_BREATHING), "Re-equipped helmet must restore breathing");
            player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 160));
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        });
        helper.runAfterDelay(75, () -> {
            var breathing = player.getEffect(MobEffects.WATER_BREATHING);
            helper.assertTrue(breathing != null && breathing.getDuration() > 145,
                    "Removing the helmet must preserve an independent potion");
            disconnect(player);
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 130)
    public static void playerGearWorksWithoutFoomAndUsesFractionalArmor(GameTestHelper helper) {
        var player = survivalPlayer(helper);
        var level = helper.getLevel();
        helper.onEachTick(player::doTick);
        equip(helper, player, savedGear(helper, "foom:ether_boots"), EquipmentSlot.FEET);
        equip(helper, player, savedGear(helper, "foom:fire_armor"), EquipmentSlot.CHEST);
        helper.runAfterDelay(65, () -> {
            var damage = level.damageSources();
            float health = player.getHealth();
            helper.assertTrue(player.getVehicle() == null && player.hasEffect(MobEffects.SLOW_FALLING)
                    && player.getEffect(MobEffects.MOVEMENT_SPEED).getAmplifier() == 0
                    && player.hasEffect(MobEffects.FIRE_RESISTANCE), "Elemental equipment did not work on foot");
            helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.ARMOR) - 7.2) < 1e-6,
                    "Chestplate must provide exactly 7.2 armor points");
            helper.assertTrue(!player.hurt(damage.lava(), 4) && !player.hurt(damage.inFire(), 4)
                    && !player.causeFallDamage(9, 1, damage.fall()) && player.getHealth() == health,
                    "The wearer's approved fire or fall protection did not work");
            var hit = damage.mobAttack(EntityType.ZOMBIE.create(level));
            float expected = CombatRules.getDamageAfterAbsorb(player, 4, hit, 7.2F, 0);
            helper.assertTrue(player.hurt(hit, 4) && Math.abs(health - player.getHealth() - expected) < 1e-5,
                    "Combat did not use fractional armor: expected damage " + expected + ", got " + (health - player.getHealth()));
            player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        });
        helper.runAfterDelay(68, () -> {
            helper.assertTrue(!player.hasEffect(MobEffects.SLOW_FALLING) && !player.hasEffect(MobEffects.MOVEMENT_SPEED)
                    && !player.hasEffect(MobEffects.FIRE_RESISTANCE) && player.getAttributeValue(Attributes.ARMOR) == 0,
                    "A removed item retained its effects or armor modifier");
            player.invulnerableTime = 0;
            helper.assertTrue(player.hurt(level.damageSources().lava(), 4), "Lava still had no effect after armor removal");
            disconnect(player);
            helper.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void elementalGearPreservesExternalEffectsAndOldMountedItems(GameTestHelper helper) {
        var player = survivalPlayer(helper);
        helper.onEachTick(player::doTick);
        var boots = FoomEconomy.ETHER_BOOTS.get();
        var armor = FoomEconomy.FIRE_ARMOR.get();
        var side = new Address(0, Point.LEFT);
        var top = new Address(0, Point.TOP);
        var foom = Foom.CATERPILLAR.get().create(helper.getLevel());
        foom.tame(player);
        var equipment = foom.equipment();
        helper.assertTrue(!equipment.canInstall(side, new ItemStack(boots)) && !equipment.canInstall(top, new ItemStack(armor)),
                "Player armor could still be newly installed as a foom module");
        var oldSave = new CompoundTag();
        var entries = new ListTag();
        entries.add(oldSlot(helper, side, new ItemStack(boots)));
        entries.add(oldSlot(helper, top, new ItemStack(armor)));
        oldSave.put("MountedEquipment", entries);
        equipment.loadExtra(oldSave);
        helper.assertTrue(!foom.fireImmune() && equipment.visualItem(top) == null
                && equipment.remove(player, side).is(boots) && equipment.remove(player, top).is(armor)
                && equipment.remove(player, top).isEmpty(), "Legacy equipment became active, duplicated or could not be recovered");

        equip(helper, player, new ItemStack(boots), EquipmentSlot.FEET);
        equip(helper, player, new ItemStack(armor), EquipmentSlot.CHEST);
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(player.hasEffect(MobEffects.MOVEMENT_SPEED) && player.hasEffect(MobEffects.FIRE_RESISTANCE),
                    "Expected the gear's effects before adding independent potions");
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 160, 1));
            player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 160));
            player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        });
        helper.runAfterDelay(12, () -> {
            var speed = player.getEffect(MobEffects.MOVEMENT_SPEED);
            var fire = player.getEffect(MobEffects.FIRE_RESISTANCE);
            helper.assertTrue(speed != null && speed.getAmplifier() == 1 && speed.getDuration() > 130
                    && fire != null && fire.getDuration() > 130 && !player.hasEffect(MobEffects.SLOW_FALLING),
                    "Removing armor also removed or altered an independent potion effect");
            disconnect(player);
            helper.succeed();
        });
    }

    private static CompoundTag oldSlot(GameTestHelper helper, Address address, ItemStack stack) {
        var entry = new CompoundTag();
        entry.putInt("Segment", address.segment());
        entry.putString("Mount", address.point().id());
        entry.put("Item", stack.save(helper.getLevel().registryAccess()));
        return entry;
    }

    private static ItemStack savedGear(GameTestHelper helper, String id) {
        var saved = new CompoundTag();
        saved.putString("id", id);
        saved.putInt("count", 1);
        return ItemStack.parseOptional(helper.getLevel().registryAccess(), saved);
    }

    private static void equip(GameTestHelper helper, ServerPlayer player, ItemStack held, EquipmentSlot slot) {
        var item = held.getItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var result = held.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(result.getResult().consumesAction() && player.getItemBySlot(slot).is(item),
                "Normal right-click did not equip " + item + " in " + slot);
        player.setItemInHand(InteractionHand.MAIN_HAND, result.getObject());
    }

    private static void craft(GameTestHelper helper, CraftingMenu menu, ServerPlayer player, Item result, Item... pattern) {
        fill(menu, 2, pattern);
        helper.assertTrue(menu.getSlot(0).getItem().is(result), "Vanilla crafting table did not match " + result);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        helper.assertTrue(menu.getCarried().is(result) && menu.getCarried().getCount() == 1, "The crafting result was not taken");
        for (int i = 0; i < pattern.length; i++) {
            var remaining = menu.getSlot(i + 1).getItem();
            helper.assertTrue(pattern[i] == null ? remaining.isEmpty() : remaining.is(pattern[i]) && remaining.getCount() == 1,
                    "Craft did not consume exactly one ingredient in slot " + i);
        }
        menu.setCarried(ItemStack.EMPTY);
    }

    private static void reject(GameTestHelper helper, CraftingMenu menu, Item... pattern) {
        fill(menu, 1, pattern);
        helper.assertTrue(menu.getSlot(0).getItem().isEmpty(), "Obsolete or incomplete recipe still matched");
    }

    private static void fill(CraftingMenu menu, int count, Item... pattern) {
        for (int i = 0; i < pattern.length; i++) {
            menu.getSlot(i + 1).set(pattern[i] == null ? ItemStack.EMPTY : new ItemStack(pattern[i], count));
        }
    }

    private static ServerPlayer survivalPlayer(GameTestHelper helper) {
        var level = helper.getLevel();
        var profile = new GameProfile(UUID.randomUUID(), "elemental-test");
        var cookie = CommonListenerCookie.createInitial(profile, false);
        var player = new ServerPlayer(level.getServer(), level, profile, cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        NetworkRegistry.configureMockConnection(connection);
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 1, 3))));
        return player;
    }

    private static void disconnect(ServerPlayer player) {
        player.getServer().getPlayerList().remove(player);
    }
}
