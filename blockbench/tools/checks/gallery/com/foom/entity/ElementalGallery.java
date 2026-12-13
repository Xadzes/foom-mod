package com.foom.entity;

import com.foom.Foom;
import com.foom.entity.CaterpillarGenome.*;
import com.foom.entity.CaterpillarMarkings.*;
import com.foom.equipment.EquipmentLayout.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Isolated integrated-server fixture. Never included in the release jar. */
@EventBusSubscriber(modid = Foom.MOD_ID, value = Dist.CLIENT)
public final class ElementalGallery {
    private static final String WORLD = "V4 Gallery " + System.currentTimeMillis();
    private static boolean started;
    private static int frame, shot, ticks;
    private static volatile boolean ready;


    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("foom.v4Gallery")) return;
        var mc = Minecraft.getInstance();
        if (mc.getOverlay() != null) return;
        if (!started && mc.screen instanceof TitleScreen) {
            started = true;
            mc.options.pauseOnLostFocus = false;
            mc.options.hideGui = true;
            mc.options.renderDistance().set(9);
            mc.options.guiScale().set(2);
            var settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL,
                        true, new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(WORLD, settings,
                        new WorldOptions(2647, false, false), WorldPresets::createNormalWorldDimensions, mc.screen);
            return;
        }
        if (!started || mc.player == null || mc.screen != null && shot < 16 || mc.getSingleplayerServer() == null) return;
        if (++ticks > 3500) {
            System.err.println("Gallery timed out at " + shot);
            mc.stop();
            return;
        }
        var server = mc.getSingleplayerServer();
        var id = mc.player.getUUID();
        if (ticks == 1) server.execute(() -> {
            var player = server.getPlayerList().getPlayer(id);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.connection.teleport(36, 203, 0, 0, 20);
        });
        if (ticks < 100) return;
        if (Boolean.getBoolean("foom.mutationGallery")) {
            if (shot == 37) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            mutationGallery(mc, server, id);
            return;
        }
        if (frame == 0) {
            frame++;
            int index = shot;
            if (index == 18) {
                mc.setScreen(null);
                mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            }
            if (index == 15) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            if (index == 17 && mc.screen != null) {
                for (var widget : mc.screen.children()) {
                    if (widget instanceof net.minecraft.client.gui.components.Button button
                            && button.getMessage().equals(net.minecraft.network.chat.Component.translatable("foom.anatomy.title"))) {
                        button.onPress();
                        break;
                    }
                }
            }
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(id);
                if (index == 0) setup(player);
                if (index == 7 || index == 15 || index == 18) {
                    for (int i = 0; i < mounts.size(); i++) {
                        var loaded = player.serverLevel().getEntity(mounts.get(i).getUUID());
                        if (loaded instanceof Caterpillar mount) mounts.set(i, mount);
                    }
                }
                if (index == 7) equip();
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                if (index < 14) player.connection.teleport((index%7)*12+0.4, 201.25, index<7 ? 0 : -1.5, 0, 17);
                if (index == 14) player.connection.teleport(36, 211, -29, 0, 18);
                if (index >= 18) {
                    if (index == 18) {
                        player.stopRiding();
                        player.closeContainer();
                        profiles();
                    }
                    player.connection.teleport((index-18)*12, 201, -0.5, 0, 16);
                }
                if (index == 15) {
                    var mount = mounts.get(1);
                    player.connection.teleport(mount.getX(), 201, mount.getZ(), 130, -12);
                    mount.setOwnerUUID(player.getUUID());
                    mount.setTame(true, false);
                    System.out.println("V4 rider " + player.startRiding(mount));
                }
                if (index == 16) System.out.println("V4 menu " + mounts.get(1).equipment().open(player));
                ready = true;
            });
            return;
        }
        if (ready && shot >= 18 && frame < 48) {
            var mount = mounts.get(shot-18);
            server.execute(() -> mount.move(net.minecraft.world.entity.MoverType.SELF,
                    new net.minecraft.world.phys.Vec3(-0.027, 0, -0.019)));
        }
        if (!ready || ++frame < (shot == 0 ? 100 : shot >= 14 ? 55 : 32)) return;
        ready = false;
        String file = shot >= 18 ? "profile-" + CaterpillarElement.ORDINARY.get(shot-18) + ".png"
                : shot >= 14 ? new String[]{"caravan.png","rider.png","equipment.png","anatomy.png"}[shot-14] : (shot<7 ? "base-" : "cargo-") + CaterpillarElement.ORDINARY.get(shot%7) + ".png";
        System.out.println("V4 " + file + " FPS=" + mc.getFps());
        Screenshot.grab(mc.gameDirectory, file, mc.getMainRenderTarget(), result -> mc.execute(() -> {
            System.out.println(result.getString());
            if (++shot == 25) mc.stop();
            else frame = 0;
        }));
    }

    private static final String[] IDS = {"W01","W02","G01","G02","L01","D01","N01","N02","N03","N04","N05","N06","N07","B00","ARC"};


    private static final boolean BED_ONLY = "1".equals(System.getenv("FOOM_BED_PROBE"));
    private static final String[] STUDIES = {"run", "ether", "ice", "compress", "release",
            "turn", "far", "cave", "night", "sleep"};

    // Extra studies use the original gallery platform before the equipment round.
    private static void study(ServerPlayer player, int view) {
        var mount = mounts.get(view==9?1:5);
        var level = player.serverLevel();
        var element = switch (view) {
            case 1 -> CaterpillarElement.ETHER;
            case 2 -> CaterpillarElement.ICE;
            case 5,6 -> CaterpillarElement.LIGHTNING;
            default -> CaterpillarElement.FIRE;
        };
        var organ = view < 3 ? Organ.RUNNER_LEGS : view < 5 ? Organ.SPRING_LEGS
                : view == 9 ? Organ.FUR_BED : Organ.ELECTRIC_SPINES;
        mount.setGenome(new CaterpillarGenome(element, Lineage.COMMON, view == 6 ? Body.LARGE : Body.STANDARD,
                view < 3 ? Form.SPRINTER : Form.LAND, view < 3 ? CaterpillarGenome.slots(Organ.ELECTRIC_SPINES)
                : CaterpillarGenome.slots(organ), 1, Pattern.NONE, Color.NATURAL, Color.NATURAL));
        mount.setSpringPhase((byte)0);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        if (view == 0) {
            for (int z=2; z<7; z++) level.setBlock(new BlockPos(57,200,z), Blocks.SMOOTH_STONE_SLAB.defaultBlockState(),2);
        }
        if (view == 3) {
            mount.moveTo(58.4,200,3.8,130,0);
            mount.setYHeadRot(130);
            mount.setYBodyRot(130);
            mount.initializeHerdPose();
            mount.setSpringPhase(CaterpillarAbilities.SPRING_READY);
            level.broadcastEntityEvent(mount, CaterpillarAbilities.JUMP_PREPARE);
        }
        if (view == 5) mount.setYHeadRot(166);
        if (view == 7 || view == 8) {
            for (int x=52;x<=68;x++) for (int z=-3;z<=14;z++)
                level.setBlock(new BlockPos(x,205,z), (view==7 ? Blocks.STONE : Blocks.AIR).defaultBlockState(),2);
        }
        if (view >= 8) {
            level.setDayTime(18000);
            level.updateSkyBrightness();
        }
        if (view == 9) {
            mount.tame(player);
            mount.setOnGround(true);
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            mount.setOwnerUUID(player.getUUID());
            int rear = mount.getSegmentCount()-1;
            var at = mount.getSegmentPosition(rear,1);
            player.connection.teleport(at.x+1,at.y,at.z,130,16);
            CaterpillarFurBed.interact(mount,rear,player,net.minecraft.world.InteractionHand.MAIN_HAND);
            System.out.println("V5 sleeping=" + player.isSleeping() + " player=" + player.position() + " at " + at + " bed=" + mount.genome().supports(CaterpillarAbility.FUR_BED));
            level.setBlock(BlockPos.containing(at).above(5),Blocks.SEA_LANTERN.defaultBlockState(),2);
        } else if (view == 3 || view == 4) player.connection.teleport(64,201.65,5,79,14);
        else player.connection.teleport(60,200.8,view==6 ? -3.4 : .6,0,9);
    }

    private static void mutationGallery(Minecraft mc, net.minecraft.client.server.IntegratedServer server, java.util.UUID id) {
        if (frame == 0) {
            frame++;
            if (shot >= 38) {
                if (shot == 47) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                server.execute(() -> {
                    study(server.getPlayerList().getPlayer(id), shot-38);
                    ready = true;
                });
                return;
            }
            int index = shot / 2;
            boolean before = shot % 2 == 0;
            if (shot < 30) {
                try {
                    var renderer = mc.getEntityRenderDispatcher().getRenderer(mountsClient(mc));
                    var field = com.foom.client.CaterpillarRenderer.class.getDeclaredField("legacyPreview");
                    field.setAccessible(true);
                    field.setBoolean(renderer, before);
                } catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
            }
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(id);
                if (shot == 0) setup(player);
                int i = shot < 30 || shot == 37 ? 5 : shot - 30;
                if (shot == 30) {
                    if (player.isSleeping()) player.stopSleepInBed(true,false);
                    player.serverLevel().setDayTime(6000);
                    equip();
                }
                var mount = mounts.get(i);
                if (shot < 30 && before) {
                    var element = index == 14 || index == 9 ? CaterpillarElement.LIGHTNING
                            : index == 3 ? CaterpillarElement.EARTH : CaterpillarElement.FIRE;
                    var slots = new java.util.EnumMap<MutationSlot,Organ>(MutationSlot.class);
                    for (var ability : CaterpillarAbility.values()) {
                        if (IDS[index].equals(MutationMatrix.id(ability))) {
                            var organ = Organ.byId(ability.name());
                            slots.put(organ.slot(), organ);
                        }
                    }
                    mount.setGenome(new CaterpillarGenome(element, Lineage.COMMON, Body.STANDARD,
                            Form.LAND, slots, 1, Pattern.NONE, Color.NATURAL, Color.NATURAL));
                }
                if (shot == 37) {
                    mount.setOwnerUUID(player.getUUID());
                    mount.setTame(true, false);
                    player.connection.teleport(mount.getX(),201,mount.getZ(),130,0);
                    System.out.println("MUTATIONS rider " + player.startRiding(mount));
                } else if (shot >= 30) player.connection.teleport(i*12+.4,202.8,-2.5,0,18);
                else if (index == 7 || index == 12) player.connection.teleport(i*12+4.8,202.25,4.4,76,23);
                else player.connection.teleport(i*12+.4,201.25,0,0,17);
                ready = true;
            });
            return;
        }
        if (ready && shot == 47 && mc.player.isSleeping()) {
            mc.player.setXRot(24);
            mc.player.xRotO = 24;
            mc.player.setYRot(69);
            mc.player.yRotO = 69;
            if (frame == 20) System.out.println("V5 local sleeper " + mc.player.position());
        }
        if (ready && shot == 38 && frame < 24)
            server.execute(() -> mounts.get(5).move(net.minecraft.world.entity.MoverType.SELF,
                    new net.minecraft.world.phys.Vec3(-.049,0,-.027)));
        if (ready && shot == 42 && frame == 42) server.execute(() ->
                server.overworld().broadcastEntityEvent(mounts.get(5), CaterpillarAbilities.JUMP_PULSE));
        if (!ready || ++frame < (shot == 38 ? 23 : shot == 47 ? 25 : shot == 0 ? 98 : shot == 30 ? 90 : shot >= 30 ? 45 : 24)) return;
        ready = false;
        String file = shot >= 38 ? STUDIES[shot-38]+".png" : shot == 37 ? "rider.png" : shot < 30 ? IDS[shot/2]+(shot%2==0?"-old":"-new")+".png"
                : "cargo-"+CaterpillarElement.ORDINARY.get(shot-30)+".png";
        System.out.println("MUTATIONS " + file);
        Screenshot.grab(mc.gameDirectory, (BED_ONLY ? "sleep-final-" : "pass2-")+file, mc.getMainRenderTarget(), result -> mc.execute(() -> {
            if (BED_ONLY && shot == 0) { shot=47; frame=0; return; }
            if (shot == 37 || BED_ONLY && shot == 47) { mc.stop(); return; }
            if (shot == 47) {
                mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                mc.setCameraEntity(mc.player);
                shot = 30;
            } else if (shot == 29) shot = 38;
            else shot++;
            frame = 0;
        }));
    }

    private static Caterpillar mountsClient(Minecraft mc) {
        return Foom.CATERPILLAR.get().create(mc.level);
    }

    private static void setup(ServerPlayer player) {
        var level = player.serverLevel();
        level.setDayTime(6000);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
        for (int x=-8;x<=82;x++) for (int z=-4;z<=19;z++)
            level.setBlock(new BlockPos(x,199,z), Blocks.SMOOTH_STONE.defaultBlockState(), 2);
        for (int i=0;i<7;i++) {
            var mount = Foom.CATERPILLAR.get().create(level);
            mount.moveTo(i*12-1.6,200,3.8,130,0);
            mount.setYHeadRot(130);
            mount.setYBodyRot(130);
            mount.setNoAi(true);
            mount.setYRot(130);
            mount.setPersistenceRequired();
            mount.setGenome(new CaterpillarGenome(CaterpillarElement.ORDINARY.get(i), Lineage.COMMON, Body.STANDARD,
                    Form.LAND, java.util.Map.of(), 1, Pattern.NONE, Color.NATURAL, Color.NATURAL));
            mount.setAppearance(CaterpillarVariant.SAND, 0);
            mount.setSegmentCounts(3,5);
            mount.initializeHerdPose();
            level.addFreshEntity(mount);
            mounts.add(mount);
        }
    }

    private static void profiles() {
        var forms = new Form[]{Form.FLYING, Form.BOMBARDIER, Form.AQUATIC, Form.ARMORED,
                Form.SPRINTER, Form.LAND, Form.LAND};
        var extra = new Organ[]{Organ.GLOW_TIPS, Organ.FUR_BED, Organ.SCANNER, Organ.DIGGING_JAWS,
                Organ.FRONT_CLAWS, Organ.SPRING_LEGS, Organ.CAMOUFLAGE};
        for (int i=0;i<7;i++) {
            var previous = mounts.get(i);
            var level = previous.level();
            previous.discard();
            var mount = Foom.CATERPILLAR.get().create(level);
            mount.moveTo(i*12-0.4,200,4.6,130,0);
            mount.setYHeadRot(130);
            mount.setYBodyRot(130);
            mount.setNoAi(true);
            mount.setPersistenceRequired();
            mount.setGenome(new CaterpillarGenome(CaterpillarElement.ORDINARY.get(i),
                    i == 0 ? Lineage.ASCENDED_ETHER : Lineage.COMMON, Body.values()[i%3],
                    forms[i], java.util.Map.of(extra[i].slot(), extra[i]), 1, Pattern.SPOTS, Color.GREEN, Color.NATURAL));
            mount.setAppearance(CaterpillarVariant.SAND, 1 << (i % CaterpillarVisualTrait.values().length));
            mount.setSegmentCounts(3,5);
            mount.initializeHerdPose();
            level.addFreshEntity(mount);
            mounts.set(i,mount);
        }
    }

    private static void equip() {
        var variants = new CaterpillarVariant[]{CaterpillarVariant.FOREST, CaterpillarVariant.AZURE,
                CaterpillarVariant.AMETHYST, CaterpillarVariant.TWILIGHT, CaterpillarVariant.TURQUOISE,
                CaterpillarVariant.OBSIDIAN, CaterpillarVariant.FOREST};
        var organs = new Organ[]{Organ.SCANNER, Organ.BOMBARDIER, Organ.FINS, Organ.DIGGING_JAWS,
                Organ.FRONT_CLAWS, Organ.ELECTRIC_SPINES, Organ.SYMBIONT};
        var gear = java.util.List.of(Foom.CARGO_MODULE.get(), Foom.IRON_CARGO_MODULE.get(), Foom.DIAMOND_CARGO_MODULE.get(),
                Foom.CRYSTAL_TURRET.get(), Foom.FIRE_TURRET.get(), Foom.WATER_TURRET.get(), Foom.EARTH_TURRET.get());
        for (int i=0;i<7;i++) {
            var mount = mounts.get(i);
            if (!mount.isAlive()) throw new IllegalStateException("Gallery mount unloaded " + i);
            mount.setGenome(new CaterpillarGenome(CaterpillarElement.ORDINARY.get(i), Lineage.COMMON, Body.values()[i%3],
                    Form.LAND, java.util.Map.of(organs[i].slot(),organs[i]), .9F+.08F*(i%3),
                    Pattern.values()[i], Color.AMBER, Color.PINK));
            mount.setAppearance(variants[i],0);
            mount.setSegmentCounts(3+i%3,5);
            mount.setSaddle(new ItemStack(Items.SADDLE));
            for (int j=0;j<mount.getSegmentCount();j++)
                System.out.println("V4 install " + i + "/" + j + " " + mount.equipment().install(new Address(j,Point.TOP),
                        new ItemStack(gear.get((i+j)%gear.size()))));
        }
    }

    private static final java.util.List<Caterpillar> mounts = new java.util.ArrayList<>();
}
