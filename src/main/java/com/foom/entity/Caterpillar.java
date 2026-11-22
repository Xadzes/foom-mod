package com.foom.entity;

import java.util.List;

import com.foom.item.CargoModuleItem.Type;
import com.foom.item.MagicCrystalItem;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.EventHooks;

public final class Caterpillar extends TamableAnimal {
    public static final float MODEL_SCALE = 2.0F;
    public static final float HEAD_WIDTH = 1.98F;
    public static final float HEAD_HEIGHT = 1.875F;
    public static final int MIN_BODY_SEGMENTS = 3;
    public static final int MAX_BODY_SEGMENTS = 5;
    private static final float[] SEGMENT_SCALES = {0.96F, 0.84F, 0.80F, 0.77F, 0.74F};
    private static final double[] SEGMENT_DISTANCES = {1.62, 3.24, 4.72, 6.15, 7.53};
    private static final int[] TAMING_CHANCES_OUT_OF_TEN = {4, 3, 2};
    private static final float CLIMB_HEIGHT = 2.0F;
    private static final EntityDataAccessor<Boolean> SADDLED =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> MODULE_TYPES =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> VARIANT =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> SEGMENT_COUNT =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> MAX_SEGMENTS =
            SynchedEntityData.defineId(Caterpillar.class, EntityDataSerializers.INT);

