package com.foom.entity;

import java.util.List;
import java.util.Set;

import com.foom.Foom;
import com.foom.FoomSounds;
import com.foom.equipment.EquipmentLayout.Address;
import com.foom.equipment.EquipmentLayout.Point;
import com.foom.item.CargoModuleItem.Type;
import com.foom.item.FoomUpgradeItem.Upgrade;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HasCustomInventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

public class Caterpillar extends TamableAnimal implements HasCustomInventoryScreen, net.minecraft.world.entity.PlayerRideableJumping {
    public static final float MODEL_SCALE = 2.0F;
    public static final float HEAD_WIDTH = 1.98F;
    public static final float HEAD_HEIGHT = 1.875F;
    public static final int MIN_BODY_SEGMENTS = 3;
    public static final int MAX_BODY_SEGMENTS = 5;
    public static final int PETTING_TICKS = 55;
    private static final float[] SEGMENT_SCALES = {0.96F, 0.84F, 0.80F, 0.77F, 0.74F, 0.72F};
    private static final double[] SEGMENT_DISTANCES = {1.62, 3.24, 4.72, 6.15, 7.53, 8.88};
    private static final double BASE_SPEED = 0.22;
    private static final float CLIMB_HEIGHT = 2.0F;
    private static final int MIN_AMBIENT_INTERVAL = 15 * 20;
    private static final int MAX_AMBIENT_INTERVAL = 35 * 20;
    private static final int MIN_STEP_INTERVAL = 12;
    private static final EntityDataAccessor<Boolean> SADDLED =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> MODULE_TYPES =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<CompoundTag> EQUIPMENT_VISUALS =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<String> VARIANT =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> SEGMENT_COUNT =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MAX_SEGMENTS =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> VISUAL_TRAITS =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> HORNS_CHARGED =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> EYE_SHAPE =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<CompoundTag> GENOME =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Byte> MOOD =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> PETTING_STARTED =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Boolean> CAMOUFLAGED =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DIGGING_ENABLED =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> HABIT =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> STAMINA =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> EXHAUSTED_AT =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Byte> SPRING_PHASE =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> HABIT_STARTED =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Byte> TEMPERAMENT =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<BlockPos> PEBBLE =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.BLOCK_POS);

    private final CaterpillarTrail trail = new CaterpillarTrail(this);
    private final CaterpillarPart[] bodyParts = new CaterpillarPart[bodyCapacity()];
    private final CaterpillarMovement movement = new CaterpillarMovement(this);
    private final CaterpillarVegetation vegetation = new CaterpillarVegetation();
    private final CaterpillarVehicleSync vehicleSync = new CaterpillarVehicleSync();
    private ItemStack saddle = ItemStack.EMPTY;
    private final CaterpillarEquipment equipment = new CaterpillarEquipment(this);
    private final CaterpillarWeaponController weaponController = new CaterpillarWeaponController(this);
    private final CaterpillarDefense defense = new CaterpillarDefense(this);
    private final CaterpillarMood.State mood = new CaterpillarMood.State();
    private final CaterpillarAbilities abilities = new CaterpillarAbilities(this);
    private final CaterpillarStamina stamina = new CaterpillarStamina(this);
    private final CaterpillarDigging digging = new CaterpillarDigging();
    private CaterpillarHabits habits;
    private Vec3 autonomousFlightInput;
    private boolean guardianPending;
    private boolean applyingCheckedMovement;
    private boolean appearanceInitialized;
    private CaterpillarGenome genome = CaterpillarGenome.LEGACY;
    private int pendingNaturalPackSize;
    private long nextAmbientSoundTime;
    private long lastPurrTime = -100;
    private long nextStepSoundTime;
    private Vec3 movementStart = Vec3.ZERO;
    private boolean groundedAtMovementStart;

    public Caterpillar(EntityType<? extends Caterpillar> type, Level level) {
        super(type, level);
        for (int segment = 0; segment < bodyParts.length; segment++) {
            bodyParts[segment] = new CaterpillarPart(this, segment);
        }
        // Allocate consecutive IDs so the client can derive each segment's ID from the parent.
        setId(ENTITY_COUNTER.getAndAdd(bodyParts.length + 1) + 1);
    }

    public static float segmentScale(int segment) {
        return SEGMENT_SCALES[segment];
    }

    static double segmentDistance(int segment) {
        return SEGMENT_DISTANCES[segment];
    }

    public int bodyCapacity() {
        return MAX_BODY_SEGMENTS;
    }

    public boolean supportsCargo() {
        return true;
    }

    int minimumBodySegments() {
        return MIN_BODY_SEGMENTS;
    }

    public float segmentSize(int segment) {
        return segmentScale(segment) * bodyScale();
    }

    double segmentSpacing(int segment) {
        return segmentDistance(segment) * bodyScale() * genome().body().length;
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        for (int segment = 0; segment < bodyParts.length; segment++) {
            bodyParts[segment].setId(id + segment + 1);
        }
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        // NeoForge tracks these IDs when the parent is added. Only the current segments have active hitboxes.
        return bodyParts;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes()
                .add(Attributes.MAX_HEALTH, 16.0)
                .add(Attributes.MOVEMENT_SPEED, BASE_SPEED)
                .add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(net.neoforged.neoforge.common.NeoForgeMod.SWIM_SPEED)
                .add(Attributes.FOLLOW_RANGE, 24.0)
                .add(Attributes.STEP_HEIGHT, CLIMB_HEIGHT);
    }

    public static AttributeSupplier.Builder guardianAttributes() {
        return createAttributes().add(Attributes.MAX_HEALTH, 60.0).add(Attributes.ARMOR, 12.0)
                .add(Attributes.MOVEMENT_SPEED, BASE_SPEED * 0.7).add(Attributes.ATTACK_DAMAGE, 7.0)
                .add(Attributes.FOLLOW_RANGE, 20.0);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new CaterpillarNavigation(this, level);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, SpawnGroupData group) {
        CaterpillarVariant variant = appearanceInitialized ? null : CaterpillarVariant.random(getRandom());
        int roll = getRandom().nextInt(10);
        int maxSegments = roll < 6 ? 3 : roll < 9 ? 4 : 5;
        setSegmentCounts(MIN_BODY_SEGMENTS, maxSegments);
        if (variant != null) {
            setAppearance(variant, CaterpillarAppearance.randomTraits(getRandom()));
            if (getType() == Foom.CATERPILLAR.get()
                    && (spawnType == MobSpawnType.NATURAL || spawnType == MobSpawnType.CHUNK_GENERATION)) {
                guardianPending = getRandom().nextInt(20) == 0;
                pendingNaturalPackSize = CaterpillarPack.roll(getRandom());
            }
            if (getType() == Foom.CATERPILLAR.get()) {
                setEyeShape(CaterpillarEyeShape.random(getRandom()));
                setGenome(CaterpillarGenome.random(getRandom()));
                setSegmentCounts(MIN_BODY_SEGMENTS, maxSegments);
                setHealth(getMaxHealth());
            }
        }
        return super.finalizeSpawn(level, difficulty, spawnType, group);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SADDLED, false);
        builder.define(MODULE_TYPES, 0);
        builder.define(EQUIPMENT_VISUALS, new CompoundTag());
        builder.define(VARIANT, CaterpillarVariant.FOREST.id());
        builder.define(SEGMENT_COUNT, minimumBodySegments());
        builder.define(MAX_SEGMENTS, minimumBodySegments());
        builder.define(VISUAL_TRAITS, 0);
        builder.define(HORNS_CHARGED, false);
        builder.define(EYE_SHAPE, CaterpillarEyeShape.ROUND.id());
        builder.define(GENOME, new CompoundTag());
        builder.define(MOOD, (byte) CaterpillarMood.NEUTRAL.ordinal());
        builder.define(PETTING_STARTED, -1L);
        builder.define(CAMOUFLAGED, false);
        builder.define(DIGGING_ENABLED, false);
        builder.define(HABIT, (byte) 0);
        builder.define(STAMINA, CaterpillarStamina.MAX);
        builder.define(EXHAUSTED_AT, -1L);
        builder.define(SPRING_PHASE, (byte) 0);
        builder.define(HABIT_STARTED, 0L);
        builder.define(TEMPERAMENT, (byte) -1);
        builder.define(PEBBLE, BlockPos.ZERO);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        CaterpillarSaveData.write(this, tag);
        if (guardianPending) {
            tag.putBoolean("GuardianPending", true);
        }
        if (pendingNaturalPackSize > 0) {
            tag.putInt("NaturalPackSize", pendingNaturalPackSize);
        }
        defense.save(tag);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        CaterpillarSaveData.read(this, tag);
        if (tag.contains("Health", net.minecraft.nbt.Tag.TAG_ANY_NUMERIC)) {
            setHealth(tag.getFloat("Health"));
        }
        guardianPending = !(this instanceof BoneGuardianFoom) && tag.getBoolean("GuardianPending");
        pendingNaturalPackSize = tag.getInt("NaturalPackSize");
        defense.load(tag);
    }

    public int getSegmentCount() {
        return entityData.get(SEGMENT_COUNT);
    }

    public int getMaxSegments() {
        return entityData.get(MAX_SEGMENTS);
    }

    void setSegmentCounts(int count, int maximum) {
        int fixed = genome().form().fixedSegments;
        if (fixed != 0) {
            entityData.set(MAX_SEGMENTS, fixed);
            entityData.set(SEGMENT_COUNT, fixed);
            return;
        }
        int minimum = minimumBodySegments();
        int max = Mth.clamp(maximum, minimum, bodyCapacity());
        entityData.set(MAX_SEGMENTS, max);
        entityData.set(SEGMENT_COUNT, Mth.clamp(count, minimum, max));
    }

    public boolean areHornsCharged() {
        return entityData.get(HORNS_CHARGED);
    }

    void setHornsCharged(boolean charged) {
        entityData.set(HORNS_CHARGED, charged);
    }

    CaterpillarDefense defense() {
        return defense;
    }

    public CaterpillarVariant getVariant() {
        return CaterpillarVariant.byId(entityData.get(VARIANT));
    }

    public int getVisualTraitMask() {
        return entityData.get(VISUAL_TRAITS);
    }

    public CaterpillarEyeShape getEyeShape() {
        return CaterpillarEyeShape.byId(entityData.get(EYE_SHAPE));
    }

    public boolean hasBombardierOrgan() {
        return genome().has(CaterpillarGenome.Organ.BOMBARDIER);
    }

    void setEyeShape(CaterpillarEyeShape eyes) {
        if (this instanceof BoneGuardianFoom) return;
        entityData.set(EYE_SHAPE, eyes.id());
    }

    public CaterpillarMood mood() {
        return CaterpillarMood.byIndex(entityData.get(MOOD));
    }

    void cueContent() {
        mood.feed(level().getGameTime());
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (hasGills() && source.is(net.minecraft.world.damagesource.DamageTypes.DROWN)) return false;
        float before = getHealth();
        boolean applied = super.hurt(source, amount);
        if (applied && level() instanceof ServerLevel level) {
            habits().interrupt(false);
            abilities.onHurt(level, source);
        }
        if (applied && !level().isClientSide() && before - getHealth() >= 3) {
            mood.startle(level().getGameTime());
        }
        return applied;
    }

    public CaterpillarGenome genome() {
        // Minecraft may query dimensions before subclass fields are initialized.
        return genome == null ? CaterpillarGenome.LEGACY : genome;
    }

    void setGenome(CaterpillarGenome value) {
        if (this instanceof BoneGuardianFoom) return;
        entityData.set(GENOME, value.equals(CaterpillarGenome.LEGACY) ? new CompoundTag() : value.save());
        if (!level().isClientSide()) CaterpillarStats.of(value).apply(this);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (GENOME.equals(accessor)) {
            genome = CaterpillarGenome.load(entityData.get(GENOME));
            refreshDimensions();
        }
    }

    @Override
    public void refreshDimensions() {
        super.refreshDimensions();
        if (bodyParts != null) {
            for (var part : bodyParts) part.refreshDimensions();
            trail.reset();
        }
    }

    @Override
    public float getScale() {
        return super.getScale() * genome().scale();
    }

    public float bodyScale() { return getScale() * getAgeScale(); }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        var dimensions = super.getDefaultDimensions(pose);
        float width = genome().body().width;
        return width == 1 ? dimensions : new EntityDimensions(dimensions.width() * width, dimensions.height(),
                dimensions.eyeHeight(), dimensions.attachments().scale(width, 1, 1), dimensions.fixed());
    }

    public boolean hasVisualTrait(CaterpillarVisualTrait trait) {
        return trait.isSet(getVisualTraitMask());
    }

    public Set<CaterpillarVisualTrait> getVisualTraits() {
        return CaterpillarAppearance.traits(getVisualTraitMask());
    }

    void setAppearance(CaterpillarVariant variant, int traits) {
        entityData.set(VARIANT, variant.id());
        entityData.set(VISUAL_TRAITS, traits);
        appearanceInitialized = true;
    }

    public boolean isSaddled() {
        return entityData.get(SADDLED);
    }

    ItemStack getSaddle() {
        return saddle;
    }

    void setSaddle(ItemStack stack) {
        saddle = stack;
        entityData.set(SADDLED, !stack.isEmpty());
    }

    boolean isOwner(Player player) {
        return isTame() && player.getUUID().equals(getOwnerUUID());
    }

    CaterpillarCargo getCargo(int segment) {
        return equipment.cargo(segment);
    }

    public CaterpillarEquipment equipment() {
        return equipment;
    }

    CaterpillarWeaponController weaponController() {
        return weaponController;
    }

    @Override
    public void openCustomInventoryScreen(Player player) {
        if (player instanceof ServerPlayer serverPlayer && player.containerMenu == player.inventoryMenu) {
            equipment.open(serverPlayer);
        }
    }

    CompoundTag getEquipmentVisuals() {
        return entityData.get(EQUIPMENT_VISUALS);
    }

    void setEquipmentVisuals(CompoundTag visuals) {
        entityData.set(EQUIPMENT_VISUALS, visuals);
    }

    public boolean canAccessContractSlot(Player player, int segment) {
        return segment >= 0 && segment < getSegmentCount() && getCargo(segment) != null
                && canAccessCargo(segment, getCargo(segment), player);
    }

    public ItemStack getContractCargo(int segment) {
        return segment >= 0 && segment < bodyCapacity() && getCargo(segment) != null
                ? getCargo(segment).contractCargo() : ItemStack.EMPTY;
    }

    public boolean setContractCargo(int segment, ItemStack stack) {
        if (segment < 0 || segment >= bodyCapacity() || getCargo(segment) == null
                || !stack.isEmpty() && (segment >= getSegmentCount() || !stack.is(Foom.SEALED_CARGO.get()))) {
            return false;
        }
        getCargo(segment).setContractCargo(stack);
        return true;
    }

    public Type getCargoModuleType(int segment) {
        return supportsCargo() ? Type.byId(entityData.get(MODULE_TYPES) >>> (segment * 2) & 3) : null;
    }

    void setCargo(int segment, CaterpillarCargo installed) {
        if (!supportsCargo()) {
            return;
        }
        equipment.setCargo(segment, installed);
        // Two bits per segment sync the visual type without exposing the cargo inventory.
        int shift = segment * 2;
        int value = installed == null ? 0 : installed.type().id();
        int types = entityData.get(MODULE_TYPES);
        entityData.set(MODULE_TYPES, (types & ~(3 << shift)) | (value << shift));
    }

    boolean canAccessCargo(int segment, CaterpillarCargo installed, Player player) {
        return segment >= 0 && segment < getSegmentCount() && getCargo(segment) == installed
                && isAlive() && isOwner(player) && player.level() == level()
                && (isVehicle() ? equipment.accessibleWhileRiding(player)
                        : bodyParts[segment].getBoundingBox().distanceToSqr(player.getEyePosition()) < 64.0);
    }

    InteractionResult interactWithModule(int segment, Player player, InteractionHand hand) {
        if (!supportsCargo() || segment < 0 || segment >= getSegmentCount() || !isAlive() || isVehicle() || !isOwner(player)
                || player.level() != level() || bodyParts[segment].getBoundingBox().distanceToSqr(player.getEyePosition()) >= 64.0) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        if (getCargoModuleType(segment) == null) {
            Type type = CaterpillarCargo.validType(held);
            if (type == null) {
                return InteractionResult.PASS;
            }
            if (!level().isClientSide()) {
                if (!equipment.install(player, new Address(segment, Point.TOP), held)) {
                    return InteractionResult.PASS;
                }
                // Installing transfers the module, including its contents, even in creative mode.
                player.setItemInHand(hand, held.copyWithCount(held.getCount() - 1));
            }
            return InteractionResult.sidedSuccess(level().isClientSide());
        }
        if (!held.isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!level().isClientSide()) {
            CaterpillarCargo installed = getCargo(segment);
            if (installed == null || !canAccessCargo(segment, installed, player)) {
                return InteractionResult.PASS;
            }
            if (player.isSecondaryUseActive()) {
                removeCargo(segment, player, installed);
            } else {
                player.openMenu(installed);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide());
    }

    private void removeCargo(int segment, Player player, CaterpillarCargo installed) {
        ItemStack packed = equipment.remove(player, new Address(segment, Point.TOP));
        if (!packed.isEmpty() && !CaterpillarEquipmentReturn.giveOrDrop(player, packed)) {
            setCargo(segment, installed);
        }
    }

    @Override
    protected void dropEquipment() {
        super.dropEquipment();
        CaterpillarMounting.dropSaddle(this);
        equipment.drop();
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new CaterpillarDefense.Movement(this));
        if (!(this instanceof BoneGuardianFoom)) {
            goalSelector.addGoal(2, new net.minecraft.world.entity.ai.goal.BreedGoal(this, 1));
            goalSelector.addGoal(2, habits());
            goalSelector.addGoal(2, new CaterpillarFlight.Wander(this));
            goalSelector.addGoal(3, new CaterpillarFollowOwner.GoalImpl(this));
        }
        if (this instanceof BoneGuardianFoom guardian) {
            goalSelector.addGoal(2, new GuardianHerd.Follow(guardian));
        }
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 5.0F));
        goalSelector.addGoal(5, new RandomLookAroundGoal(this));
    }

    @Override
    public InteractionResult interactAt(Player player, Vec3 hit, InteractionHand hand) {
        // A click on the rear deck still reaches the existing saddle-removal interaction.
        if (isSaddled() && hit.y >= getBbHeight() * 0.78
                && hit.dot(Vec3.directionFromRotation(0, getYHeadRot())) < -0.10 * getScale()) {
            return super.interactAt(player, hit, hand);
        }
        InteractionResult petting = interactPetting(player, hand);
        return petting.consumesAction() ? petting : super.interactAt(player, hit, hand);
    }

    InteractionResult interactPetting(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !player.getItemInHand(hand).isEmpty()
                || !player.isSecondaryUseActive() || !isOwner(player) || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        if (!level().isClientSide() && !player.isPassenger() && canBePetted() && pettingAge(0) >= PETTING_TICKS) {
            habits().interrupt(false);
            long now = level().getGameTime();
            entityData.set(PETTING_STARTED, now);
            cueContent();
            getNavigation().stop();
            nextAmbientSoundTime = Math.max(nextAmbientSoundTime, now + MIN_AMBIENT_INTERVAL);
            playPurr();
        }
        return InteractionResult.sidedSuccess(level().isClientSide());
    }

    public float pettingAge(float partialTick) {
        long start = entityData.get(PETTING_STARTED);
        return start < 0 ? PETTING_TICKS : Math.max(0, level().getGameTime() - start + partialTick);
    }

    void playPurr() {
        long now = level().getGameTime();
        if (now - lastPurrTime < 55) return;
        if (level().getEntitiesOfClass(Caterpillar.class, getBoundingBox().inflate(7),
                other -> other != this && now - other.lastPurrTime < 35).isEmpty()) {
            lastPurrTime = now;
            playSound(net.minecraft.sounds.SoundEvents.CAT_PURR, 0.22F, 0.65F);
        }
    }

    private boolean canBePetted() {
        return isAlive() && !isVehicle() && hurtTime == 0 && !areHornsCharged() && !defense.hasThreat()
                && (getTarget() == null || !getTarget().isAlive());
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!level().isClientSide() && isOwner(player)) habits().interrupt(true);
        InteractionResult breeding = CaterpillarInheritance.feed(this, player, hand);
        if (breeding.consumesAction()) return breeding;
        InteractionResult taming = CaterpillarTaming.interact(this, player, hand);
        if (taming.consumesAction()) {
            return taming;
        }
        InteractionResult mounting = CaterpillarMounting.interact(this, player, hand);
        if (mounting.consumesAction() && !level().isClientSide() && isOwner(player)) cueContent();
        return mounting.consumesAction() ? mounting : super.mobInteract(player, hand);
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return FoomSounds.HURT.get();
    }

    @Override
    protected SoundEvent getDeathSound() {
        // Play from die() so lethal hits during hurt cooldown still get one sound.
        return null;
    }

    @Override
    public void die(DamageSource source) {
        boolean wasDead = dead;
        super.die(source);
        if (!wasDead && dead) {
            playCaterpillarSound(FoomSounds.DEATH.get(), getSoundVolume());
        }
    }

    @Override
    protected float getSoundVolume() {
        return 0.55F;
    }

    @Override
    public float getVoicePitch() {
        float lengthPitch = 1.0F + (4 - getSegmentCount()) * 0.12F;
        return lengthPitch * (0.96F + getRandom().nextFloat() * 0.08F);
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        long now = level().getGameTime();
        if (!level().isClientSide() && isAlive() && groundedAtMovementStart && onGround() && !isInLiquid()
                && position().subtract(movementStart).horizontalDistanceSqr() > 1.0E-6 && now >= nextStepSoundTime) {
            nextStepSoundTime = now + MIN_STEP_INTERVAL;
            playCaterpillarSound(FoomSounds.STEP.get(), 0.32F);
        }
    }

    private void tickAmbientSound(long now) {
        if (now >= nextAmbientSoundTime && isAlive() && habit() != CaterpillarHabits.Action.SLEEP) {
            boolean wasScheduled = nextAmbientSoundTime != 0;
            nextAmbientSoundTime = now + getRandom().nextIntBetweenInclusive(MIN_AMBIENT_INTERVAL, MAX_AMBIENT_INTERVAL);
            if (wasScheduled) {
                playCaterpillarSound(FoomSounds.AMBIENT.get(), 0.38F);
            }
        }
    }

    void playCaterpillarSound(SoundEvent sound, float volume) {
        if (level() instanceof ServerLevel serverLevel && !isSilent()) {
            serverLevel.playSound(null, this, sound, getSoundSource(), volume, getVoicePitch());
        }
    }

    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob mate) {
        return mate instanceof Caterpillar other ? CaterpillarInheritance.offspring(level, this, other) : null;
    }

    @Override
    public boolean canMate(net.minecraft.world.entity.animal.Animal other) {
        return super.canMate(other) && CaterpillarInheritance.compatibleParents(this, other);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return passenger instanceof Player player && CaterpillarMounting.canRide(this, player) && super.canAddPassenger(passenger);
    }

    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player player && CaterpillarMounting.canRide(this, player) ? player : null;
    }

    @Override
    protected void updateControlFlags() {
        super.updateControlFlags();
        if (getControllingPassenger() instanceof Player) {
            goalSelector.disableControlFlag(Goal.Flag.MOVE);
            goalSelector.disableControlFlag(Goal.Flag.LOOK);
        }
    }

    @Override
    protected Vec3 getRiddenInput(Player player, Vec3 travelVector) {
        float forward = player.zza < 0.0F ? player.zza * 0.35F : player.zza;
        if (usesAquaticRiding()) return CaterpillarSwimming.input(player, player.xxa * 0.5F, forward);
        return new Vec3(player.xxa * 0.5F, 0.0, forward).scale(abilities.preparingJump() ? 0.24 : 1);
    }

    @Override
    protected void tickRidden(Player player, Vec3 travelVector) {
        super.tickRidden(player, travelVector);
        setRot(player.getYRot(), 0.0F);
        yBodyRot = getYRot();
        yHeadRot = getYRot();
    }

    @Override
    protected float getRiddenSpeed(Player player) {
        return (float) getAttributeValue(Attributes.MOVEMENT_SPEED)
                * (stamina.canSprint(player) ? CaterpillarStats.sprintMultiplier(genome().form()) : 1);
    }

    public void requestSprint(Player rider, boolean sprint) { stamina.request(rider, sprint); }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        stamina.clearRequest();
    }

    CaterpillarStamina staminaState() { return stamina; }
    void setStaminaState(int state) { entityData.set(STAMINA, state); }
    public int stamina() { return entityData.get(STAMINA) & 127; }
    public int maxStamina() { return CaterpillarStamina.MAX; }
    public boolean isFoomSprinting() {
        if (level().isClientSide() && isControlledByLocalInstance() && getControllingPassenger() instanceof Player rider) {
            return stamina.canSprint(rider);
        }
        return (entityData.get(STAMINA) & CaterpillarStamina.SPRINTING) != 0;
    }
    public boolean isExhausted() { return (entityData.get(STAMINA) & CaterpillarStamina.EXHAUSTED) != 0; }
    public float runAmount(float partial) { return stamina.runAmount(partial); }
    void setExhaustedAt(long time) { entityData.set(EXHAUSTED_AT, time); }
    public float exhaustionAge(float partial) {
        long start = entityData.get(EXHAUSTED_AT);
        return start < 0 ? Float.POSITIVE_INFINITY : Math.max(0, level().getGameTime() - start + partial);
    }
    public byte springPhase() { return entityData.get(SPRING_PHASE); }
    void setSpringPhase(byte phase) { entityData.set(SPRING_PHASE, phase); }
    boolean springClearance(double lift) { return movement.hasSpringClearance(lift); }
    boolean hasSpringSupport() { return movement.hasSpringSupport(); }

    @Override
    public void travel(Vec3 input) {
        if (autonomousFlightInput != null && !isVehicle() && CaterpillarFlight.eligible(this)) {
            CaterpillarFlight.move(this, autonomousFlightInput);
            calculateEntityAnimation(false);
            return;
        }
        if (usesAquaticRiding()) {
            super.travel(input);
            return;
        }
        if (CaterpillarTraversalUpgrades.fly(this, input)) {
            return;
        }
        CaterpillarTraversalUpgrades.glide(this, input);
        super.travel(input);
        CaterpillarTraversalUpgrades.floatInSupportedFluid(this);
    }

    void setAutonomousFlightInput(Vec3 input) { autonomousFlightInput = input; }

    @Override
    public boolean canStandOnFluid(FluidState fluid) {
        return !(hasGills() && getControllingPassenger() instanceof Player rider
                && fluid.is(net.minecraft.tags.FluidTags.WATER) && CaterpillarSwimming.wantsWaterTravel(this, rider))
                && CaterpillarTraversalUpgrades.supportsFluid(this, fluid);
    }

    @Override
    public boolean isNoGravity() {
        return super.isNoGravity() || !usesAquaticRiding() && CaterpillarTraversalUpgrades.mountedFlight(this);
    }

    private boolean hasGills() { return genome().has(CaterpillarGenome.Organ.GILLS); }

    boolean usesAquaticRiding() {
        return hasGills() && isInWater() && getControllingPassenger() instanceof Player rider
                && CaterpillarSwimming.wantsWaterTravel(this, rider);
    }

    @Override
    public boolean canDrownInFluidType(net.neoforged.neoforge.fluids.FluidType type) {
        return !(hasGills() && type == net.neoforged.neoforge.common.NeoForgeMod.WATER_TYPE.value())
                && super.canDrownInFluidType(type);
    }

    @Override
    public boolean canBeRiddenUnderFluidType(net.neoforged.neoforge.fluids.FluidType type, Entity rider) {
        return hasGills() && type == net.neoforged.neoforge.common.NeoForgeMod.WATER_TYPE.value()
                || super.canBeRiddenUnderFluidType(type, rider);
    }

    CaterpillarAbilities abilities() { return abilities; }
    public boolean activateScanner(Player player) { return abilities.activateScanner(player); }
    public int scannerSeconds() { return abilities.scannerSeconds(); }
    public float scannerPulseAge(float partialTick) { return abilities.scannerPulseAge(partialTick); }
    public float healingPulseAge(float partialTick) { return abilities.healingPulseAge(partialTick); }
    public float abilityAge(byte event, float partialTick) { return abilities.actionAge(event, partialTick); }

    public boolean isCamouflaged() { return entityData.get(CAMOUFLAGED); }
    public float camouflage(float partial) { return abilities.camouflage(partial); }
    void setCamouflaged(boolean value) { entityData.set(CAMOUFLAGED, value); }

    @Override
    public double getVisibilityPercent(Entity observer) {
        return super.getVisibilityPercent(observer)
                * (isCamouflaged() && observer instanceof net.minecraft.world.entity.monster.Enemy ? 0.5 : 1);
    }

    public boolean diggingEnabled() { return entityData.get(DIGGING_ENABLED); }
    CaterpillarHabits habits() {
        if (habits == null) habits = new CaterpillarHabits(this);
        return habits;
    }

    public CaterpillarHabits.Temperament temperament() {
        int id = entityData.get(TEMPERAMENT);
        return id < 0 ? habits().temperament() : CaterpillarHabits.Temperament.values()[id];
    }

    void setTemperament(CaterpillarHabits.Temperament value) { entityData.set(TEMPERAMENT, (byte) value.ordinal()); }

    public CaterpillarHabits.Action habit() { return CaterpillarHabits.Action.values()[entityData.get(HABIT)]; }
    public BlockPos pebble() { return entityData.get(PEBBLE); }
    void setPebble(BlockPos pos) { entityData.set(PEBBLE, pos); }
    public float habitAge(float partial) { return Math.max(0, level().getGameTime() - entityData.get(HABIT_STARTED) + partial); }

    void setHabit(CaterpillarHabits.Action action) {
        entityData.set(HABIT_STARTED, level().getGameTime());
        entityData.set(HABIT, (byte) action.ordinal());
    }
    boolean hasContractCargo() {
        for (int segment = 0; segment < getSegmentCount(); segment++) {
            if (!getContractCargo(segment).isEmpty()) return true;
        }
        return false;
    }
    void setDiggingEnabled(boolean value) { entityData.set(DIGGING_ENABLED, value); }

    public boolean toggleDigging(Player player) {
        if (level().isClientSide() || !isOwner(player) || !equipment().accessibleWhileRiding(player)
                || !genome().has(CaterpillarGenome.Organ.DIGGING_JAWS)) return false;
        setDiggingEnabled(!diggingEnabled());
        return true;
    }

    @Override
    public boolean canJump() { return abilities.canJump(); }

    @Override
    public void onPlayerJump(int strength) {}

    @Override
    public void handleStartJump(int strength) {
        if (strength > 0 && level() instanceof ServerLevel level) abilities.startJump(level);
    }

    @Override
    public void handleStopJump() {}

    void springImpulse() {
        Vec3 velocity = getDeltaMovement();
        setDeltaMovement(velocity.x, CaterpillarAbilities.SPRING_LIFT, velocity.z);
        setOnGround(false);
        resetFallDistance();
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event >= CaterpillarAbilities.SCAN_PULSE && event <= CaterpillarAbilities.JUMP_PREPARE) {
            abilities.pulse(event);
            if (event == CaterpillarAbilities.JUMP_PULSE && isControlledByLocalInstance()) springImpulse();
        }
        else super.handleEntityEvent(event);
    }

    @Override
    public void lavaHurt() {
        if (!equipment().hasUpgrade(Upgrade.LAVA_WALKERS)) {
            super.lavaHurt();
        }
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        if (CaterpillarTraversalUpgrades.mountedFlight(this) && !abilities.springMotion()) {
            return false;
        }
        float fallMultiplier = equipment().hasUpgrade(Upgrade.FEATHER_GLIDER) ? 0.35F
                : genome().has(CaterpillarGenome.Organ.SPRING_LEGS) ? 0.50F : 1;
        return super.causeFallDamage(distance, multiplier * fallMultiplier, source);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        BlockPos origin = blockPosition();
        for (int[] offset : DismountHelper.offsetsForDirection(getMotionDirection())) {
            BlockPos candidate = origin.offset(2 * offset[0], 0, 2 * offset[1]);
            Vec3 safePosition = DismountHelper.findSafeDismountLocation(passenger.getType(), level(), candidate, true);
            if (safePosition != null && clearsBody(passenger.getDimensions(passenger.getPose()).makeBoundingBox(safePosition))) {
                return safePosition;
            }
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    private boolean clearsBody(AABB landingBox) {
        if (landingBox.intersects(getBoundingBox())) {
            return false;
        }
        for (int segment = 0; segment < getSegmentCount(); segment++) {
            if (landingBox.intersects(bodyParts[segment].getBoundingBox())) {
                return false;
            }
        }
        return true;
    }

    @Override
    public float maxUpStep() {
        // Pathfinding still sees the maximum rise. Actual movement takes it in smaller steps.
        return applyingCheckedMovement ? 0.0F : CLIMB_HEIGHT;
    }

    @Override
    public void move(MoverType type, Vec3 requested) {
        movementStart = position();
        groundedAtMovementStart = onGround();
        if (noPhysics || (type != MoverType.SELF && type != MoverType.PLAYER)) {
            super.move(type, requested);
            return;
        }
        Vec3 checked = movement.check(type, requested);
        vehicleSync.rememberRejectedMove(this, type, requested, checked);
        applyingCheckedMovement = true;
        try {
            super.move(type, checked);
        } finally {
            applyingCheckedMovement = false;
        }
    }

    @Override
    public void absMoveTo(double x, double y, double z, float yaw, float pitch) {
        Vec3 rejected = vehicleSync.takeRejectedTarget(this, x, y, z);
        if (rejected != null) {
            // The vanilla vehicle packet can otherwise overwrite small collision corrections.
            super.absMoveTo(getX(), getY(), getZ(), yaw, pitch);
            vehicleSync.sendCorrection(this, rejected);
            return;
        }
        super.absMoveTo(x, y, z, yaw, pitch);
    }

    @Override
    public void tick() {
        super.tick();
        trail.update(position(), yBodyRot, this::initialTailClearance);
        for (int segment = 0; segment < bodyParts.length; segment++) {
            bodyParts[segment].follow(trail.getPosition(segment, 0.0F), trail.getPosition(segment, 1.0F));
        }
        if (level() instanceof ServerLevel serverLevel) {
            if (pendingNaturalPackSize > 0) {
                int packSize = pendingNaturalPackSize;
                pendingNaturalPackSize = 0;
                CaterpillarNaturalHerd.trySpawn(this, serverLevel, packSize);
            }
            if (guardianPending) {
                guardianPending = false;
                if (!isTame() && isAlive() && serverLevel.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) {
                    GuardianHerd.tryNaturalPair(this, serverLevel);
                }
            }
            if (!isNoAi() && isAlive()) {
                defense.tick(serverLevel);
            } else if (!isAlive() && areHornsCharged()) {
                defense.cancelCharge();
            }
            if (entityData.get(PETTING_STARTED) >= 0 && (pettingAge(0) >= PETTING_TICKS || !canBePetted())) {
                entityData.set(PETTING_STARTED, -1L);
            }
            if (isAlive() && !(this instanceof BoneGuardianFoom) && tickCount % 5 == 0) {
                entityData.set(MOOD, (byte) mood.update(this, serverLevel.getGameTime(), defense.defending()).ordinal());
            }
            if (isAlive()) {
                abilities.tick(serverLevel);
                stamina.tick(serverLevel);
                weaponController.tick(serverLevel);
            }
            if (isAlive() && !isNoAi() && !(this instanceof BoneGuardianFoom)) habits().observe(serverLevel);
            tickAmbientSound(serverLevel.getGameTime());
            if (getControllingPassenger() instanceof Player rider) {
                digging.tick(this, serverLevel, rider);
                vegetation.tick(this, serverLevel, rider);
            } else if (isVehicle()) {
                ejectPassengers();
            }
        } else if (isAlive()) {
            stamina.tickVisuals();
            if (!isInvisible()) abilities.tickVisuals();
        }
    }

    private double initialTailClearance() {
        Vec3 back = CaterpillarTrail.behind(yBodyRot, trail.length());
        Vec3 allowed = Entity.collideBoundingBox(this, back, getBoundingBox(), level(), List.of());
        double xFraction = Math.abs(back.x) < 1.0E-6 ? 1.0 : allowed.x / back.x;
        double zFraction = Math.abs(back.z) < 1.0E-6 ? 1.0 : allowed.z / back.z;
        return trail.length() * Mth.clamp(Math.min(xFraction, zFraction), 0.0, 1.0);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        double tail = genome().has(CaterpillarGenome.Organ.SPRING_LEGS) ? 0.8 * bodyScale() : 0;
        return super.getBoundingBoxForCulling().inflate(segmentSpacing(getSegmentCount() - 1) + tail);
    }

    public Vec3 getSegmentPosition(int segment, float partialTick) {
        if (trail.isInitialized()) {
            return trail.getPosition(segment, partialTick);
        }
        float yaw = Mth.rotLerp(partialTick, yBodyRotO, yBodyRot);
        return getPosition(partialTick).add(CaterpillarTrail.behind(yaw, segmentSpacing(segment)));
    }

    void resetTrailHistory() {
        trail.reset();
    }

    void clearPendingNaturalPack() {
        pendingNaturalPackSize = 0;
        guardianPending = false;
    }
}
