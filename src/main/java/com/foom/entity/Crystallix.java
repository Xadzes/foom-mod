package com.foom.entity;

import com.foom.FoomSounds.Voice;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import com.foom.contract.ContractManager;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.util.RandomSource;
import com.foom.economy.FoomEconomy;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.storage.loot.LootTable;

public final class Crystallix extends Monster {
    public static final float HEAD_WIDTH = 1.05F;
    public static final float HEAD_HEIGHT = 1.15F;
    private static final int ATTACK_COOLDOWN_TICKS = 60;
    private static final int SHOT_INTERVAL = 40;
    private static final int ATTACK_ANIMATION_LENGTH = 8;
    private static final byte ATTACK_EVENT = 80;
    private static final ResourceKey<LootTable> RANGED_LOOT =
            ResourceKey.create(Registries.LOOT_TABLE, FoomEconomy.id("entities/crystallix_ranged"));
    private static final EntityDataAccessor<Boolean> RANGED =
            SynchedEntityData.defineId(Crystallix.class, EntityDataSerializers.BOOLEAN);
    private int attackCooldown;
    private long nextShotTick;
    private int attackAnimationTicks;
    private int plannedNaturalPackSize = 1;
    private UUID ambushContract;
    private UUID ambushOwner;
    private UUID ambushMount;
    private long ambushExpires;

    private Voice voice() { return getVariant() == CrystallixVariant.RANGED ? Voice.RANGED : Voice.MELEE; }
    @Override protected SoundEvent getAmbientSound() { return voice().ambient.get(); }
    @Override public int getAmbientSoundInterval() { return 240; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return voice().hurt.get(); }
    @Override protected SoundEvent getDeathSound() { return voice().death.get(); }

    public static List<CrystallixVariant> packVariants(int size, RandomSource random) {
        var pack = CrystallixPack.roll(size, random);
        List<CrystallixVariant> variants = new ArrayList<>(size);
        for (int index = 0; index < size; index++) {
            variants.add(pack.next());
        }
        return List.copyOf(variants);
    }

    public void prepareAmbush(CrystallixVariant variant, UUID contract, UUID owner, UUID mount, long expiry) {
        setVariant(variant);
        ambushContract = contract;
        ambushOwner = owner;
        ambushMount = mount;
        ambushExpires = expiry;
    }

    public UUID ambushOwner() {
        return ambushOwner;
    }

    public boolean belongsToAmbush(UUID contract) {
        return contract.equals(ambushContract);
    }

    public Crystallix(EntityType<? extends Crystallix> type, Level level) {
        super(type, level);
        xpReward = 8;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(RANGED, false);
    }

    public CrystallixVariant getVariant() {
        return entityData.get(RANGED) ? CrystallixVariant.RANGED : CrystallixVariant.MELEE;
    }

    private void setVariant(CrystallixVariant variant) {
        entityData.set(RANGED, variant == CrystallixVariant.RANGED);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(variant.maxHealth());
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(variant.movementSpeed());
        if (getHealth() > getMaxHealth()) {
            setHealth(getMaxHealth());
        }
    }

    public void setPlannedNaturalPackSize(int size) {
        plannedNaturalPackSize = Mth.clamp(size, 1, 3);
    }

