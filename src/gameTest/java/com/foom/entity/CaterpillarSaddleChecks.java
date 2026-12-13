package com.foom.entity;

import com.foom.Foom;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("foom_equipment")
@PrefixGameTestTemplate(false)
public final class CaterpillarSaddleChecks {
    @GameTest(template = "caterpillar_check")
    public static void fullSurvivalInventoryDropsOneSaddle(GameTestHelper helper) {
        assertSaddleDropped(helper, GameType.SURVIVAL);
    }

    @GameTest(template = "caterpillar_check")
    public static void fullCreativeInventoryDropsOneSaddle(GameTestHelper helper) {
        assertSaddleDropped(helper, GameType.CREATIVE);
    }

    @GameTest(template = "caterpillar_check")
    public static void canceledDropKeepsSaddleEquipped(GameTestHelper helper) {
        Caterpillar mob = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        Player owner = prepareOwner(helper, mob, GameType.CREATIVE);
        ItemStack saddle = mob.getSaddle().copy();
        Consumer<EntityJoinLevelEvent> cancelDrop = event -> {
            if (event.getLevel() == helper.getLevel() && event.getEntity() instanceof ItemEntity drop
                    && ItemStack.matches(drop.getItem(), saddle)) {
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(cancelDrop);
        try {
            helper.assertTrue(mob.interact(owner, InteractionHand.OFF_HAND).consumesAction(),
                    "Owner could not attempt to remove the saddle");
            helper.assertTrue(mob.isSaddled() && ItemStack.matches(mob.getSaddle(), saddle),
                    "The saddle was not restored after the drop was canceled");
            helper.assertTrue(nearbySaddles(helper, owner).isEmpty(), "A canceled saddle drop appeared in the world");
        } finally {
            NeoForge.EVENT_BUS.unregister(cancelDrop);
        }
        helper.succeed();
    }

    private static void assertSaddleDropped(GameTestHelper helper, GameType gameType) {
        Caterpillar mob = helper.spawn(Foom.CATERPILLAR.get(), 4, 1, 4);
        Player owner = prepareOwner(helper, mob, gameType);
        ItemStack saddle = mob.getSaddle().copy();
        helper.assertTrue(mob.interact(owner, InteractionHand.OFF_HAND).consumesAction() && !mob.isSaddled(),
                "Owner could not remove the saddle");
        helper.assertTrue(!mob.interact(owner, InteractionHand.OFF_HAND).consumesAction(),
                "A second removal was accepted");
        List<ItemEntity> drops = nearbySaddles(helper, owner);
        helper.assertTrue(drops.size() == 1 && ItemStack.matches(drops.getFirst().getItem(), saddle),
                "A full inventory should drop exactly one saddle with its original item data");
        helper.succeed();
    }

    private static Player prepareOwner(GameTestHelper helper, Caterpillar mob, GameType gameType) {
        Player owner = helper.makeMockPlayer(gameType);
        owner.setPos(mob.position().add(0, 0, 2));
        mob.tame(owner);
        ItemStack saddle = new ItemStack(Items.SADDLE);
        saddle.set(DataComponents.CUSTOM_NAME, Component.literal("Full inventory test saddle"));
        owner.setItemInHand(InteractionHand.MAIN_HAND, saddle);
        helper.assertTrue(mob.interact(owner, InteractionHand.MAIN_HAND).consumesAction() && mob.isSaddled(),
                "Could not equip the test saddle");
        for (int slot = 0; slot < owner.getInventory().items.size(); slot++) {
            owner.getInventory().setItem(slot, new ItemStack(Items.STONE, 64));
        }
        helper.assertTrue(owner.getInventory().getFreeSlot() == -1, "Test inventory is not full");
        owner.setShiftKeyDown(true);
        return owner;
    }

    private static List<ItemEntity> nearbySaddles(GameTestHelper helper, Player owner) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, owner.getBoundingBox().inflate(1),
                entity -> entity.getItem().is(Items.SADDLE));
    }
}