    private final CaterpillarTrail trail = new CaterpillarTrail();
    private final CaterpillarPart[] bodyParts = new CaterpillarPart[MAX_BODY_SEGMENTS];
    private final CaterpillarMovement movement = new CaterpillarMovement(this);
    private ItemStack saddle = ItemStack.EMPTY;
    private final CaterpillarCargo[] cargoModules = new CaterpillarCargo[MAX_BODY_SEGMENTS];
    private boolean applyingCheckedMovement;
    private Vec3 restrictedVehicleTarget;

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
                .add(Attributes.MOVEMENT_SPEED, 0.22)
                .add(Attributes.FOLLOW_RANGE, 24.0)
                .add(Attributes.STEP_HEIGHT, CLIMB_HEIGHT);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new CaterpillarNavigation(this, level);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, SpawnGroupData group) {
        entityData.set(VARIANT, CaterpillarVariant.random(getRandom()).id());
        int roll = getRandom().nextInt(10);
        int maxSegments = roll < 6 ? 3 : roll < 9 ? 4 : 5;
        setSegmentCounts(MIN_BODY_SEGMENTS, maxSegments);
        return super.finalizeSpawn(level, difficulty, spawnType, group);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SADDLED, false);
        builder.define(MODULE_TYPES, 0);
        builder.define(VARIANT, CaterpillarVariant.GREEN_YELLOW.id());
        builder.define(SEGMENT_COUNT, MIN_BODY_SEGMENTS);
        builder.define(MAX_SEGMENTS, MIN_BODY_SEGMENTS);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (!saddle.isEmpty()) {
            tag.put("SaddleItem", saddle.save(registryAccess()));
        }
        ListTag savedModules = new ListTag();
        for (int segment = 0; segment < cargoModules.length; segment++) {
            CaterpillarCargo cargo = cargoModules[segment];
            if (cargo != null) {
                CompoundTag entry = new CompoundTag();
                entry.putInt("Segment", segment);
                entry.put("Item", cargo.pack().save(registryAccess()));
                savedModules.add(entry);
            }
        }
        if (!savedModules.isEmpty()) {
            tag.put("CargoModules", savedModules);
        }
        tag.putString("Variant", entityData.get(VARIANT));
        tag.putInt("SegmentCount", getSegmentCount());
        tag.putInt("MaxSegments", getMaxSegments());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ItemStack savedSaddle = ItemStack.parseOptional(registryAccess(), tag.getCompound("SaddleItem"));
        setSaddle(isTame() && savedSaddle.is(Items.SADDLE) ? savedSaddle.copyWithCount(1) : ItemStack.EMPTY);
        loadCargoModules(tag);
        entityData.set(VARIANT, CaterpillarVariant.byId(tag.getString("Variant")).id());
        int count = tag.getInt("SegmentCount");
        int maximum = tag.contains("MaxSegments", Tag.TAG_ANY_NUMERIC) ? tag.getInt("MaxSegments") : count;
        setSegmentCounts(count, maximum);
    }

    public int getSegmentCount() {
        return entityData.get(SEGMENT_COUNT);
    }

    public int getMaxSegments() {
        return entityData.get(MAX_SEGMENTS);
    }

    private void setSegmentCounts(int count, int maximum) {
        int max = Mth.clamp(maximum, MIN_BODY_SEGMENTS, MAX_BODY_SEGMENTS);
        entityData.set(MAX_SEGMENTS, max);
        entityData.set(SEGMENT_COUNT, Mth.clamp(count, MIN_BODY_SEGMENTS, max));
    }

    public CaterpillarVariant getVariant() {
        return CaterpillarVariant.byId(entityData.get(VARIANT));
    }

    public boolean isSaddled() {
        return entityData.get(SADDLED);
    }

    private void setSaddle(ItemStack stack) {
        saddle = stack;
        entityData.set(SADDLED, !stack.isEmpty());
    }

    private boolean isOwner(Player player) {
        return isTame() && player.getUUID().equals(getOwnerUUID());
    }

    private void loadCargoModules(CompoundTag tag) {
        for (int segment = 0; segment < cargoModules.length; segment++) {
            setCargo(segment, null);
        }
        if (tag.contains("CargoModules", Tag.TAG_LIST)) {
            ListTag modules = tag.getList("CargoModules", Tag.TAG_COMPOUND);
            for (int index = 0; index < modules.size(); index++) {
                CompoundTag entry = modules.getCompound(index);
                int segment = entry.getInt("Segment");
                if (entry.contains("Segment", Tag.TAG_ANY_NUMERIC)
                        && segment >= 0 && segment < cargoModules.length && cargoModules[segment] == null) {
                    loadCargo(segment, entry.getCompound("Item"));
                }
            }
        } else {
            loadCargo(0, tag.getCompound("CargoModule"));
        }
    }

    private void loadCargo(int segment, CompoundTag tag) {
        ItemStack stack = ItemStack.parseOptional(registryAccess(), tag);
        Type type = CaterpillarCargo.validType(stack);
        if (type != null) {
            setCargo(segment, new CaterpillarCargo(this, segment, stack, type));
        }
    }

    public Type getCargoModuleType(int segment) {
        return Type.byId(entityData.get(MODULE_TYPES) >>> (segment * 2) & 3);
    }

    private void setCargo(int segment, CaterpillarCargo installed) {
        cargoModules[segment] = installed;
        // Two bits per segment sync the visual type without exposing the cargo inventory.
        int shift = segment * 2;
        int value = installed == null ? 0 : installed.type().id();
        int types = entityData.get(MODULE_TYPES);
        entityData.set(MODULE_TYPES, (types & ~(3 << shift)) | (value << shift));
    }

    boolean canAccessCargo(int segment, CaterpillarCargo installed, Player player) {
        return segment < getSegmentCount() && cargoModules[segment] == installed
                && isAlive() && !isVehicle() && isOwner(player) && player.level() == level()
                && bodyParts[segment].getBoundingBox().distanceToSqr(player.getEyePosition()) < 64.0;
    }

    InteractionResult interactWithModule(int segment, Player player, InteractionHand hand) {
        if (segment >= getSegmentCount() || !isAlive() || isVehicle() || !isOwner(player)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        if (getCargoModuleType(segment) == null) {
            Type type = CaterpillarCargo.validType(held);
            if (type == null) {
                return InteractionResult.PASS;
            }
            if (!level().isClientSide()) {
                setCargo(segment, new CaterpillarCargo(this, segment, held, type));
                // Installing transfers the module, including its contents, even in creative mode.
                player.setItemInHand(hand, held.copyWithCount(held.getCount() - 1));
            }
            return InteractionResult.sidedSuccess(level().isClientSide());
        }
        if (!held.isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!level().isClientSide()) {
            CaterpillarCargo installed = cargoModules[segment];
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
        ItemStack packed = installed.pack();
        setCargo(segment, null);
        int freeSlot = player.getInventory().getFreeSlot();
        if (freeSlot < 0 || !player.getInventory().add(freeSlot, packed)) {
            ItemEntity drop = new ItemEntity(level(), player.getX(), player.getY(), player.getZ(), packed);
            drop.setDefaultPickUpDelay();
            if (!level().addFreshEntity(drop)) {
                setCargo(segment, installed);
            }
        }
    }

    @Override
    protected void dropEquipment() {
        super.dropEquipment();
        if (!saddle.isEmpty()) {
            spawnAtLocation(saddle);
            setSaddle(ItemStack.EMPTY);
        }
        for (int segment = 0; segment < cargoModules.length; segment++) {
            CaterpillarCargo cargo = cargoModules[segment];
            if (cargo != null) {
                spawnAtLocation(cargo.pack());
                setCargo(segment, null);
            }
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 5.0F));
        goalSelector.addGoal(3, new RandomLookAroundGoal(this));
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack heldItem = player.getItemInHand(hand);
        if (!isTame() && heldItem.getItem() instanceof MagicCrystalItem crystal) {
            int requiredTier = getSegmentCount() - MIN_BODY_SEGMENTS + 1;
            if (crystal.tier() < requiredTier) {
                return InteractionResult.PASS;
            }
            if (!level().isClientSide()) {
                player.setItemInHand(hand, heldItem.copyWithCount(heldItem.getCount() - 1));
                boolean success = getRandom().nextInt(10) < TAMING_CHANCES_OUT_OF_TEN[requiredTier - 1]
                        && !EventHooks.onAnimalTame(this, player);
                if (success) {
                    tame(player);
                    getNavigation().stop();
                }
                level().broadcastEntityEvent(this, success ? (byte) 7 : (byte) 6);
            }
            return InteractionResult.sidedSuccess(level().isClientSide());
        }
        if (!isOwner(player) || isVehicle()) {
            return super.mobInteract(player, hand);
        }
        if (!isSaddled() && heldItem.is(Items.SADDLE)) {
            if (!level().isClientSide()) {
                setSaddle(heldItem.copyWithCount(1));
                heldItem.consume(1, player);
                playSound(SoundEvents.HORSE_SADDLE, 0.5F, 1.0F);
                gameEvent(GameEvent.EQUIP, player);
            }
            return InteractionResult.sidedSuccess(level().isClientSide());
        }
        if (!isSaddled() || !heldItem.isEmpty()) {
            return super.mobInteract(player, hand);
        }
        if (player.isSecondaryUseActive()) {
            if (!level().isClientSide()) {
                ItemStack removedSaddle = saddle;
                setSaddle(ItemStack.EMPTY);
                if (!player.addItem(removedSaddle)) {
                    spawnAtLocation(removedSaddle);
                }
            }
            return InteractionResult.sidedSuccess(level().isClientSide());
        }
        if (level().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!player.startRiding(this)) {
            return InteractionResult.PASS;
        }
        getNavigation().stop();
        updateControlFlags();
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob mate) {
        return null;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return isSaddled() && passenger instanceof Player player && isOwner(player) && super.canAddPassenger(passenger);
    }

    @Override
    public LivingEntity getControllingPassenger() {
        return isSaddled() && getFirstPassenger() instanceof Player player && isOwner(player) ? player : null;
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
        return new Vec3(player.xxa * 0.5F, 0.0, forward);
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
        return (float) getAttributeValue(Attributes.MOVEMENT_SPEED);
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
        if (noPhysics || (type != MoverType.SELF && type != MoverType.PLAYER)) {
            super.move(type, requested);
            return;
        }
        Vec3 checked = movement.check(type, requested);
        if (type == MoverType.PLAYER && getControllingPassenger() instanceof ServerPlayer) {
            restrictedVehicleTarget = checked.distanceToSqr(requested) > 1.0E-6 ? position().add(requested) : null;
        }
        applyingCheckedMovement = true;
        try {
            super.move(type, checked);
        } finally {
            applyingCheckedMovement = false;
        }
    }

    @Override
    public void absMoveTo(double x, double y, double z, float yaw, float pitch) {
        Vec3 rejected = restrictedVehicleTarget;
        restrictedVehicleTarget = null;
        if (rejected != null && rejected.distanceToSqr(x, y, z) < 1.0E-6
                && getControllingPassenger() instanceof ServerPlayer rider) {
            // The vanilla vehicle packet can otherwise overwrite small collision corrections.
            super.absMoveTo(getX(), getY(), getZ(), yaw, pitch);
            Vec3 error = position().subtract(rejected);
            if (error.horizontalDistanceSqr() <= 0.0625) {
                rider.connection.send(new ClientboundMoveVehiclePacket(this));
            }
            return;
        }
        super.absMoveTo(x, y, z, yaw, pitch);
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel serverLevel && isVehicle()) {
            if (getControllingPassenger() instanceof Player rider) {
                CaterpillarVegetation.clearInFront(this, serverLevel, rider);
            } else {
                ejectPassengers();
            }
        }
        trail.update(position(), yBodyRot, this::initialTailClearance);
        for (int segment = 0; segment < bodyParts.length; segment++) {
            bodyParts[segment].follow(trail.getPosition(segment, 0.0F), trail.getPosition(segment, 1.0F));
        }
    }

    private double initialTailClearance() {
        Vec3 back = CaterpillarTrail.behind(yBodyRot, CaterpillarTrail.TRAIL_LENGTH);
        Vec3 allowed = Entity.collideBoundingBox(this, back, getBoundingBox(), level(), List.of());
        double xFraction = Math.abs(back.x) < 1.0E-6 ? 1.0 : allowed.x / back.x;
        double zFraction = Math.abs(back.z) < 1.0E-6 ? 1.0 : allowed.z / back.z;
        return CaterpillarTrail.TRAIL_LENGTH * Mth.clamp(Math.min(xFraction, zFraction), 0.0, 1.0);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return super.getBoundingBoxForCulling().inflate(segmentDistance(getSegmentCount() - 1));
    }

    public Vec3 getSegmentPosition(int segment, float partialTick) {
        if (trail.isInitialized()) {
            return trail.getPosition(segment, partialTick);
        }
        float yaw = Mth.rotLerp(partialTick, yBodyRotO, yBodyRot);
        return getPosition(partialTick).add(CaterpillarTrail.behind(yaw, segmentDistance(segment)));
    }
}
