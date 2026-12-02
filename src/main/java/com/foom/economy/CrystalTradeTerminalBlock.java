package com.foom.economy;

import com.foom.menu.TradeMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class CrystalTradeTerminalBlock extends Block {
    CrystalTradeTerminalBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer) {
            BlockPos terminal = pos.immutable();
            TradeMenu.open(serverPlayer, TradeCatalog.Shop.MARKET, buyer -> buyer.level() == level
                    && Vec3.atCenterOf(terminal).distanceToSqr(buyer.getEyePosition()) <= 25
                    && level.hasChunkAt(terminal) && level.getBlockState(terminal).is(this));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
