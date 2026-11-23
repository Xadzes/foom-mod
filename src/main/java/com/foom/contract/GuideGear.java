package com.foom.contract;

import com.foom.Foom;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.ItemHandlerHelper;

public final class GuideGear {
    private GuideGear() {}

    static void grantBook(ServerPlayer player, ContractSavedData data) {
        var progress = data.players.get(player.getUUID());
        if (progress.guideGiven) return;
        progress.guideGiven = true;
        data.setDirty();
        ItemHandlerHelper.giveItemToPlayer(player, new ItemStack(Foom.FOOM_GUIDE.get()));
    }

    static boolean claimKit(ServerPlayer player, ContractSavedData data) {
        var progress = data.players.get(player.getUUID());
        if (progress.guideKitClaimed) return false;
        progress.guideKitClaimed = true;
        data.setDirty();
        giveKit(player);
        return true;
    }

    static void giveKit(ServerPlayer player) {
        for (var stack : starterItems()) {
            ItemHandlerHelper.giveItemToPlayer(player, stack);
        }
    }

    public static List<ItemStack> starterItems() {
        return List.of(new ItemStack(Foom.SMALL_MAGIC_CRYSTAL.get(), 6),
                new ItemStack(Items.SADDLE), new ItemStack(Foom.CARGO_MODULE.get()));
    }
}
