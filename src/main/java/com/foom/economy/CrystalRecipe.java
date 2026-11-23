package com.foom.economy;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;

public final class CrystalRecipe extends ShapedRecipe {
    private CrystalRecipe(ShapedRecipe recipe) {
        super(recipe.getGroup(), recipe.category(), recipe.pattern, recipe.getResultItem(RegistryAccess.EMPTY),
                recipe.showNotification());
    }

    @Override
    public RecipeType<CraftingRecipe> getType() {
        return FoomEconomy.CRYSTAL_CRAFTING.get();
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return FoomEconomy.CRYSTAL_SHAPED.get();
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    public static final class Serializer implements RecipeSerializer<CrystalRecipe> {
        @Override
        public MapCodec<CrystalRecipe> codec() {
            return ShapedRecipe.Serializer.CODEC.xmap(CrystalRecipe::new, recipe -> recipe);
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, CrystalRecipe> streamCodec() {
            return ShapedRecipe.Serializer.STREAM_CODEC.map(CrystalRecipe::new, recipe -> recipe);
        }
    }
}
