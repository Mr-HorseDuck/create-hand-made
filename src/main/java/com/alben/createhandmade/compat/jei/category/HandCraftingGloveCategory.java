package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.compat.jei.category.animations.AnimatedCraftingGloveDepot;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.compat.jei.category.CreateRecipeCategory;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import org.lwjgl.opengl.GL11;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.List;

/**
 * 合成手套的两个 JEI 类别（「手动合成」/「无动力合成」）共用的类别类。
 *
 * <p><b>抄的是 Create 的 {@code MechanicalCraftingCategory}</b>：
 * 同一个「可变尺寸网格」布局（格位随配方宽高缩放、产品在右下、右侧一个方块小图 + 数量），
 * 只把两处换成手套自己的东西：</p>
 * <ul>
 *   <li>小图：Create 画动力合成器（{@code AnimatedCrafter}）→ 这里画<b>置物台</b>
 *       （{@link AnimatedCraftingGloveDepot}）；</li>
 *   <li>数量：Create 显示「要摆几个合成器」→ 这里显示<b>要摆几个置物台</b>
 *       （同一个数：配方里非空原料的格数）。用户要求："把其显示的动力合成器贴图数量改为
 *       置物台贴图和数量"。</li>
 * </ul>
 *
 * <p>两个页（手动 / 无动力）用的是<b>同一个类别类 + 不同的 {@code Info}</b>，
 * 差别只在标题、图标和配方源（见 {@code CreateHandMadeJEI}）。</p>
 *
 * <p>★ 移植自 1.21.1 分支（0.8.1-beta），按 1.20.1 的 JEI 15.x / Mojmap 改写：
 * {@code ItemStack#getTooltipLines(Player, TooltipFlag)} 不带 {@code TooltipContext}，
 * {@code IIngredientRenderer} 的旧签名仍然可用。</p>
 */
@ParametersAreNonnullByDefault
public class HandCraftingGloveCategory extends CreateRecipeCategory<CraftingRecipe> {

    private static final int MAX_SIZE = 100;

    private final AnimatedCraftingGloveDepot depot = new AnimatedCraftingGloveDepot();

    public HandCraftingGloveCategory(Info<CraftingRecipe> info) {
        super(info);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, CraftingRecipe recipe, IFocusGroup focuses) {
        builder.addSlot(RecipeIngredientRole.OUTPUT, 134, 81)
                .addItemStack(getResultItem(recipe));

        int x = getXPadding(recipe);
        int y = getYPadding(recipe);
        float scale = getScale(recipe);

        IIngredientRenderer<ItemStack> renderer = new CrafterIngredientRenderer(recipe);
        int i = 0;

        for (Ingredient ingredient : recipe.getIngredients()) {
            float f = 19 * scale;
            int xPosition = (int) (x + 1 + (i % getWidth(recipe)) * f);
            int yPosition = (int) (y + 1 + (i / getWidth(recipe)) * f);

            builder.addSlot(RecipeIngredientRole.INPUT, xPosition, yPosition)
                    .setCustomRenderer(VanillaTypes.ITEM_STACK, renderer)
                    .addIngredients(ingredient);

            i++;
        }
    }

    public static float getScale(CraftingRecipe recipe) {
        int w = getWidth(recipe);
        int h = getHeight(recipe);
        return Math.min(1, MAX_SIZE / (19f * Math.max(w, h)));
    }

    public static int getYPadding(CraftingRecipe recipe) {
        return 3 + 50 - (int) (getScale(recipe) * getHeight(recipe) * 19 * .5);
    }

    public static int getXPadding(CraftingRecipe recipe) {
        return 3 + 50 - (int) (getScale(recipe) * getWidth(recipe) * 19 * .5);
    }

    private static int getWidth(CraftingRecipe recipe) {
        return recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 1;
    }

    private static int getHeight(CraftingRecipe recipe) {
        return recipe instanceof ShapedRecipe shaped ? shaped.getHeight() : 1;
    }

