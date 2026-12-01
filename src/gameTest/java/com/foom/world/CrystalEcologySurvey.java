package com.foom.world;

import com.foom.crystal.CrystalRegistry;
import com.foom.economy.FoomEconomy;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Small opt-in smoke test for an isolated world, using the established survey run. */
final class CrystalEcologySurvey {
    private static final Path REPORT = Path.of("crystal-ecology-report.txt");
    private static final ResourceLocation ORE_ID = ResourceLocation.parse("foom:foom_crystal_ore");
    private static final BlockPos LEGACY_ORE = new BlockPos(633, 105, -444);
    private static final BlockPos LEGACY_CHEST = LEGACY_ORE.east();

    static void run(MinecraftServer server, boolean reload) throws IOException {
        var level = server.overworld();
        require(level.getSeed() == 812734, "Unexpected test seed");
        require(!level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).containsKey(ORE_ID)
                && !level.registryAccess().registryOrThrow(Registries.PLACED_FEATURE).containsKey(ORE_ID)
                && !level.registryAccess().registryOrThrow(NeoForgeRegistries.Keys.BIOME_MODIFIERS).containsKey(ORE_ID),
                "The old ore is still registered in worldgen");
        checkClusters(level);
        if (reload) {
            require(Files.isRegularFile(REPORT), "No previous ecology run");
            require(level.getBlockState(LEGACY_ORE).is(FoomEconomy.FOOM_CRYSTAL_ORE.get()), "Legacy ore lost on reload");
            require(level.getBlockEntity(LEGACY_CHEST) instanceof ChestBlockEntity chest
                    && chest.getItem(0).is(FoomEconomy.FOOM_CRYSTAL.get()) && chest.getItem(0).getCount() == 7
                    && chest.getItem(1).is(FoomEconomy.ETHER_BOOTS.get()) && chest.getItem(2).is(FoomEconomy.FIRE_ARMOR.get()),
                    "Legacy chest inventory changed on reload");
            String result = "Restart: legacy ore, 7 stored crystals, boots and armor retained; both clusters retained.";
            Files.writeString(REPORT, Files.readString(REPORT) + result + System.lineSeparator());
            System.out.println("FOOM ecology: " + result);
        } else {
            require(!Files.exists(REPORT), "Use a fresh ecology survey directory");
            CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), false, level.registryAccess());
            require(CreativeModeTabs.tabs().stream()
                            .noneMatch(tab -> tab.getDisplayItems().stream().anyMatch(stack -> stack.is(FoomEconomy.FOOM_CRYSTAL_ORE_ITEM.get()))),
                    "Legacy ore appeared in a creative category");
            int overworld = countOre(level, 39, -29, 4, 3);
            int nether = countOre(server.getLevel(Level.NETHER), 25, -25, 2, 2);
            int end = countOre(server.getLevel(Level.END), 25, -25, 2, 2);
            require(overworld == 0 && nether == 0 && end == 0, "Found newly generated Foom Crystal Ore");
            level.setBlockAndUpdate(LEGACY_ORE, FoomEconomy.FOOM_CRYSTAL_ORE.get().defaultBlockState());
            level.setBlockAndUpdate(LEGACY_CHEST, Blocks.CHEST.defaultBlockState());
            var chest = (ChestBlockEntity) level.getBlockEntity(LEGACY_CHEST);
            chest.setItem(0, new ItemStack(FoomEconomy.FOOM_CRYSTAL.get(), 7));
            chest.setItem(1, new ItemStack(FoomEconomy.ETHER_BOOTS.get()));
            chest.setItem(2, new ItemStack(FoomEconomy.FIRE_ARMOR.get()));
            String sable = ModList.get().getModContainerById("sable")
                    .map(mod -> mod.getModInfo().getVersion().toString()).orElse("absent");
            String result = "Seed 812734, Sable " + sable + ": ore blocks 0/12 Overworld chunks, 0/4 Nether, 0/4 End; "
                    + "2 ether and 2 fire placements confirmed. Legacy ore and chest fixture saved for restart.";
            Files.writeString(REPORT, result + System.lineSeparator());
            System.out.println("FOOM ecology: " + result);
        }
        server.halt(false);
    }

    private static void checkClusters(ServerLevel level) {
        require(level.getBlockState(new BlockPos(626, 29, -430)).is(CrystalRegistry.ETHER_CLUSTER.get())
                && level.getBlockState(new BlockPos(668, -25, -449)).is(CrystalRegistry.ETHER_CLUSTER.get()), "Ether placements changed");
        require(level.getBlockState(new BlockPos(626, 23, -436)).is(CrystalRegistry.FIRE_CLUSTER.get())
                && level.getBlockState(new BlockPos(669, -15, -435)).is(CrystalRegistry.FIRE_CLUSTER.get()), "Fire placements changed");
    }

    private static int countOre(ServerLevel level, int fromX, int fromZ, int width, int depth) {
        int matches = 0;
        for (int z = fromZ; z < fromZ + depth; z++) {
            for (int x = fromX; x < fromX + width; x++) {
                var chunk = level.getChunk(x, z);
                for (var section : chunk.getSections()) {
                    if (!section.maybeHas(CrystalEcologySurvey::isOre)) continue;
                    for (int y = 0; y < 16; y++) {
                        for (int localZ = 0; localZ < 16; localZ++) {
                            for (int localX = 0; localX < 16; localX++) {
                                if (isOre(section.getBlockState(localX, y, localZ))) matches++;
                            }
                        }
                    }
                }
            }
        }
        return matches;
    }

    private static boolean isOre(BlockState state) {
        return state.is(FoomEconomy.FOOM_CRYSTAL_ORE.get());
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private CrystalEcologySurvey() {}
}
