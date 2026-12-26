package com.alben.createhandmade.recipe.serializer;

import com.alben.createhandmade.recipe.HandMadeCraftingGloveRecipe;
import com.google.gson.JsonObject;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;

/**
 * {@code create_hand_made:crafting_glove_recipe} 的序列化器。
 *
 * <p>JSON 字段与 1.21.1 分支 0.8.1-beta 一致：普通有序合成表的字段
 * （{@code pattern} / {@code key} / {@code result} / {@code group} / {@code category}）
 * 再加 {@code accept_mirrored}（boolean，缺省 {@code false}）与
 * {@code mode}（{@code manual} / {@code motorless}，缺省 {@code manual}）。</p>
 */
public class HandMadeCraftingGloveRecipeSerializer implements RecipeSerializer<HandMadeCraftingGloveRecipe> {

    @Override
    public HandMadeCraftingGloveRecipe fromJson(ResourceLocation recipeId, JsonObject json) {
        ShapedRecipe shaped = RecipeSerializer.SHAPED_RECIPE.fromJson(recipeId, json);
        boolean acceptMirrored = GsonHelper.getAsBoolean(json, "accept_mirrored",
                HandMadeCraftingGloveRecipe.DEFAULT_ACCEPT_MIRRORED);
        String modeKey = GsonHelper.getAsString(json, "mode",
                HandMadeCraftingGloveRecipe.Mode.MANUAL.key());
        return create(shaped, acceptMirrored, modeKey);
    }

    @Override
    public HandMadeCraftingGloveRecipe fromNetwork(ResourceLocation recipeId, FriendlyByteBuf buf) {
        ShapedRecipe shaped = RecipeSerializer.SHAPED_RECIPE.fromNetwork(recipeId, buf);
        boolean acceptMirrored = buf.readBoolean();
        String modeKey = buf.readUtf();
        return create(shaped, acceptMirrored, modeKey);
    }

    @Override
    public void toNetwork(FriendlyByteBuf buf, HandMadeCraftingGloveRecipe recipe) {
        RecipeSerializer.SHAPED_RECIPE.toNetwork(buf, recipe);
        buf.writeBoolean(recipe.acceptsMirrored());
        buf.writeUtf(recipe.mode().key());
    }

    private static HandMadeCraftingGloveRecipe create(ShapedRecipe shaped, boolean acceptMirrored, String modeKey) {
        CraftingBookCategory category = shaped.category();
        String group = shaped.getGroup();
        ItemStack result = shaped.getResultItem(null);
        return new HandMadeCraftingGloveRecipe(shaped.getId(), group, category,
                shaped.getWidth(), shaped.getHeight(), shaped.getIngredients(), result,
                acceptMirrored, HandMadeCraftingGloveRecipe.Mode.byKey(modeKey));
    }
}