    @Override
    @Nullable
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType reason, @Nullable SpawnGroupData data) {
        SpawnGroupData inherited = super.finalizeSpawn(level, difficulty, reason, data);
        if (reason != MobSpawnType.NATURAL) {
            return inherited;
        }
        CrystallixPack pack = inherited instanceof CrystallixPack previous
                ? previous : CrystallixPack.roll(plannedNaturalPackSize, random);
        setVariant(pack.next());
        return pack;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Variant", getVariant().id());
        if (ambushContract != null) {
            tag.putUUID("AmbushContract", ambushContract);
            tag.putUUID("AmbushOwner", ambushOwner);
            tag.putUUID("AmbushMount", ambushMount);
            tag.putLong("AmbushExpires", ambushExpires);
        }
        long remaining = nextShotTick - level().getGameTime();
        if (remaining > 0) {
            tag.putInt("ShotCooldown", (int) remaining);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setVariant(CrystallixVariant.byId(tag.getString("Variant")));
        if (tag.hasUUID("AmbushContract") && tag.hasUUID("AmbushOwner") && tag.hasUUID("AmbushMount")) {
            ambushContract = tag.getUUID("AmbushContract");
            ambushOwner = tag.getUUID("AmbushOwner");
            ambushMount = tag.getUUID("AmbushMount");
            ambushExpires = tag.getLong("AmbushExpires");
        }
        nextShotTick = level().getGameTime() + Mth.clamp(tag.getInt("ShotCooldown"), 0, SHOT_INTERVAL);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, CrystallixVariant.MELEE.maxHealth())
                .add(Attributes.MOVEMENT_SPEED, CrystallixVariant.MELEE.movementSpeed())
                .add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.FOLLOW_RANGE, 25.0)
                .add(Attributes.ATTACK_KNOCKBACK, 0.35);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0, false) {
            @Override
            public boolean canUse() {
                return getVariant() == CrystallixVariant.MELEE && isCombatTarget(getTarget()) && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return getVariant() == CrystallixVariant.MELEE && isCombatTarget(getTarget())
                        && super.canContinueToUse();
            }
        });
        goalSelector.addGoal(1, new CrystallixRangedGoal(this));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false,
                this::isCombatTarget) {
            @Override
            public boolean canUse() {
                return ambushContract == null && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return ambushContract == null && isCombatTarget(getTarget()) && super.canContinueToUse();
            }
        });
    }

    boolean isCombatTarget(@Nullable LivingEntity target) {
        return target != null && !isCrystallix(target) && target.isAlive() && canAttack(target)
                && (ambushContract != null || CaterpillarTargets.visibleToCrystallix(this, target, getAttributeValue(Attributes.FOLLOW_RANGE)));
    }

    static boolean isCrystallix(Entity entity) {
        return entity instanceof Crystallix || entity instanceof FlyingCrystallix;
    }

    @Override
    public void tick() {
        super.tick();
        if (ambushContract != null && level() instanceof ServerLevel server && tickCount % 10 == 0) {
            updateAmbushTarget(server);
        }
        if (!level().isClientSide() && attackCooldown > 0) {
            attackCooldown--;
        }
        if (attackAnimationTicks > 0) {
            attackAnimationTicks--;
        }
    }

    private void updateAmbushTarget(ServerLevel server) {
        if (server.getGameTime() >= ambushExpires
                || !ContractManager.activeAmbush(server, ambushOwner, ambushContract, getUUID())) {
            discard();
            return;
        }
        var owner = server.getServer().getPlayerList().getPlayer(ambushOwner);
        if (owner == null || owner.level() != server || owner.distanceToSqr(this) > 64 * 64) {
            discard();
            return;
        }
        if (server.getEntity(ambushMount) instanceof Caterpillar cargo && inAmbushRange(cargo)) {
            setTarget(cargo);
            return;
        }
        Caterpillar ally = server.getEntitiesOfClass(Caterpillar.class, getBoundingBox().inflate(24),
                        mount -> ambushOwner.equals(mount.getOwnerUUID()) && inAmbushRange(mount))
                .stream().min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        setTarget(ally != null ? ally : inAmbushRange(owner) ? owner : null);
    }

    private boolean inAmbushRange(LivingEntity candidate) {
        return isCombatTarget(candidate) && distanceToSqr(candidate) <= 32 * 32
                && CaterpillarTargets.visibleToCrystallix(this, candidate, 32);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        if (getVariant() != CrystallixVariant.MELEE || attackCooldown > 0 || isCrystallix(target)) {
            return false;
        }
        boolean hit = super.doHurtTarget(target);
        if (hit) {
            attackCooldown = ATTACK_COOLDOWN_TICKS;
            level().broadcastEntityEvent(this, ATTACK_EVENT);
            playSound(voice().action.get(), .55F, getVoicePitch());
        }
        return hit;
    }

    boolean tryShoot(LivingEntity target) {
        if (!(level() instanceof ServerLevel server) || getVariant() != CrystallixVariant.RANGED
                || server.getGameTime() < nextShotTick || !isCombatTarget(target)) {
            return false;
        }
        double distance = distanceToSqr(target);
        if (distance < CrystallixRangedGoal.MIN_RANGE * CrystallixRangedGoal.MIN_RANGE
                || distance > CrystallixRangedGoal.MAX_RANGE * CrystallixRangedGoal.MAX_RANGE
                || !getSensing().hasLineOfSight(target)) {
            return false;
        }
        Vec3 origin = getEyePosition();
        Vec3 destination = target.getBoundingBox().getCenter();
        if (server.clip(new ClipContext(origin, destination, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) {
            return false;
        }
        if (!CrystallixShard.fireHostile(server, this, target, origin)) {
            return false;
        }
        nextShotTick = server.getGameTime() + SHOT_INTERVAL;
        server.broadcastEntityEvent(this, ATTACK_EVENT);
        playSound(voice().action.get(), .6F, getVoicePitch());
        return true;
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == ATTACK_EVENT) {
            attackAnimationTicks = ATTACK_ANIMATION_LENGTH;
        } else {
            super.handleEntityEvent(event);
        }
    }

    public float getAttackAnimation(float partialTick) {
        return attackAnimationTicks == 0 ? 0.0F
                : Mth.sin(Mth.PI * (ATTACK_ANIMATION_LENGTH - attackAnimationTicks + partialTick)
                        / ATTACK_ANIMATION_LENGTH);
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        return getVariant() == CrystallixVariant.RANGED ? RANGED_LOOT : super.getDefaultLootTable();
    }
}
