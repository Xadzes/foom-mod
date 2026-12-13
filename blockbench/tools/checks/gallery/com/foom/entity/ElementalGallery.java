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
            mc.options.guiScale().set(interfaceStudy() ? 3 : 2);
            var settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL,
                        true, new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(WORLD, settings,
                        new WorldOptions(2647, false, false), WorldPresets::createNormalWorldDimensions, mc.screen);
            return;
        }
        if (!started || mc.player == null || mc.screen != null && !interfaceStudy() && shot < 16 && !Boolean.getBoolean("foom.armamentGallery") || mc.getSingleplayerServer() == null) return;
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
        if (System.getProperty("foom.individualGallery","").startsWith("ui-guns")) { weaponStudy(mc,server,id);return; }
        if (System.getProperty("foom.individualGallery","").startsWith("ui-pets")) { companionStudy(mc,server,id);return; }
        if (System.getProperty("foom.individualGallery","").startsWith("ui-trade")) {
            tradeStudy(mc,server,id);
            return;
        }
        if (interfaceStudy() && shot > 0) {
            interfaceFrames(mc,server,id);
            return;
        }
        if (!System.getProperty("foom.individualGallery", "").isEmpty()) {
            individual(mc, server, id);
            return;
        }
        if (Boolean.getBoolean("foom.armamentGallery")) {
            armament(mc, server, id);
            return;
        }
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

    private static final int[] BEFORE = {7, 15, 23, 31, 39, 42, 113, 114, 121};
    private static void weaponStudy(Minecraft mc, net.minecraft.server.MinecraftServer server, java.util.UUID id) {
        int index=shot==6?3:shot%4;
        var address=new Address(index/2,index%2==0?Point.PORT:Point.STARBOARD);
        if (frame==0) {
            frame=1;
            int scale=shot==4 || shot==6?3:shot==5?1:2;
            if (shot==6) mc.getWindow().setWindowed(960,720);
            mc.options.guiScale().set(scale);
            mc.resizeDisplay();
            server.execute(()->{
                var player=server.getPlayerList().getPlayer(id);
                if (shot==0) {
                    setup(player);
                    var mount=mounts.get(3);
                    mount.tame(player);
                    mount.setSaddle(new ItemStack(Items.SADDLE));
                    var gear=mount.equipment();
                    var guns=java.util.List.of(Foom.CRYSTAL_TURRET.get(),Foom.FIRE_TURRET.get(),
                            Foom.WATER_TURRET.get(),Foom.EARTH_TURRET.get());
                    for (int i=0;i<4;i++) {
                        if (i%2==0 && !gear.install(new Address(i/2,Point.TOP),
                                new ItemStack(Foom.RACKS.get(com.foom.equipment.WeaponRack.TWIN_MEDIUM).get())))
                            throw new IllegalStateException("Rack");
                        if (!gear.install(new Address(i/2,i%2==0?Point.PORT:Point.STARBOARD),new ItemStack(guns.get(i))))
                            throw new IllegalStateException("Socket");
                        player.getInventory().setItem(9+i,new ItemStack(com.foom.equipment.TurretWeapon.of(guns.get(i)).ammo(),12+i));
                    }
                    player.getInventory().setItem(1,new ItemStack(Items.BREAD,8));
                    player.getInventory().setItem(2,new ItemStack(Items.SPYGLASS));
                    player.getInventory().setItem(3,new ItemStack(Items.COMPASS));
                    player.connection.teleport(mount.getX(),201,mount.getZ(),130,0);
                    player.startRiding(mount);
                }
                if (!mounts.get(3).equipment().openTurret(player,address)) throw new IllegalStateException("Open");
                ready=true;
            });
            return;
        }
        if (!ready || mc.screen==null) return;
        if (mc.player.containerMenu instanceof com.foom.menu.TurretMenu menu) {
            if (++frame>150) throw new IllegalStateException("Back button");
            int w=Math.clamp(mc.screen.width-12,316,390);
            int x=(mc.screen.width-w)/2, y=(mc.screen.height-236-Math.clamp(mc.screen.height-248,0,66))/2+Math.clamp(mc.screen.height-248,0,66);
            if (frame==9 && shot<4) mc.gameMode.handleInventoryMouseClick(menu.containerId,1+index,0,
                    net.minecraft.world.inventory.ClickType.QUICK_MOVE,mc.player);
            if (shot<4 && frame==15 && (menu.energy()!=0 || menu.state()!=2))
                throw new IllegalStateException("Empty state "+menu.state());
            if (shot==0 && frame==15)
                Screenshot.grab(mc.gameDirectory,"empty.png",mc.getMainRenderTarget(),result->{});
            if (frame==17 || frame==24) {
                if (shot<4) mc.screen.mouseClicked(x+80,y+135,0);
            }
            if (frame==31 || frame==41) {
                if (shot<4) mc.screen.mouseClicked(x+220,y+188,0);
            }
            if (frame==39 && shot<4) {
                if (shot==0) Screenshot.grab(mc.gameDirectory,"disabled.png",mc.getMainRenderTarget(),result->{});
                if (menu.state()!=0 || menu.getSlot(0).getItem().getCount()!=10+index || menu.enabled() || menu.energy()!=20) throw new IllegalStateException("Toggle or fuel "+menu.energy());
                server.execute(()->{
                    var gear=mounts.get(3).equipment();
                    var peer=new Address(index/2,index%2==0?Point.STARBOARD:Point.PORT);
                    if (gear.turretEnabled(address) || !gear.turretEnabled(peer) ||
                            gear.turretEnergy(peer)!=(index%2==0?0:20)) throw new IllegalStateException("Cross-talk");
                    System.out.println("GUN_CHECK isolated "+address);
                });
            }
            if (shot==0 && frame==45)
                Screenshot.grab(mc.gameDirectory,"before.png",mc.getMainRenderTarget(),result->{});
            if (frame==46) {
                if (!mc.screen.mouseClicked(x+70,y+58,0) || !mc.screen.mouseDragged(x+74,y+58,0,shot==0?10:4,0)
                        || !mc.screen.mouseScrolled(x+74,y+58,0,1)) throw new IllegalStateException("Preview");
                mc.screen.mouseReleased(x+74,y+58,0);
            }
            if (frame==58) {
                if (!menu.enabled() || menu.energy()!=20 || menu.slots.size()!=37 || !menu.address().equals(address))
                    throw new IllegalStateException("Sync");
                System.out.println("GUN_CHECK "+menu.weapon()+" "+menu.energy()+" "+menu.state()+" "+mc.screen.width);
                Screenshot.grab(mc.gameDirectory,"weapon-"+shot+".png",mc.getMainRenderTarget(),result->{});
            }
            if (frame==64) mc.screen.mouseClicked(x+222,y+215,0);
        } else if (mc.player.containerMenu instanceof com.foom.menu.EquipmentMenu eq && frame>=64) {
            if (++frame<75) return;
            if (eq.layout().segments().get(eq.selectedIndex()).id()!=address.segment())
                throw new IllegalStateException("Wrong segment");
            System.out.println("GUN_CHECK returned "+address.segment());
            if (shot==3) Screenshot.grab(mc.gameDirectory,"weapon-back.png",mc.getMainRenderTarget(),result->{});
            ready=false;
            if (++shot==7) mc.stop();
            else frame=0;
        }
    }

    private static void companionStudy(Minecraft mc, net.minecraft.server.MinecraftServer server, java.util.UUID id) {
        if (frame==0) {
            frame=1;
            if (shot==1) {
                mc.screen.keyPressed(257,0,0);
            }
            if (shot==3 || shot==5) {
                int x=(mc.screen.width-276)/2, y=(mc.screen.height-222)/2;
                mc.screen.mouseClicked(x+50,y+65,0);
                mc.screen.mouseClicked(x+(shot==3?50:190),y+198,0);
            }
            server.execute(()->{
                var p=server.getPlayerList().getPlayer(id);
                if (shot==0) {
                    setup(p);
                    p.connection.teleport(36.3,200,.3,15,0);
                    var pet=mounts.get(3);
                    var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
                    p.setItemInHand(hand,new ItemStack(Foom.CONCENTRATED_MAGIC_CRYSTAL.get(),64));
                    for(int k=0;k<64&&!pet.isTame();k++) CaterpillarTaming.interact(pet,p,hand);
                    p.setItemInHand(hand,ItemStack.EMPTY);
                }
                if (shot==3)
                    System.out.println("PET_CHECK unloaded="+(p.serverLevel().getEntity(mounts.get(7).getUUID())==null));
                if (shot==2) {
                    var first=mounts.get(3);
                    System.out.println("PET_CHECK "+first.getCustomName()+" visible="+first.isCustomNameVisible());
                    var other=Foom.CATERPILLAR.get().create(p.serverLevel());
                    for (int x=516;x<=524;x++) for (int z=4;z<=12;z++)
                        p.serverLevel().setBlock(new BlockPos(x,199,z),Blocks.SMOOTH_STONE.defaultBlockState(),2);
                    other.moveTo(520,200,8,0,0);
                    other.setGenome(mounts.get(5).genome());
                    other.tame(p);
                    other.setNoAi(true);
                    other.setCustomName(net.minecraft.network.chat.Component.literal("Гром"));
                    other.setCustomNameVisible(true);
                    other.setSegmentCounts(3,5);
                    other.equipment().install(new Address(1,Point.TOP),new ItemStack(Foom.CARGO_MODULE.get()));
                    other.equipment().cargo(1).setItem(0,new ItemStack(Items.DIAMOND,17));
                    p.serverLevel().addFreshEntity(other);
                    mounts.add(other);
                    p.connection.teleport(18,200,8,0,0);
                }
                ready=true;
            });
            return;
        }
        if (!ready) return;
        ++frame;
        if (frame==12 && (shot==2 || shot==4))
            net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(72,0));
        if (shot==0 && frame==50 && mc.screen!=null)
            for(char c:"Искра".toCharArray()) mc.screen.charTyped(c,0);
        if ((shot==3 && frame==95) || (shot==5 && frame==25)) {
            for (var entity:mc.level.entitiesForRendering()) if (entity instanceof Caterpillar && entity.hasCustomName()) {
                System.out.println("PET_CHECK client "+entity.getName()+" "+entity.position()+" player="+mc.player.position());
                if (shot==3 && entity.getUUID().equals(mounts.get(7).getUUID()))
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,entity.position().add(0,1,0));
            }
        }
        if (frame!=(shot==0?75:shot==2?140:shot==3?110:36)) return;
        ready=false;
        if (shot==3 || shot==5) server.execute(()->{
            var p=server.getPlayerList().getPlayer(id);
            var loaded=(Caterpillar)p.serverLevel().getEntity(mounts.get(7).getUUID());
            System.out.println("PET_CHECK distances "+mounts.get(3).distanceTo(p)+" "+(loaded==null?"missing":loaded.distanceTo(p)+" pos="+loaded.position()+" cargo="+loaded.equipment().cargo(1).getItem(0)));
        });
        Screenshot.grab(mc.gameDirectory,"pet-"+shot+".png",mc.getMainRenderTarget(),result ->mc.execute(()->{
            if(++shot==6) mc.stop();
            else frame=0;
        }));
    }

    private static void tradeStudy(Minecraft mc, net.minecraft.server.MinecraftServer server, java.util.UUID id) {
        if (frame == 0) {
            frame=1;
            if (shot==4 && mc.screen!=null) mc.player.closeContainer();
            server.execute(() -> {
                var player=server.getPlayerList().getPlayer(id);
                var level=player.serverLevel();
                var center=new BlockPos(36,199,0);
                if (shot==0) {
                    level.setDayTime(3500);
                    level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,server);
                    for (int x=-20;x<=20;x++) for (int z=-17;z<=20;z++) {
                        var ground=center.offset(x,0,z);
                        level.setBlock(ground,(Math.abs(x)<=1 && z< -3 ? Blocks.DIRT_PATH : Blocks.GRASS_BLOCK).defaultBlockState(),2);
                    }
                    var piece=new com.foom.world.VillageStationPiece(center,center,"plains");
                    piece.place(level,piece.getBoundingBox());
                    player.connection.teleport(30.8,202.4,-9.6,-25,2);
                    player.getInventory().add(new ItemStack(com.foom.economy.FoomEconomy.FOOM_COIN.get(),64));
                } else if (shot==1) {
                    player.connection.teleport(36.7,200.25,1.9,10,9);
                } else if (shot==2) {
                    player.connection.teleport(34.5,200,-1.7,0,9);
                    var pos=center.offset(-2,1,2);
                    var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),
                            net.minecraft.core.Direction.NORTH,pos,false);
                    level.getBlockState(pos).useWithoutItem(level,player,hit);
                } else if (shot==4) {
                    var beacon=(com.foom.crystal.CrystalBeacon)level.getBlockEntity(center.above());
                    var master=(net.minecraft.world.entity.npc.Villager)level.getEntity(beacon.masterId());
                    if (master==null) throw new IllegalStateException("Missing workshop master");
                    player.connection.teleport(master.getX(),master.getY(),master.getZ(),155,8);
                    player.interactOn(master,net.minecraft.world.InteractionHand.MAIN_HAND);
                }
                ready=true;
            });
            return;
        }
        if (!ready) return;
        if (shot>=2 && (!(mc.player.containerMenu instanceof com.foom.menu.TradeMenu menu) || menu.displayed().isEmpty()
                || mc.screen==null)) return;
        if (++frame==7 && (shot==3 || shot==5)) {
            int x=(mc.screen.width-314)/2, y=(mc.screen.height-230)/2;
            if (shot==3) {
                mc.screen.mouseClicked(x+258,y+202,0);
                mc.screen.mouseReleased(x+258,y+202,0);
            } else {
                mc.screen.mouseClicked(x+170,y+15,0);
                mc.screen.mouseReleased(x+170,y+15,0);
                for (char c : "крист".toCharArray()) mc.screen.charTyped(c,0);
            }
        }
        if (frame < (shot==0 ? 85 : 26)) return;
        ready=false;
        if (mc.player.containerMenu instanceof com.foom.menu.TradeMenu menu)
            System.out.println("TRADE_UI "+shot+" "+mc.screen.getTitle().getString()+" "+menu.displayed().size()+" "+menu.balance()+" "+menu.status());
        Screenshot.grab(mc.gameDirectory,"trade-"+shot+".png",mc.getMainRenderTarget(),result -> mc.execute(() -> {
            if (++shot==6) mc.stop();
            else frame=0;
        }));
    }

    private static boolean interfaceStudy() {
        return System.getProperty("foom.individualGallery","").startsWith("ui");
    }

    private static void interfaceFrames(Minecraft mc, net.minecraft.server.MinecraftServer server, java.util.UUID id) {
        if (mc.screen == null || !(mc.player.containerMenu instanceof com.foom.menu.EquipmentMenu menu)) return;
        if (++frame == 2) {
            if (shot == 6) {
                mc.options.guiScale().set(0);
                mc.resizeDisplay();
            }
            if (shot == 7) {
                mc.options.guiScale().set(2);
                mc.resizeDisplay();
            }
            if (shot == 8) {
                mc.options.guiScale().set(3);
                mc.resizeDisplay();
            }
            if (shot >= 8 && shot <= 14) {
                int rackIndex = shot - 8;
                server.execute(() -> {
                    var gear = mounts.get(3).equipment();
                    var player = server.getPlayerList().getPlayer(id);
                    for (var point : java.util.List.of(Point.PORT,Point.STARBOARD,Point.TOP))
                        gear.remove(player,new Address(0,point));
                    var rack = com.foom.equipment.WeaponRack.values()[rackIndex];
                    if (!gear.install(player,new Address(0,Point.TOP),new ItemStack(Foom.RACKS.get(rack).get())))
                        throw new IllegalStateException("Rack fixture " + rack);
                });
            }
            if (shot == 4 || shot == 5) server.execute(() -> {
                var mount = mounts.get(3);
                var g = mount.genome();
                mount.setGenome(new CaterpillarGenome(g.element(),g.lineage(),g.bodyGene(),g.form(),
                        shot == 4 ? java.util.Map.of() : CaterpillarGenome.slots(Organ.SCANNER),
                        g.scale(),g.pattern(),g.glowColor(),g.eyeColor()));
            });
        }
        if (frame == 6) {
            int tab = shot < 4 ? shot : shot < 6 ? 1 : 0;
            int x = (mc.screen.width-314)/2 + new int[]{30,100,170,260}[tab];
            int y = (mc.screen.height-230)/2 + 14;
            mc.screen.mouseClicked(x,y,0);
            mc.screen.mouseReleased(x,y,0);
        }
        if (frame == 10 && (shot == 8 || shot == 10 || shot == 11)) {
            int x = (mc.screen.width-314)/2+252;
            int y = (mc.screen.height-230)/2+128;
            mc.screen.mouseClicked(x,y,0);
            mc.screen.mouseReleased(x,y,0);
        }
        if (frame == 10 && shot == 7) {
            int x = (mc.screen.width-314)/2+85;
            int y = (mc.screen.height-230)/2+91;
            mc.screen.mouseClicked(x,y,0);
            mc.screen.mouseDragged(x+34,y,0,34,0);
            mc.screen.mouseReleased(x+34,y,0);
            mc.screen.mouseScrolled(x,y,0,1);
        }
        if (frame != 22) return;
        if (shot >= 8) {
            var rack = com.foom.equipment.WeaponRack.values()[shot-8];
            for (var point : com.foom.menu.EquipmentMenu.SOCKETS)
                if (menu.socket(point) != rack.socket(point,rack.asymmetric()))
                    throw new IllegalStateException("Interface socket " + point + " on " + rack);
        }
        System.out.println("FOOM_UI " + shot + " " + mc.screen.width + "x" + mc.screen.height + " " +
                menu.equipmentSlots().stream().filter(s -> s.address().point().socket() && s.hasItem()).map(s -> s.energy()).toList());
        Screenshot.grab(mc.gameDirectory, "ui-"+shot+".png", mc.getMainRenderTarget(), result -> mc.execute(() -> {
            if (++shot == 15) mc.stop();
            else frame=0;
        }));
    }

    private static void individual(Minecraft mc, net.minecraft.server.MinecraftServer server, java.util.UUID id) {
        boolean before = "before".equals(System.getProperty("foom.individualGallery"));
        int n = interfaceStudy() ? 131 : before ? BEFORE[shot] : shot;
        if (frame == 0) {
            frame++;
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(id);
                if (shot == 0) setup(player);
                var mount = mounts.get(3);
                var slots = new java.util.EnumMap<MutationSlot,Organ>(MutationSlot.class);
                int host = n < 42 ? n % 7 : n < 98 ? (n - 42) / 8 : n == 112 ? 5 : n == 113 ? 0
                        : n >= 114 && n < 121 ? n - 114 : n == 130 ? 2 : 1;
                var element = CaterpillarElement.ORDINARY.get(host);
                var palette = n >= 42 && n < 98 ? CaterpillarVariant.values()[(n - 42) % 8] : CaterpillarVariant.SAND;
                int traits = n < 7 ? 0 : n < 42 ? 1 << (n / 7 - 1) : n < 113 ? 0 : n == 113 ? 8 : 31;
                if (n >= 98 && n < 112) {
                    for (var ability : CaterpillarAbility.values()) {
                        if (IDS[n - 98].equals(MutationMatrix.id(ability))) {
                            var organ = Organ.byId(ability.name());
                            slots.put(organ.slot(), organ);
                        }
                    }
                }
                if (n >= 114 && n < 123) {
                    var organ = new Organ[]{Organ.SCANNER, Organ.FUR_BED, Organ.FRONT_CLAWS,
                            Organ.DIGGING_JAWS, Organ.SYMBIONT, Organ.GLOW_TIPS, Organ.ELECTRIC_SPINES,
                            Organ.FUR_BED, Organ.FUR_BED}[n - 114];
                    slots.put(organ.slot(), organ);
                }
                if (interfaceStudy()) {
                    element = CaterpillarElement.EARTH;
                    slots.put(MutationSlot.ELEMENTAL, Organ.DIGGING_JAWS);
                    slots.put(MutationSlot.NON_ELEMENTAL, Organ.SCANNER);
                    traits = 19;
                }
                var form = n == 113 ? Form.FLYING : n == 123 || n == 130 ? Form.AQUATIC
                        : n == 126 ? Form.SPRINTER : Form.LAND;
                mount.setGenome(new CaterpillarGenome(element, n == 113 ? Lineage.ASCENDED_ETHER : Lineage.COMMON,
                        n == 123 ? Body.NARROW : n == 124 ? Body.LARGE : Body.STANDARD, form, slots,
                        n == 123 ? .85F : n == 124 ? 1.15F : 1, n >= 114 ? Pattern.SPOTS : Pattern.NONE,
                        n >= 114 ? Color.AMBER : Color.NATURAL, n >= 114 ? Color.PINK : Color.NATURAL));
                mount.setAppearance(palette, traits);
                mount.setSegmentCounts(n == 124 ? 5 : 3, 5);
                mount.moveTo(34.4, 200, 3.8, 130, 0);
                mount.setYHeadRot(130);
                mount.setYBodyRot(130);
                mount.initializeHerdPose();
                mount.setHabit(n == 128 ? CaterpillarHabits.Action.SLEEP : CaterpillarHabits.Action.NONE);
                if (n == 121 || n == 131) {
                    mount.tame(player);
                    mount.setSaddle(new ItemStack(Items.SADDLE));
                    var gear = mount.equipment();
                    if (!gear.install(new Address(0, Point.TOP), new ItemStack(Foom.RACKS.get(com.foom.equipment.WeaponRack.TWIN_MEDIUM).get()))
                            || !gear.install(new Address(0, Point.PORT), new ItemStack(Foom.CRYSTAL_TURRET.get()))
                            || !gear.install(new Address(0, Point.STARBOARD), new ItemStack(Foom.FIRE_TURRET.get()))
                            || !gear.install(new Address(1, Point.TOP), new ItemStack(Foom.RACKS.get(com.foom.equipment.WeaponRack.HEAVY).get()))
                            || !gear.install(new Address(2, Point.TOP), new ItemStack(Foom.CARGO_MODULE.get())))
                        throw new IllegalStateException("Equipment fixture");
                }
                if (n == 122) {
                    var gear = mount.equipment();
                    for (var side : java.util.List.of(Point.PORT, Point.STARBOARD, Point.TOP))
                        if (gear.remove(player, new Address(0, side)).isEmpty()) throw new IllegalStateException("Detach");
                    for (int i = 1; i < 3; i++) gear.remove(player, new Address(i, Point.TOP));
                    mount.setSaddle(ItemStack.EMPTY);
                }
                if (n == 127) {
                    mount.setDeltaMovement(0,.52,0);
                    server.overworld().broadcastEntityEvent(mount, CaterpillarAbilities.JUMP_PULSE);
                }
                if (n == 130) for (var pos : BlockPos.betweenClosed(new BlockPos(30,200,1), new BlockPos(43,200,13)))
                    server.overworld().setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
                if (n == 131) {
                    player.connection.teleport(mount.getX(),201,mount.getZ(),130,0);
                    player.startRiding(mount);
                    if (interfaceStudy()) {
                        var ammo = com.foom.equipment.TurretWeapon.of(Foom.CRYSTAL_TURRET.get()).ammo();
                        mount.equipment().refuelTurret(player,new Address(0,Point.PORT),new ItemStack(ammo));
                        mount.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION,1200));
                    }
                    mount.equipment().open(player);
                } else player.connection.teleport(36.3, n == 124 ? 203 : 201.55, n == 124 ? -4 : -.45, 0, 17);
                System.out.println("IND " + n + " " + element + " " + palette + " " + mount.genome().mutations());
                ready = true;
            });
            return;
        }
        if (!ready) return;
        if (n == 125 || n == 126 || n == 130) server.execute(() -> {
            var mount = mounts.get(3);
            mount.move(net.minecraft.world.entity.MoverType.SELF,
                    new net.minecraft.world.phys.Vec3(n == 126 ? -.11 : -.04, 0, -.024));
            mount.setOnGround(true);
            if (n == 126) mount.setStaminaState(100 | CaterpillarStamina.SPRINTING);
        });
        if (++frame < (shot == 0 ? 85 : n == 127 ? 7 : n >= 121 ? 19 : 8)) return;
        var local = mc.level.getEntity(mounts.get(3).getId());
        if (local instanceof Caterpillar f) {
            if (n == 125 || n == 126) f.setOnGround(true);
            if (n == 129 && (f.tickCount + Math.floorMod(f.getId(), 31)) % 83 != 3 && frame < 110) return;
            var m = CaterpillarMotion.sample(f,1);
            System.out.println("POSE " + n + " " + f.genome().element() + " " + f.getVariant()
                    + " traits=" + f.getVisualTraitMask() + " step=" + m.footfall() + " run=" + m.run()
                    + " swim=" + m.swim() + " rest=" + m.rest() + " airborne=" + !f.onGround());
        }
        ready = false;
        Screenshot.grab(mc.gameDirectory, interfaceStudy() ? "ui-0.png" : "ind-" + n + ".png", mc.getMainRenderTarget(), result -> mc.execute(() -> {
            if (++shot == (before ? BEFORE.length : 132)) mc.stop();
            else frame = 0;
        }));
    }

    private static void armament(Minecraft mc, net.minecraft.server.MinecraftServer server, java.util.UUID id) {
        if (frame == 0) {
            frame++;
            int index = shot;
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(id);
                if (index == 0) {
                    setup(player);
                    var racks = com.foom.equipment.WeaponRack.values();
                    var guns = java.util.List.of(Foom.CRYSTAL_TURRET.get(), Foom.WATER_TURRET.get(),
                            Foom.FIRE_TURRET.get(), Foom.EARTH_TURRET.get());
                    for (int i = 0; i < mounts.size(); i++) {
                        var mount = mounts.get(i);
                        mount.setSaddle(new ItemStack(Items.SADDLE));
                        for (int s = 0; s < 3; s++) {
                            var rack = racks[s == 0 ? i : s == 1 ? 4 : (i + 2) % racks.length];
                            var gear = mount.equipment();
                            if (!gear.install(new Address(s, Point.TOP), new ItemStack(Foom.RACKS.get(rack).get())))
                                throw new IllegalStateException("Rack fixture " + rack);
                            for (var point : java.util.List.of(Point.PORT, Point.STARBOARD)) {
                                if (rack.socket(point, false) == com.foom.equipment.WeaponRack.Size.MEDIUM
                                        && !gear.install(new Address(s, point),
                                        new ItemStack(guns.get((i + s + point.ordinal()) % guns.size()))))
                                    throw new IllegalStateException("Socket fixture " + point);
                            }
                        }
                    }
                }
                if (index < 7) player.connection.teleport(index * 12 + .25, 201.55, .4, 0, 21);
                else {
                    var mount = mounts.get(4);
                    player.connection.teleport(mount.getX(), 201, mount.getZ(), 130, 0);
                    mount.tame(player);
                    player.startRiding(mount);
                    mount.equipment().open(player);
                }
                ready = true;
            });
            return;
        }
        if (!ready || ++frame < (shot == 0 ? 85 : 35)) return;
        ready = false;
        Screenshot.grab(mc.gameDirectory, "rack-" + shot + ".png", mc.getMainRenderTarget(), result -> mc.execute(() -> {
            System.out.println(result.getString());
            if (++shot == 8) mc.stop();
            else frame = 0;
        }));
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
            for (int j=0;j<mount.getSegmentCount();j++) {
                var item = new ItemStack(gear.get((i+j)%gear.size()));
                var address = new Address(j, Point.TOP);
                boolean installed = item.getItem() instanceof com.foom.item.CrystalTurretItem
                        ? mount.equipment().equipTurret(address, item, 0) : mount.equipment().install(address, item);
                System.out.println("V4 install " + i + "/" + j + " " + installed);
            }
        }
    }

    private static final java.util.List<Caterpillar> mounts = new java.util.ArrayList<>();
}
