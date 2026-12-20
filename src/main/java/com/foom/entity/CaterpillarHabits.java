package com.foom.entity;

import com.foom.Foom;
import com.foom.FoomSounds;
import com.foom.economy.FoomEconomy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.particles.ParticleTypes;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ExplosionEvent;

@EventBusSubscriber(modid = Foom.MOD_ID)
public final class CaterpillarHabits extends Goal {
    public enum Temperament { CALM, CURIOUS, AFFECTIONATE, PLAYFUL, CAUTIOUS }
    public enum Action {
        NONE(0), SLEEP(260), STRETCH(42), SCRATCH_SIDE(36), SCRATCH_HEAD(32), CLEAN_ANTENNAE(38),
        SHAKE_OFF(22), PEBBLE(80), GREET(52), INSPECT(36), ALERT(22), CHASE(54), NUZZLE_OWNER(48),
        YAWN(47,4), CURIOUS(42,8), REJOICE(36,4), SNEEZE(31,8), SHY(44,7),
        GRUMBLE(34,6), SNIFF(58,22), CURL(204,24), BEG(55,10);

        public final int duration;
        public final int voiceTick;
        Action(int duration) { this(duration,-1); }
        Action(int duration,int voiceTick) { this.duration = duration; this.voiceTick=voiceTick; }
        private static final Action[] ALL = values();
        static Action byId(int id) { return ALL[id]; }
    }

    private final Caterpillar mount;
    private long nextChoice, nextSafetyCheck, nextBreath;
    private int stationaryTicks;
    private boolean wasWet;
    private boolean wasSandy;
    private Caterpillar partner;
    private Player focus;
    private long nextReaction, awaySince=-1;
    private boolean voiced, sneezed;