    @Override
    public void draw(CraftingRecipe recipe, IRecipeSlotsView iRecipeSlotsView, GuiGraphics graphics,
                     double mouseX, double mouseY) {
        PoseStack matrixStack = graphics.pose();
        matrixStack.pushPose();
        float scale = getScale(recipe);
        matrixStack.translate(getXPadding(recipe), getYPadding(recipe), 0);

        for (int row = 0; row < getHeight(recipe); row++)
            for (int col = 0; col < getWidth(recipe); col++) {
                int pIndex = row * getWidth(recipe) + col;
                if (pIndex >= recipe.getIngredients().size())
                    break;
                if (recipe.getIngredients().get(pIndex).isEmpty())
                    continue;
                matrixStack.pushPose();
                matrixStack.translate(col * 19 * scale, row * 19 * scale, 0);
                matrixStack.scale(scale, scale, scale);
                AllGuiTextures.JEI_SLOT.render(graphics, 0, 0);
                matrixStack.popPose();
            }

        matrixStack.popPose();

        AllGuiTextures.JEI_SLOT.render(graphics, 133, 80);
        AllGuiTextures.JEI_DOWN_ARROW.render(graphics, 128, 59);
        depot.draw(graphics, 129, 25);

        matrixStack.pushPose();
        matrixStack.translate(0, 0, 300);

        int amount = 0;
        for (Ingredient ingredient : recipe.getIngredients()) {
            if (ingredient == null || ingredient.isEmpty())
                continue;
            amount++;
        }

        graphics.drawString(Minecraft.getInstance().font, amount + "", 142, 39, 0xFFFFFF);
        matrixStack.popPose();
    }

    /** 网格内格子的渲染器：缩小 + 画物品 / 缩略提示（照抄 Create）。 */
    private static final class CrafterIngredientRenderer implements IIngredientRenderer<ItemStack> {

        private final CraftingRecipe recipe;
        private final float scale;

        public CrafterIngredientRenderer(CraftingRecipe recipe) {
            this.recipe = recipe;
            scale = getScale(recipe);
        }

        @Override
        public void render(GuiGraphics graphics, ItemStack ingredient) {
            PoseStack matrixStack = graphics.pose();
            matrixStack.pushPose();
            matrixStack.scale(scale, scale, scale);

            if (ingredient != null) {
                // 深度测试是全局 GL 状态：开之前记下原值，finally 里恢复。
                // 原来这里 enableDepthTest() 之后配的是一个 disableBlend() —— 开的一个、
                // 关的另一个，深度测试就这么漏给了后面所有 GUI 绘制。
                boolean depthTestWasEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
                boolean blendWasEnabled = GL11.glIsEnabled(GL11.GL_BLEND);
                RenderSystem.enableDepthTest();
                try {
                    Minecraft minecraft = Minecraft.getInstance();
                    Font font = getFontRenderer(minecraft, ingredient);
                    graphics.renderItem(ingredient, 0, 0);
                    graphics.renderItemDecorations(font, ingredient, 0, 0, null);
                } finally {
                    if (!depthTestWasEnabled) {
                        RenderSystem.disableDepthTest();
                    }
                    if (!blendWasEnabled) {
                        RenderSystem.disableBlend();
                    }
                }
            }

            matrixStack.popPose();
        }

        @Override
        public int getWidth() {
            return (int) (16 * scale);
        }

        @Override
        public int getHeight() {
            return (int) (16 * scale);
        }

        @Override
        public List<Component> getTooltip(ItemStack ingredient, TooltipFlag tooltipFlag) {
            Minecraft minecraft = Minecraft.getInstance();
            Player player = minecraft.player;
            try {
                return ingredient.getTooltipLines(player, tooltipFlag);
            } catch (RuntimeException | LinkageError e) {
                List<Component> list = new ArrayList<>();
                MutableComponent crash = Component.translatable("jei.tooltip.error.crash");
                list.add(crash.withStyle(ChatFormatting.RED));
                return list;
            }
        }
    }
}
