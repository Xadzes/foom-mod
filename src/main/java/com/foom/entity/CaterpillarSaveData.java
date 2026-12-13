package com.foom.entity;

import com.foom.item.CargoModuleItem.Type;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class CaterpillarSaveData {
    private CaterpillarSaveData() {}

    static void write(Caterpillar caterpillar, CompoundTag tag) {
        ItemStack saddle = caterpillar.getSaddle();
        if (!saddle.isEmpty()) {
            tag.put("SaddleItem", saddle.save(caterpillar.registryAccess()));
        }
        ListTag modules = new ListTag();
        for (int segment = 0; segment < caterpillar.bodyCapacity(); segment++) {
            CaterpillarCargo cargo = caterpillar.getCargo(segment);
            if (cargo != null) {
                CompoundTag entry = new CompoundTag();
                entry.putInt("Segment", segment);
                entry.put("Item", cargo.pack().save(caterpillar.registryAccess()));
                if (!cargo.contractCargo().isEmpty()) {
                    entry.put("ContractCargo", cargo.contractCargo().save(caterpillar.registryAccess()));
                }
                modules.add(entry);
            }
        }
        if (!modules.isEmpty()) {
            tag.put("CargoModules", modules);
        }
        caterpillar.equipment().saveExtra(tag);
        CaterpillarAppearance.write(caterpillar, tag);
        caterpillar.abilities().save(tag);
        caterpillar.staminaState().save(tag);
        caterpillar.innate.save(caterpillar, tag);
        CaterpillarHabits.save(caterpillar, tag);
        if (caterpillar.diggingEnabled()) tag.putBoolean("DiggingEnabled", true);
        tag.putInt("SegmentCount", caterpillar.getSegmentCount());
        tag.putInt("MaxSegments", caterpillar.getMaxSegments());
    }

    static void read(Caterpillar caterpillar, CompoundTag tag) {
        ItemStack saddle = ItemStack.parseOptional(caterpillar.registryAccess(), tag.getCompound("SaddleItem"));
        caterpillar.setSaddle(caterpillar.isTame() && saddle.is(Items.SADDLE) ? saddle.copyWithCount(1) : ItemStack.EMPTY);
        if (caterpillar.supportsCargo()) {
            loadCargoModules(caterpillar, tag);
        }
        CaterpillarAppearance.read(caterpillar, tag);
        caterpillar.abilities().load(tag);
        caterpillar.staminaState().load(tag);
        caterpillar.innate.load(caterpillar, tag);
        CaterpillarHabits.load(caterpillar, tag);
        caterpillar.setDiggingEnabled(tag.getBoolean("DiggingEnabled"));
        int count = tag.getInt("SegmentCount");
        int maximum = tag.contains("MaxSegments", Tag.TAG_ANY_NUMERIC) ? tag.getInt("MaxSegments") : count;
        caterpillar.setSegmentCounts(count, maximum);
        caterpillar.equipment().loadExtra(tag);
    }

    private static void loadCargoModules(Caterpillar caterpillar, CompoundTag tag) {
        for (int segment = 0; segment < caterpillar.bodyCapacity(); segment++) {
            caterpillar.equipment().setCargo(segment, null);
        }
        if (!tag.contains("CargoModules", Tag.TAG_LIST)) {
            loadCargo(caterpillar, 0, tag.getCompound("CargoModule"));
            return;
        }
        ListTag modules = tag.getList("CargoModules", Tag.TAG_COMPOUND);
        for (int index = 0; index < modules.size(); index++) {
            CompoundTag entry = modules.getCompound(index);
            int segment = entry.getInt("Segment");
            if (entry.contains("Segment", Tag.TAG_ANY_NUMERIC)
                    && segment >= 0 && segment < caterpillar.bodyCapacity() && caterpillar.getCargo(segment) == null) {
                loadCargo(caterpillar, segment, entry.getCompound("Item"));
                if (caterpillar.getCargo(segment) != null && entry.contains("ContractCargo", Tag.TAG_COMPOUND)) {
                    caterpillar.getCargo(segment).setContractCargo(
                            ItemStack.parseOptional(caterpillar.registryAccess(), entry.getCompound("ContractCargo")));
                }
            }
        }
    }

    private static void loadCargo(Caterpillar caterpillar, int segment, CompoundTag tag) {
        ItemStack stack = ItemStack.parseOptional(caterpillar.registryAccess(), tag);
        Type type = CaterpillarCargo.validType(stack);
        if (type != null) {
            caterpillar.equipment().setCargo(segment, new CaterpillarCargo(caterpillar, segment, stack, type));
        }
    }
}
