package com.foom.client;

import com.foom.crystal.CrystalBeacon;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class CrystalBeaconRenderer implements BlockEntityRenderer<CrystalBeacon> {
    private static final ResourceLocation BEAM = ResourceLocation.withDefaultNamespace("textures/entity/beacon_beam.png");

    CrystalBeaconRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(CrystalBeacon beacon, float partialTick, PoseStack pose, MultiBufferSource buffer, int light, int overlay) {
        if (beacon.getLevel() == null) return;
        long time = beacon.getLevel().getGameTime();
        float pulse = 0.85F + 0.12F * Mth.sin((time + partialTick) / 16F);
        int color = Mth.color(0.20F, pulse, pulse * 0.94F) | 0xFF000000;
        int height = Math.max(1, Math.min(112, beacon.getLevel().getMaxBuildHeight() - beacon.getBlockPos().getY()));
        BeaconRenderer.renderBeaconBeam(pose, buffer, BEAM, partialTick, 1, time, 1, height, color, 0.065F, 0.115F);
    }

    @Override public boolean shouldRenderOffScreen(CrystalBeacon beacon) { return true; }
    @Override public int getViewDistance() { return 96; }
}