    CaterpillarHabits(Caterpillar mount) {
        this.mount = mount;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    Temperament temperament() {
        return Temperament.values()[Math.floorMod(mount.getUUID().hashCode(), Temperament.values().length)];
    }

    static void save(Caterpillar mount, CompoundTag tag) {
        tag.putString("Temperament", mount.temperament().name());
    }

    static void load(Caterpillar mount, CompoundTag tag) {
        try {
            mount.setTemperament(Temperament.valueOf(tag.getString("Temperament")));
        } catch (IllegalArgumentException ignored) {
            mount.setTemperament(mount.habits().temperament());
        }
    }

    private boolean free() {
        return mount.isAlive() && mount.onGround() && !mount.isInLiquid() && !mount.isOnFire()
                && !mount.isVehicle() && !mount.isLeashed() && !mount.isOrderedToSit() && !mount.isInLove()
                && mount.hurtTime == 0 && !mount.hasContractCargo()
                && mount.pettingAge(0) >= Caterpillar.PETTING_TICKS && !mount.defense().hasThreat()
                && !mount.abilities().busy() && !mount.areHornsCharged() && mount.getTarget() == null
                && (mount.getOwner() == null || mount.distanceToSqr(mount.getOwner()) <= 100);
    }

    void observe(ServerLevel level) {
        long now = level.getGameTime();
        boolean wet = mount.isInWaterRainOrBubble();
        boolean sandy = mount.onGround() && (now % 8 == 0
                ? mount.getBlockStateOn().is(BlockTags.SAND) : wasSandy);
        if (mount.position().distanceToSqr(mount.xo, mount.yo, mount.zo) < 0.0004 && free()) {
            stationaryTicks = Math.min(stationaryTicks + 1, 200);
        } else {
            stationaryTicks = 0;
        }
        if (mount.habit() != Action.NONE && !free()) interrupt(false);
        if ((mount.habit() == Action.SLEEP || mount.habit()==Action.CURL) && stationaryTicks == 0) interrupt(false);
        if ((mount.tickCount + mount.getId()) % 12 == 0) react(level,now);
        if ((wasWet && !wet || wasSandy && !sandy && mount.onGround()) && free() && mount.habit() == Action.NONE) {
            begin(Action.SHAKE_OFF);
        }
        wasWet = wet;
        wasSandy = sandy;
        if (mount.habit() != Action.NONE && now >= nextSafetyCheck) {
            nextSafetyCheck = now + 6;
            if (danger()) interrupt(false);
        }
    }

    private static boolean treat(Player player) {
        return player.isHolding(FoomEconomy.LIVING_FOLIAGE.get()) || player.isHolding(FoomEconomy.LIFE_BUD.get());
    }

    private void react(ServerLevel level,long now) {
        var owner=mount.getOwner();
        if (mount.isTame() && (owner==null || mount.distanceToSqr(owner)>144)) {
            if (awaySince<0) awaySince=now;
            return;
        }
        if (owner instanceof Player player && awaySince>=0 && mount.distanceToSqr(player)<25) {
            if (now-awaySince>=60 && free() && !player.isSpectator() && !danger()
                    && CaterpillarTargets.clear(mount,mount.getEyePosition(),player)) {
                interrupt(false);
                focus=player;
                begin(Action.REJOICE);
                nextReaction=now+180;
            }
            awaySince=-1;
        }
        if (now<nextReaction || stationaryTicks<12 || mount.habit()!=Action.NONE || !free()) return;
        nextReaction=now+40;
        Player player=owner instanceof Player p ? p : level.getNearestPlayer(mount,4);
        if (player==null || player.isSpectator() || mount.distanceToSqr(player)>20 ||
                !CaterpillarTargets.clear(mount,mount.getEyePosition(),player) || danger()) return;
        Action reaction;
        if (treat(player)) reaction=Action.BEG;
        else if (player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty()) return;
        else if (mount.distanceToSqr(player)<5 && mount.temperament()==Temperament.CAUTIOUS) reaction=Action.SHY;
        else reaction=Action.CURIOUS;
        focus=player;
        begin(reaction);
        nextReaction=now+200+mount.getRandom().nextInt(140);
    }

    @SubscribeEvent
    public static void reactToExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel)) return;
        for (var entity : event.getAffectedEntities()) {
            if (entity instanceof Caterpillar foom && !(foom instanceof BoneGuardianFoom) && !foom.isNoAi()) {
                var habits = foom.habits();
                habits.interrupt(false);
                if (habits.free()) habits.begin(Action.ALERT);
            }
        }
    }

    void interrupt(boolean calmly) {
        Action old = mount.habit();
        if (old == Action.NONE) return;
        focus=null;
        mount.setHabit(calmly && old == Action.SLEEP && free() ? Action.STRETCH : Action.NONE);
        mount.getNavigation().stop();
        nextChoice = mount.level().getGameTime() + 100 + mount.getRandom().nextInt(180);
        if (partner != null) {
            Caterpillar other = partner;
            partner = null;
            other.habits().partner = null;
            other.habits().interrupt(false);
        }
    }

    private boolean danger() {
        Vec3 center = mount.getBoundingBox().getCenter();
        return CaterpillarTargets.nearby(mount, center, mount.temperament() == Temperament.CAUTIOUS ? 8 : 6)
                .stream().anyMatch(enemy -> CaterpillarTargets.clear(mount, center, enemy));
    }

    @Override
    public boolean canUse() {
        if (!free()) return false;
        if (mount.habit() != Action.NONE) return true;
        long now = mount.level().getGameTime();
        if (now < nextChoice) return false;
        nextChoice = now + 100 + mount.getRandom().nextInt(220);
        if (stationaryTicks < 22 || danger()) return false;
        choose();
        return mount.habit() != Action.NONE;
    }

    private void choose() {
        var random = mount.getRandom();
        Temperament personality = mount.temperament();
        int roll = random.nextInt(100);
        if (mount.level().isThundering() || personality == Temperament.CAUTIOUS && roll < 34) {
            begin(!mount.level().isThundering() && random.nextBoolean() ? Action.SHY : Action.ALERT);
        } else if (mount.getOwner() instanceof net.minecraft.world.entity.player.Player owner && !owner.isSpectator()
                && roll < (personality == Temperament.AFFECTIONATE ? 30 : 6)
                && mount.distanceToSqr(owner) <= 25 && CaterpillarTargets.clear(mount, mount.getEyePosition(), owner)) {
            begin(Action.NUZZLE_OWNER);
        } else if (!wasWet && stationaryTicks > 110 && roll < (personality == Temperament.CALM ? 63 : 28)) {
            begin(random.nextBoolean() && canCurl() ? Action.CURL : Action.SLEEP);
        } else if (roll>=90 && random.nextBoolean()) {
            begin(Action.SNEEZE);
        } else if (roll>=80 && roll<90 && random.nextBoolean()) {
            begin(Action.GRUMBLE);
        } else if (roll >= 70 && roll < 80 && random.nextBoolean()) {
            begin(Action.YAWN);
        } else if (!wasWet && roll < (personality == Temperament.CURIOUS || personality == Temperament.PLAYFUL ? 65 : 42)
                && safeForwardGround()) {
            begin(Action.PEBBLE);
        } else if (roll < (personality == Temperament.PLAYFUL || personality == Temperament.AFFECTIONATE ? 89 : 70)
                && greet()) {
            return;
        } else if (roll >= 90 && mount.genome().supports(CaterpillarAbility.FRONT_CLAWS)) {
            begin(Action.SCRATCH_HEAD);
        } else if (roll >= 80 && besideSurface()) {
            begin(Action.SCRATCH_SIDE);
        } else if (roll >= 56) {
            begin(Action.CLEAN_ANTENNAE);
        } else {
            begin(Action.INSPECT);
        }
    }

    private boolean canCurl() {
        return mount.getSegmentCount()>=3 && !mount.isSaddled() && !mount.equipment().hasVisualItems()
                && curlClear(1);
    }

    private boolean curlClear(float amount) {
        for(int i=0;i<mount.getSegmentCount();i++){
            if(mount.getCargoModuleType(i)!=null) return false;
            Vec3 point=CaterpillarBody.coil(mount,i,amount);
            var box=mount.segmentBounds(i);
            var moved=box.move(point.x-box.getCenter().x,point.y-box.minY,point.z-box.getCenter().z).deflate(.005);
            var world=mount.level();
            if(!world.hasChunksAt(BlockPos.containing(moved.minX,moved.minY-1,moved.minZ),
                    BlockPos.containing(moved.maxX,moved.maxY,moved.maxZ))
                    || !world.getBlockState(BlockPos.containing(point.add(0,-.1,0))).isFaceSturdy(world,
                    BlockPos.containing(point.add(0,-.1,0)),Direction.UP)
                    || world.getBlockCollisions(mount,moved).iterator().hasNext()) return false;
        }
        return true;
    }

    private void sneeze(ServerLevel level) {
        var type=switch(mount.genome().element()) {
            case FIRE -> ParticleTypes.SMALL_FLAME;
            case WATER -> ParticleTypes.SPLASH;
            case EARTH -> new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK,
                    net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState());
            case ICE -> ParticleTypes.SNOWFLAKE;
            case LIGHTNING -> ParticleTypes.ELECTRIC_SPARK;
            case DARKNESS -> ParticleTypes.PORTAL;
            case ETHER -> ParticleTypes.WITCH;
            case LIGHT -> ParticleTypes.END_ROD;
            default -> ParticleTypes.CLOUD;
        };
        var forward=Vec3.directionFromRotation(12,mount.getYHeadRot());
        var origin=mount.getEyePosition().add(forward.scale(.48*mount.getBbWidth()));
        for (int i=0;i<3;i++) {
            var point=origin.add(forward.scale(i*.35));
            level.sendParticles(type,point.x,point.y,point.z,3,.05+i*.07,.06,.05+i*.07,.035);
        }
    }

    private boolean besideSurface() {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos pos = mount.blockPosition().relative(direction, 2);
            if (!mount.level().hasChunkAt(pos)) continue;
            var state = mount.level().getBlockState(pos);
            if (!state.hasBlockEntity() && (state.is(BlockTags.LOGS) || state.isFaceSturdy(mount.level(), pos, direction.getOpposite()))) {
                mount.getLookControl().setLookAt(mount.getX() + direction.getStepZ(), mount.getEyeY(),
                        mount.getZ() - direction.getStepX());
                return true;
            }
        }
        return false;
    }

    private boolean safeForwardGround() {
        return safeGround(Vec3.directionFromRotation(0, mount.getYRot()));
    }

    private boolean safeGround(Vec3 forward) {
        for (int distance = 1; distance <= 4; distance++) {
            BlockPos pos = BlockPos.containing(mount.position().add(forward.scale(distance)).add(0, 0.1, 0));
            if (!mount.level().hasChunkAt(pos) || !mount.level().getFluidState(pos).isEmpty()
                    || !mount.level().getBlockState(pos).getCollisionShape(mount.level(), pos).isEmpty()
                    || !mount.level().getBlockState(pos.below()).isFaceSturdy(mount.level(), pos.below(), Direction.UP)
                    || mount.level().getBlockState(pos.below()).is(BlockTags.FIRE)
                    || mount.level().getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)) return false;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos edge = pos.relative(side);
                if (!mount.level().hasChunkAt(edge) || !mount.level().getFluidState(edge).isEmpty()
                        || !mount.level().getFluidState(edge.below()).isEmpty()
                        || mount.level().getBlockState(edge.below()).isAir()) return false;
            }
        }
        return true;
    }

    private boolean greet() {
        for (Caterpillar other : mount.level().getEntitiesOfClass(Caterpillar.class, mount.getBoundingBox().inflate(3),
                ally -> ally != mount && !ally.isNoAi() && !ally.isDancing() && !(ally instanceof BoneGuardianFoom) && ally.habit() == Action.NONE
                        && java.util.Objects.equals(mount.getOwnerUUID(), ally.getOwnerUUID()) && ally.habits().free()
                        && ally.habits().stationaryTicks >= 22 && mount.distanceToSqr(ally) < 16)) {
            if (!CaterpillarTargets.clear(mount, mount.getEyePosition(), other)) continue;
            Action action = mount.getRandom().nextInt(9) == 0 && safeForwardGround()
                    && other.habits().safeForwardGround() ? Action.CHASE :
                    Math.abs(other.getY()-mount.getY())<.6 && mount.getRandom().nextBoolean() ? Action.SNIFF : Action.GREET;
            partner = other;
            other.habits().partner = mount;
            begin(action);
            other.habits().begin(action);
            return true;
        }
        return false;
    }

    private void begin(Action action) {
        voiced=sneezed=false;
        mount.setHabit(action);
        mount.getNavigation().stop();
        nextBreath = mount.level().getGameTime() + 35;
        if (action == Action.INSPECT || action == Action.PEBBLE) {
            Vec3 ahead = mount.position().add(Vec3.directionFromRotation(0, mount.getYRot()).scale(2));
            if (action == Action.PEBBLE) mount.setPebble(BlockPos.containing(ahead.add(0, 0.15, 0)));
            mount.getLookControl().setLookAt(ahead.x, ahead.y + 0.3, ahead.z);
        }
    }

    @Override
    public boolean canContinueToUse() { return mount.habit() != Action.NONE && free(); }

    @Override
    public void stop() {
        interrupt(false);
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override
    public void tick() {
        Action action = mount.habit();
        float age = mount.habitAge(0);
        if (age >= action.duration) {
            interrupt(true);
            return;
        }
        if (focus!=null) {
            if (!focus.isAlive() || focus.level()!=mount.level() || focus.isSpectator() || mount.distanceToSqr(focus)>36
                    || action==Action.BEG && !treat(focus)
                    || action==Action.CURIOUS && focus.getMainHandItem().isEmpty() && focus.getOffhandItem().isEmpty()) {
                interrupt(false);
                return;
            }
            mount.getLookControl().setLookAt(focus,30,20);
        }
        if (action==Action.SNIFF) {
            if (partner==null || partner.isRemoved() || partner.level()!=mount.level() || partner.habit()!=action
                    || mount.distanceToSqr(partner)>16 || !partner.habits().free()) {
                interrupt(false);
                return;
            }
            mount.getLookControl().setLookAt(partner,40,20);
            double gap=mount.distanceTo(partner)-(mount.getBbWidth()+partner.getBbWidth())*.5;
            Vec3 toward=partner.position().subtract(mount.position()).multiply(1,0,1).normalize();
            float aim=(float)Math.toDegrees(Math.atan2(-toward.x,toward.z));
            mount.setYRot(net.minecraft.util.Mth.approachDegrees(mount.getYRot(),aim,12));
            mount.setYBodyRot(mount.getYRot());
            if (gap>.32 && age<23) {
                if (mount.getNavigation().isDone() && safeGround(toward)) {
                    Vec3 step=mount.position().add(toward.scale(gap*.5));
                    mount.getNavigation().moveTo(step.x,step.y,step.z,.7);
                }
            } else mount.getNavigation().stop();
        }
        if (action.voiceTick>=0 && !voiced && age>=action.voiceTick) {
            voiced=true;
            mount.playSound(FoomSounds.habit(action),action==Action.SNEEZE?.55F:.34F,FoomGesture.voice(mount));
        }
        if (action==Action.SNEEZE && age>=15 && !sneezed) {
            sneezed=true;
            sneeze((ServerLevel)mount.level());
        }
        if (action==Action.CURL && (mount.isSaddled() || mount.equipment().hasVisualItems()
                || (age<=32 || age>=action.duration-32 || (int)age%10==0) && !curlClear(FoomGesture.curl(age)))) {
            interrupt(false);
            return;
        }
        if (action == Action.SLEEP && mount.level().getGameTime() >= nextBreath) {
            nextBreath += 82;
            mount.playSound(FoomSounds.SLEEP.get(), 0.14F, FoomGesture.voice(mount));
        } else if ((action == Action.GREET || action == Action.CHASE) && partner != null) {
            mount.getLookControl().setLookAt(partner);
            Vec3 facing = partner.position().subtract(mount.position()).multiply(1, 0, 1).normalize();
            if (action == Action.CHASE && age == 10 && mount.getId() > partner.getId() && safeGround(facing.scale(-1))) {
                Vec3 step = mount.position().subtract(facing.scale(1.4));
                mount.getNavigation().moveTo(step.x, step.y, step.z, 0.9);
            } else if (age == (action == Action.CHASE ? 21 : 12) && mount.getId() < partner.getId()
                    && mount.distanceToSqr(partner) > 7 && safeGround(facing)) {
                Vec3 step = mount.position().add(facing.scale(1.2));
                mount.getNavigation().moveTo(step.x, step.y, step.z, 0.8);
            }
        } else if (action == Action.NUZZLE_OWNER && mount.getOwner() instanceof net.minecraft.world.entity.player.Player owner) {
            double distance = mount.distanceToSqr(owner);
            if (owner.isPassenger() || distance > 25) {
                interrupt(false);
                return;
            }
            mount.getLookControl().setLookAt(owner);
            if (age == 8 && distance > 8) {
                Vec3 facing = owner.position().subtract(mount.position()).multiply(1, 0, 1).normalize();
                if (safeGround(facing)) {
                    Vec3 step = mount.position().add(facing.scale(Math.min(1.4, Math.sqrt(distance) - 2.5)));
                    mount.getNavigation().moveTo(step.x, step.y, step.z, 0.72);
                }
            }
            if (age == 23 && distance < 12) mount.playPurr();
        } else if (action == Action.PEBBLE && age == 34 && safeForwardGround()) {
            Vec3 step = mount.position().add(Vec3.directionFromRotation(0, mount.getYRot()).scale(2));
            mount.getNavigation().moveTo(step.x, step.y, step.z, 0.72);
        }
    }
}
