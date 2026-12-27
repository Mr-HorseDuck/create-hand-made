package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.config.SyncedServerConfig;
import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeRecipeTypes;
import com.alben.createhandmade.recipe.type.HandMadeRecipes;
import com.alben.createhandmade.compat.jei.category.animations.AnimatedHandTool;
import com.simibubi.create.compat.jei.category.CreateRecipeCategory;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import mezz.jei.api.forge.ForgeTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public class BellowsExclusiveCategory extends CreateRecipeCategory<HandMadeRecipes.Bellows> {

    private static final int LABEL_COLOR = 0xFF404040;
    private static final int LABEL_X = 50;
    private static final int LABEL_Y = 6;

    /** 第一行产物槽的 y（背景 177×85，产物按行往上排，见 {@link OutputSlotLimit}）。 */
    private static final int OUTPUT_Y = 51;

    public BellowsExclusiveCategory(Info<HandMadeRecipes.Bellows> info) {
        super(info);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, HandMadeRecipes.Bellows recipe, IFocusGroup focuses) {
        if (!recipe.getIngredients().isEmpty()) {
            builder.addSlot(RecipeIngredientRole.INPUT, 27, 51)
                    .setBackground(getRenderedSlot(), -1, -1)
                    .addIngredients(recipe.getIngredients().get(0));
        }

        List<ItemStack> media = mediaFor(recipe);
        List<Fluid> fluids = fluidsFor(recipe);
        if (!media.isEmpty() || !fluids.isEmpty()) {
            var catalyst = builder.addSlot(RecipeIngredientRole.CATALYST, 27, 5)
                    .setBackground(getRenderedSlot(), -1, -1);
            if (!media.isEmpty()) {
                catalyst.addItemStacks(media);
            }
            for (Fluid fluid : fluids) {
                catalyst.addIngredient(ForgeTypes.FLUID_STACK,
                        new FluidStack(fluid, FluidType.BUCKET_VOLUME));
            }
        }

        List<ProcessingOutput> results = recipe.getRollableResults();
        boolean single = results.size() == 1;
        // 上限：产物按 (i/2)*-19 往上排，超过画布的行不画（否则顶出背景外）
        int visible = Math.min(results.size(),
                OutputSlotLimit.visibleSlots(OUTPUT_Y, getBackground().getHeight()));
        for (int i = 0; i < visible; i++) {
            ProcessingOutput output = results.get(i);
            int xOffset = i % 2 == 0 ? 0 : 19;
            int yOffset = (i / 2) * -19;
            builder.addSlot(RecipeIngredientRole.OUTPUT,
                            single ? 132 : 126 + xOffset, OUTPUT_Y + yOffset)
                    .setBackground(getRenderedSlot(output), -1, -1)
                    .addItemStack(output.getStack())
                    .addRichTooltipCallback(addStochasticTooltip(output));
        }
        // 画布放不下的产物注册成隐藏产物：看不见，但 JEI 的「用途查询」照样能反查到这条配方
        for (int i = visible; i < results.size(); i++) {
            builder.addInvisibleIngredients(RecipeIngredientRole.OUTPUT)
                    .addItemStack(results.get(i).getStack());
        }
    }

    /**
     * 查这条配方的介质图标（物品）。
     *
     * <p>判空统一放在 {@link BellowsMediaRegistry#mediaFor(ResourceLocation)} 里，
     * 流水线的风箱步骤渲染用的是同一对方法 —— 两处显示不会出现口径差异。</p>
     */
    private static List<ItemStack> mediaFor(HandMadeRecipes.Bellows recipe) {
        return BellowsMediaRegistry.mediaFor(recipe.getFanType());
    }

    /** 这条配方的类型绑定的流体介质（无桶流体也能显示）。 */
    private static List<Fluid> fluidsFor(HandMadeRecipes.Bellows recipe) {
        return BellowsMediaRegistry.fluidsFor(recipe.getFanType());
    }

    @Override
    public void draw(HandMadeRecipes.Bellows recipe, IRecipeSlotsView slotsView,
                     GuiGraphics graphics, double mouseX, double mouseY) {
        AllGuiTextures.JEI_SHADOW.render(graphics, 62, 57);
        AllGuiTextures.JEI_DOWN_ARROW.render(graphics, 126, 29);

        Font font = Minecraft.getInstance().font;
        String shownType = fitToWidth(font, recipe.fanTypeLabel(),
                getBackground().getWidth() - LABEL_X - 4);
        graphics.drawString(font,
                Component.translatable("jei.create_hand_made.bellows_exclusive.type", shownType),
                LABEL_X, LABEL_Y, LABEL_COLOR, false);

        // 风箱：压扁 → 鼓起来（曲线见 AnimatedHandTool）
        AnimatedHandTool.drawDepot(graphics, getBackground().getWidth() / 2f - 13, 22, 100);
        AnimatedHandTool.drawBellows(graphics, getBackground().getWidth() / 2f - 13, 10, 0, 2);
    }

    private static String fitToWidth(Font font, String text, int maxWidth) {
        if (font.width(text) <= maxWidth) return text;
        String ellipsis = "…";
        int budget = Math.max(0, maxWidth - font.width(ellipsis));
        return font.plainSubstrByWidth(text, budget) + ellipsis;
    }

    /** 收集所有 fan_type 属于第三方模组的 bellows_recipe。 */
    public static List<HandMadeRecipes.Bellows> collectThirdPartyRecipes() {
        List<HandMadeRecipes.Bellows> result = new ArrayList<>();
        // 禁用三层配方：整页不展示；禁用第三方兼容：不展示第三方类型配方
        if (HandMadeRecipePool.isL3RecipesDisabled()) return result;
        if (SyncedServerConfig.isBellowsThirdPartyDisabled()) return result;
        var level = Minecraft.getInstance().level;
        if (level == null) return result;

        for (Recipe<?> r : level.getRecipeManager()
                .getAllRecipesFor(HandMadeRecipeTypes.BELLOWS_RECIPE.get())) {
            if (!(r instanceof HandMadeRecipes.Bellows recipe)) continue;
            ResourceLocation fanType = recipe.getFanType();
            if (fanType == null) continue;
            if ("create".equals(fanType.getNamespace())) continue;
            if (HandMadeRecipePool.isL3Blocked(recipe)) continue;
            result.add(recipe);
        }
        return result;
    }
}