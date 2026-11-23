package com.foom.menu;

import com.foom.economy.FoomEconomy;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.neoforged.neoforge.common.CommonHooks;

public final class CrystalWorkbenchMenu extends AbstractContainerMenu {
    private static final int GRID_START = 1;
    private static final int INVENTORY_START = 10;
    private static final int HOTBAR_START = 37;
    private static final int SLOT_COUNT = 46;

    private final CraftingContainer ingredients = new TransientCraftingContainer(this, 3, 3);
    private final ResultContainer result = new ResultContainer();
    private final ContainerLevelAccess access;

    public CrystalWorkbenchMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    public CrystalWorkbenchMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(FoomEconomy.CRYSTAL_MENU.get(), id);
        this.access = access;
        addSlot(new ResultSlot(inventory.player, ingredients, result, 0, 124, 35) {
            @Override
            public boolean mayPickup(Player player) {
                if (player.level().isClientSide()) {
                    return super.mayPickup(player);
                }
                var level = player.level();
                var input = ingredients.asCraftInput();
                return stillValid(player) && !getItem().isEmpty()
                        && level.getRecipeManager().getRecipeFor(FoomEconomy.CRYSTAL_CRAFTING.get(), input, level)
                                .map(recipe -> ItemStack.matches(getItem(), recipe.value().assemble(input, level.registryAccess())))
                                .orElse(false);
            }

            @Override
            public void onTake(Player player, ItemStack stack) {
                if (!player.level().isClientSide()) {
                    checkTakeAchievements(stack);
                    consumeRecipe(player);
                }
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                addSlot(new Slot(ingredients, row * 3 + column, 30 + column * 18, 17 + row * 18));
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, 9 + row * 9 + column, 8 + column * 18, 84 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * 18, 142));
        }
    }

    @Override
    public void slotsChanged(Container container) {
        access.execute((level, pos) -> {
            CraftingInput input = ingredients.asCraftInput();
            ItemStack output = level.getRecipeManager().getRecipeFor(FoomEconomy.CRYSTAL_CRAFTING.get(), input, level)
                    .map(recipe -> {
                        result.setRecipeUsed(recipe);
                        return recipe.value().assemble(input, level.registryAccess());
                    })
                    .filter(stack -> stack.isItemEnabled(level.enabledFeatures()))
                    .orElse(ItemStack.EMPTY);
            result.setItem(0, output);
        });
    }

    private void consumeRecipe(Player player) {
        var positioned = ingredients.asPositionedCraftInput();
        var input = positioned.input();
        var level = player.level();
        var recipe = level.getRecipeManager().getRecipeFor(FoomEconomy.CRYSTAL_CRAFTING.get(), input, level);
        if (recipe.isEmpty()) {
            return;
        }
        var previousPlayer = CommonHooks.getCraftingPlayer();
        CommonHooks.setCraftingPlayer(player);
        try {
            var remainders = recipe.get().value().getRemainingItems(input);
            for (int y = 0; y < input.height(); y++) {
                for (int x = 0; x < input.width(); x++) {
                    int slot = (y + positioned.top()) * 3 + x + positioned.left();
                    if (!ingredients.getItem(slot).isEmpty()) {
                        ingredients.removeItem(slot, 1);
                    }
                    ItemStack remainder = remainders.get(y * input.width() + x);
                    if (remainder.isEmpty()) {
                        continue;
                    }
                    ItemStack remaining = ingredients.getItem(slot);
                    if (remaining.isEmpty() || ItemStack.isSameItemSameComponents(remaining, remainder)) {
                        remainder.grow(remaining.getCount());
                        ingredients.setItem(slot, remainder);
                    } else if (!player.getInventory().add(remainder)) {
                        player.drop(remainder, false);
                    }
                }
            }
        } finally {
            CommonHooks.setCraftingPlayer(previousPlayer);
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, FoomEconomy.CRYSTAL_WORKBENCH.get());
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        access.execute((level, pos) -> clearContainer(player, ingredients));
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.container != result && super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index == 0) {
            if (!moveItemStackTo(stack, INVENTORY_START, SLOT_COUNT, true)) {
                return ItemStack.EMPTY;
            }
            slot.onQuickCraft(stack, original);
        } else if (index < INVENTORY_START) {
            if (!moveItemStackTo(stack, INVENTORY_START, SLOT_COUNT, false)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, GRID_START, INVENTORY_START, false)) {
            int start = index < HOTBAR_START ? HOTBAR_START : INVENTORY_START;
            int end = index < HOTBAR_START ? SLOT_COUNT : HOTBAR_START;
            if (!moveItemStackTo(stack, start, end, false)) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        if (index == 0 && !stack.isEmpty()) {
            player.drop(stack, false);
        }
        return original;
    }
}
