package com.foom.economy;

import com.foom.menu.CrystalWorkbenchMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

final class CrystalWorkbenchBlock extends Block {
    CrystalWorkbenchBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (!level.isClientSide()) {
            player.openMenu(new SimpleMenuProvider(
                    (id, inventory, owner) -> new CrystalWorkbenchMenu(id, inventory, ContainerLevelAccess.create(level, pos)),
                    Component.translatable("container.foom.crystal_workbench")));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}