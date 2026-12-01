package com.foom.client;

import com.foom.Foom;
import com.foom.crystal.CrystalClusterEffects;
import com.foom.crystal.CrystalRegistry;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

@EventBusSubscriber(modid = Foom.MOD_ID, value = Dist.CLIENT)
public final class CrystalEffectsClientCheck {
    private static final long SEED = 812734;
    private static final String WORLD = "Crystal Effects Check";
    private static final BlockPos ETHER = new BlockPos(-2, 201, 4);
    private static final BlockPos FIRE = new BlockPos(2, 201, 4);
    private static final ArrayList<Long> AMBIENT_TIMES = new ArrayList<>();
    private static final Set<String> SOUNDS = new HashSet<>();
    private static final boolean ENABLED = Boolean.getBoolean("foom.crystalEffectsClient");
    private static volatile boolean setup;
    private static volatile RuntimeException setupError;
    private static int stage;
    private static int elapsed;
    private static int maxParticles;

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) throws IOException {
        if (!ENABLED) return;
        var client = Minecraft.getInstance();
        if (stage == 0 && client.getOverlay() == null && client.screen instanceof TitleScreen) {
            checkAssets(client);
            stage = 1;
            if (client.getLevelSource().levelExists(WORLD)) {
                client.createWorldOpenFlows().openWorld(WORLD, () -> client.setScreen(new TitleScreen()));
            } else {
                var settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL,
                        true, new GameRules(), WorldDataConfiguration.DEFAULT);
                client.createWorldOpenFlows().createFreshLevel(WORLD, settings,
                        new WorldOptions(SEED, true, false), WorldPresets::createNormalWorldDimensions, client.screen);
            }
        }
        if (setupError != null) throw setupError;
        if (client.level == null || client.player == null || client.getOverlay() != null) return;
        if (stage == 1) {
            stage = 2;
            var server = client.getSingleplayerServer();
            var id = client.player.getUUID();
            server.execute(() -> {
                try {
                    buildRoom(server.getPlayerList().getPlayer(id));
                    setup = true;
                } catch (RuntimeException error) {
                    setupError = error;
                }
            });
        } else if (stage == 2 && setup && client.player.getY() > 199
                && client.level.getBlockState(ETHER).is(CrystalRegistry.ETHER_CLUSTER.get())
                && client.level.getBlockState(FIRE).is(CrystalRegistry.FIRE_CLUSTER.get())) {
            elapsed = 0;
            stage = 3;
        } else if (stage == 3) {
            // Veil appends its own particle statistics to Minecraft's leading count.
            maxParticles = Math.max(maxParticles, Integer.parseInt(client.particleEngine.countParticles().split("\\D", 2)[0]));
            if (++elapsed == 48) capture(client);
            if (elapsed < 220) return;
            if (AMBIENT_TIMES.size() < 2 || maxParticles < 1) {
                throw new AssertionError("Expected sparse ambience and particles in a dense room");
            }
            System.out.printf("FOOM crystal effects: %d positional ambient clips in 220 ticks, minimum gap %d ticks, peak %d live particles%n",
                    AMBIENT_TIMES.size(), minimumGap(), maxParticles);
            startMining(client, ETHER);
            elapsed = 0;
            stage = 4;
        } else if (stage == 4 || stage == 5) {
            BlockPos target = stage == 4 ? ETHER : FIRE;
            if (++elapsed > 120) throw new AssertionError("Mining did not finish at " + target);
            if (!client.level.getBlockState(target).isAir()) return;
            client.options.keyAttack.setDown(false);
            if (stage == 4) {
                startMining(client, FIRE);
                elapsed = 0;
                stage = 5;
            } else {
                elapsed = 0;
                stage = 6;
            }
        } else if (stage == 6 && ++elapsed == 6) {
            for (String element : new String[]{"ether", "fire"}) {
                for (String interaction : new String[]{"hit", "break"}) {
                    if (!SOUNDS.contains("block." + element + "_cluster." + interaction)) {
                        throw new AssertionError("Missing live mining sound " + element + "/" + interaction + ": " + SOUNDS);
                    }
                }
            }
            System.out.println("FOOM crystal effects: both vanilla mining interactions played each crystal's hit and break events");
            stage = 7;
            client.stop();
        }
    }

    @SubscribeEvent
    public static void onSound(PlaySoundEvent event) {
        if (!ENABLED || stage < 3 || stage > 6) return;
        var sound = event.getSound();
        if (sound == null || !sound.getLocation().getNamespace().equals(Foom.MOD_ID)
                || !sound.getLocation().getPath().contains("_cluster.")) return;
        String path = sound.getLocation().getPath();
        SOUNDS.add(path);
        if (!path.endsWith(".ambient") || stage != 3) return;
        if (sound.isLooping() || sound.getAttenuation() != SoundInstance.Attenuation.LINEAR
                || sound.getSource() != SoundSource.BLOCKS) {
            throw new AssertionError("Crystal ambient sound must be positional and one-shot");
        }
        long tick = Minecraft.getInstance().level.getGameTime();
        if (!AMBIENT_TIMES.isEmpty() && tick - AMBIENT_TIMES.getLast() < CrystalClusterVisuals.AMBIENT_GAP) {
            throw new AssertionError("Ambient clips overlapped the global cooldown");
        }
        AMBIENT_TIMES.add(tick);
    }

    private static void buildRoom(ServerPlayer player) {
        var level = player.serverLevel();
        requireNatural(level.getBlockState(new BlockPos(626, 29, -430)).is(CrystalRegistry.ETHER_CLUSTER.get()), "ether", 1);
        requireNatural(level.getBlockState(new BlockPos(668, -25, -449)).is(CrystalRegistry.ETHER_CLUSTER.get()), "ether", 2);
        requireNatural(level.getBlockState(new BlockPos(626, 23, -436)).is(CrystalRegistry.FIRE_CLUSTER.get()), "fire", 1);
        requireNatural(level.getBlockState(new BlockPos(669, -15, -435)).is(CrystalRegistry.FIRE_CLUSTER.get()), "fire", 2);
        String sable = ModList.get().getModContainerById("sable")
                .map(mod -> mod.getModInfo().getVersion().toString()).orElse("absent");
        if (!sable.equals("2.0.5")) throw new IllegalStateException("Expected Sable 2.0.5, found " + sable);
        System.out.println("FOOM crystal effects: four known natural placements verified with Sable " + sable);
        for (var pos : BlockPos.betweenClosed(new BlockPos(-7, 200, -4), new BlockPos(7, 206, 10))) {
            boolean shell = Math.abs(pos.getX()) == 7 || pos.getZ() == -4 || pos.getZ() == 10
                    || pos.getY() == 200 || pos.getY() == 206;
            level.setBlock(pos, (shell ? Blocks.DEEPSLATE : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        level.setBlockAndUpdate(ETHER, CrystalRegistry.ETHER_CLUSTER.get().defaultBlockState());
        level.setBlockAndUpdate(FIRE, CrystalRegistry.FIRE_CLUSTER.get().defaultBlockState());
        for (int z = -3; z <= 8; z++) {
            level.setBlockAndUpdate(new BlockPos(-5, 201, z), CrystalRegistry.ETHER_CLUSTER.get().defaultBlockState());
            level.setBlockAndUpdate(new BlockPos(5, 201, z), CrystalRegistry.FIRE_CLUSTER.get().defaultBlockState());
        }
        player.getInventory().setItem(0, new ItemStack(Items.WOODEN_PICKAXE));
        player.teleportTo(level, 0.0, 201, 1.20, 0, 15);
    }

    private static void requireNatural(boolean matches, String element, int index) {
        if (!matches) throw new IllegalStateException("Changed natural " + element + " placement " + index);
    }

    private static void capture(Minecraft client) {
        if (client.level.getBrightness(LightLayer.SKY, ETHER) != 0
                || client.level.getBrightness(LightLayer.BLOCK, ETHER.above()) < 8
                || client.level.getBrightness(LightLayer.BLOCK, FIRE.above()) < 11) {
            throw new AssertionError("Dark-room test did not isolate vanilla block light");
        }
        Screenshot.grab(client.gameDirectory, "elemental-crystal-effects.png", client.getMainRenderTarget(),
                result -> System.out.println("FOOM crystal effects: " + result.getString()));
    }

    private static void startMining(Minecraft client, BlockPos target) {
        Vec3 delta = Vec3.atBottomCenterOf(target).add(0, 0.22, 0).subtract(client.player.getEyePosition());
        client.player.setYRot((float) Math.toDegrees(-Math.atan2(delta.x, delta.z)));
        client.player.setXRot((float) Math.toDegrees(-Math.atan2(delta.y, delta.horizontalDistance())));
        client.gameMode.startDestroyBlock(target, Direction.NORTH);
        client.options.keyAttack.setDown(true);
    }

    private static long minimumGap() {
        long minimum = Long.MAX_VALUE;
        for (int i = 1; i < AMBIENT_TIMES.size(); i++) {
            minimum = Math.min(minimum, AMBIENT_TIMES.get(i) - AMBIENT_TIMES.get(i - 1));
        }
        return minimum;
    }

    private static void checkAssets(Minecraft client) throws IOException {
        var random = RandomSource.create(812734);
        for (String element : new String[]{"ether", "fire"}) {
            var state = (element.equals("ether") ? CrystalRegistry.ETHER_CLUSTER.get() : CrystalRegistry.FIRE_CLUSTER.get())
                    .defaultBlockState();
            var model = client.getBlockRenderer().getBlockModel(state);
            var materials = new HashSet<String>();
            String folder = "foom:block/" + (element.equals("ether") ? "ether_crystal_cluster/" : "fire_cluster/");
            for (var quad : model.getQuads(state, null, random)) {
                var contents = quad.getSprite().contents();
                String name = contents.name().toString();
                boolean animated = name.endsWith("_emissive");
                if (!name.startsWith(folder) || (animated && contents.getUniqueFrames().count() != 3)
                        || quad.getVertices()[6] != (animated ? LightTexture.FULL_BRIGHT : 0)) {
                    throw new AssertionError("Invalid animated material " + name);
                }
                materials.add(name);
            }
            if (materials.size() != 4) throw new AssertionError("Expected four materials for " + element);
            for (String action : new String[]{"ambient", "hit", "break"}) {
                var id = ResourceLocation.parse("foom:block." + element + "_cluster." + action);
                if (client.getSoundManager().getSoundEvent(id) == null) throw new AssertionError("Missing " + id);
                var resource = ResourceLocation.parse("foom:sounds/block/crystal/" + element + "/" + action + ".ogg");
                try (var stream = new JOrbisAudioStream(client.getResourceManager().open(resource))) {
                    if (stream.getFormat().getChannels() != 1 || stream.getFormat().getSampleRate() != 44100
                            || stream.readAll().remaining() == 0) throw new AssertionError("Invalid clip " + resource);
                } catch (IOException error) {
                    throw new IOException("Cannot decode " + resource, error);
                }
            }
        }
        boolean smoke = false;
        for (int i = 0; i < 1024; i++) {
            var ether = CrystalClusterEffects.ETHER.sampleParticle(random);
            var fire = CrystalClusterEffects.FIRE.sampleParticle(random);
            if (ether != null && !(ether instanceof DustParticleOptions)) throw new AssertionError("Wrong ether particle");
            if (fire != null && fire != ParticleTypes.SMALL_FLAME && fire != ParticleTypes.SMOKE) {
                throw new AssertionError("Wrong fire particle");
            }
            smoke |= fire == ParticleTypes.SMOKE;
        }
        if (!smoke) throw new AssertionError("No rare smoke in the particle sample");
        System.out.println("FOOM crystal effects: distinct animated materials, particle profiles and six decodable mono Vorbis clips");
    }
}
