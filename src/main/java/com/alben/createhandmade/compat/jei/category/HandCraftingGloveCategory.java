package com.alben.createhandmade.compat.jei.category;

import com.alben.createhandmade.compat.jei.category.animations.AnimatedCraftingGloveDepot;
import com.alben.createhandmade.item.ModItems;
import com.zurrtum.create.client.compat.jei.CreateCategory;
import com.zurrtum.create.client.compat.jei.renderer.TwoIconRenderer;
import com.zurrtum.create.client.foundation.gui.AllGuiTextures;
import com.zurrtum.create.content.kinetics.crafter.MechanicalCraftingRecipe;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.ItemLike;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 合成手套的两个 JEI 类别（「手动合成」/「无动力合成」）共用的类别类（0.8.1 移植）。
 *
 * <p><b>照抄上游：</b>布局抄 Create 的 {@code MechanicalCraftingCategory} —— 可变尺寸网格
 * （格位随配方宽高缩放，{@code MAX_SIZE = 100}）、产物槽 {@code (134, 81)}、右侧置物台小图
 * （{@link AnimatedCraftingGloveDepot}，位置 {@code (129, 25)}）与"要摆几个置物台"的数量
 * （画在 {@code (142, 39)}，数值 = 非空原料格数）。两个页用同一个类别类 + 不同的
 * {@link IRecipeType} / 标题 / 图标（手动页副图标置物台，无动力页副图标动力合成器）。</p>
 *
 * <h3>26.1 适配（与上游的差异）</h3>
 * <ul>
 *   <li><b>泛型是 {@code Recipe<CraftingInput>} 而不是上游的 {@code CraftingRecipe}</b>：
 *       26.1 的 Create Fly 里 {@code MechanicalCraftingRecipe} 不实现 {@code CraftingRecipe}
 *       （javap：{@code implements CreateRecipe<CraftingInput>}），两者唯一公共父类型是
 *       {@code Recipe<CraftingInput>}。见 {@code ModJeiTypes#HAND_CRAFTING_GLOVE_*}。</li>
 *   <li><b>原料表不是 {@code recipe.getIngredients()} 一种来源</b>：26.1 的 {@code Recipe}
 *       接口没有 {@code getIngredients()}。这里按配方类分派：
 *       {@link ShapedRecipe#getIngredients()} （{@code List<Optional<Ingredient>>}，保留空格位）、
 *       {@link MechanicalCraftingRecipe#raw()} 的
 *       {@link ShapedRecipePattern#ingredients()}、其余（无序配方）走
 *       {@code placementInfo().ingredients()} 排成一列。</li>
 *   <li><b>产物不是 {@code getResultItem(recipe)}</b>：26.1 没有这个方法。动力合成配方取
 *       {@code mechanical.result().create()}（{@code ItemStackTemplate}）；原版有序配方取
 *       {@code recipe.display()} 的 {@code result()}（{@code ItemStackSlotDisplay.stack()}），
 *       其它 {@code SlotDisplay} 用 {@link SlotDisplayContext} 解析。</li>
 *   <li><b>绘制 API</b>：{@code GuiGraphics} → {@link GuiGraphicsExtractor}，
 *       {@code PoseStack} → {@link Matrix3x2fStack}（2D：{@code translate/scale}），
 *       {@code renderItem} → {@code graphics.item(...)}，{@code renderItemDecorations} →
 *       {@code graphics.itemDecorations(...)}，{@code drawString} → {@code graphics.text(...)}。</li>
 *   <li>上游的 {@code RenderSystem.enableDepthTest()} / {@code disableBlend()} 在 26.1 的 GUI
 *       提取器里不存在，已去掉。</li>
 * </ul>
 */
public class HandCraftingGloveCategory extends CreateCategory<RecipeHolder<Recipe<CraftingInput>>> {

    /** 上游 {@code MAX_SIZE}：网格最大边长（像素基准）。 */
    private static final int MAX_SIZE = 100;
    private static final int OUTPUT_X = 134;
    private static final int OUTPUT_Y = 81;
    private static final int SLOT_BG_X = 133;
    private static final int SLOT_BG_Y = 80;
    private static final int ARROW_X = 128;
    private static final int ARROW_Y = 59;
    private static final int DEPOT_X = 129;
    private static final int DEPOT_Y = 25;
    private static final int COUNT_X = 142;
    private static final int COUNT_Y = 39;

    private final IRecipeType<RecipeHolder<Recipe<CraftingInput>>> recipeType;
    private final String titleKey;
    private final ItemLike secondaryIcon;
    /**
     * 图标必须<b>懒建</b>：{@code TwoIconRenderer} 的构造器里会 {@code new ItemStack(item)}，
     * 而本类别实例是 {@code CreateHandMadeJEI} 的静态字段，在 JEI 的
     * {@code FabricPluginFinder} 阶段就被构造 —— 那一刻 26.x 的物品组件还没 bind，
     * {@code ItemStack} 构造器直接抛 {@code NullPointerException: Components not bound yet}，
     * 冒出去变成 {@code ExceptionInInitializerError}，JEI 会把<b>整份插件</b>当坏的丢掉
     * （表现为「本模组所有类别都不见了」）。放到 {@link #getIcon()} 里现建就没这个问题，
     * 与 {@code HandSawCategory} 等老类别的写法一致。
     */
    private IDrawable icon;

    /**
     * @param recipeType    {@code ModJeiTypes.HAND_CRAFTING_GLOVE_MANUAL} / {@code ..._MOTORLESS}
     * @param titleKey      标题 lang key
     * @param secondaryIcon 类别图标的副图标：手动页置物台，无动力页动力合成器
     */
    public HandCraftingGloveCategory(IRecipeType<RecipeHolder<Recipe<CraftingInput>>> recipeType,
                                     String titleKey, ItemLike secondaryIcon) {
        this.recipeType = recipeType;
        this.titleKey = titleKey;
        this.secondaryIcon = secondaryIcon;
    }

    @Override
    public IRecipeType<RecipeHolder<Recipe<CraftingInput>>> getRecipeType() {
        return recipeType;
    }

    @Override
    public Component getTitle() {
        return Component.translatable(titleKey);
    }

    @Override
    public IDrawable getIcon() {
        if (icon == null) {
            icon = new TwoIconRenderer(ModItems.CRAFTING_GLOVE, secondaryIcon.asItem());
        }
        return icon;
    }

    @Override
    public int getHeight() {
        return 107;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder,
                          RecipeHolder<Recipe<CraftingInput>> holder, IFocusGroup focuses) {
        Recipe<CraftingInput> recipe = holder.value();

        builder.addOutputSlot(OUTPUT_X, OUTPUT_Y).add(resultStack(recipe));

        GloveGrid grid = gridOf(recipe);
        float scale = getScale(grid);
        int x = getXPadding(grid);
        int y = getYPadding(grid);

        IIngredientRenderer<ItemStack> renderer = new GloveIngredientRenderer(scale);
        float step = 19 * scale;
        for (int i = 0; i < grid.cells().size(); i++) {
            Optional<Ingredient> cell = grid.cells().get(i);
            if (cell.isEmpty()) {
                continue;
            }
            int xPosition = (int) (x + 1 + (i % grid.width()) * step);
            int yPosition = (int) (y + 1 + (i / grid.width()) * step);
            builder.addInputSlot(xPosition, yPosition)
                    .setCustomRenderer(VanillaTypes.ITEM_STACK, renderer)
                    .add(cell.get());
        }
    }

    /** 网格的原料格（含空格位）、列数、行数。 */
    private record GloveGrid(List<Optional<Ingredient>> cells, int width, int height) {
    }

    private static GloveGrid gridOf(Recipe<CraftingInput> recipe) {
        if (recipe instanceof ShapedRecipe shaped) {
            return new GloveGrid(shaped.getIngredients(), Math.max(1, shaped.getWidth()),
                    Math.max(1, shaped.getHeight()));
        }
        if (recipe instanceof MechanicalCraftingRecipe mechanical) {
            ShapedRecipePattern pattern = mechanical.raw();
            return new GloveGrid(pattern.ingredients(), Math.max(1, pattern.width()),
                    Math.max(1, pattern.height()));
        }
        // 无序配方：26.1 的 ShapelessRecipe 不暴露原料表，走 placementInfo。
        List<Ingredient> ingredients = recipe.placementInfo().ingredients();
        List<Optional<Ingredient>> cells = new ArrayList<>(ingredients.size());
        for (Ingredient ingredient : ingredients) {
            cells.add(Optional.of(ingredient));
        }
        return new GloveGrid(cells, 1, Math.max(1, ingredients.size()));
    }

    private static float getScale(GloveGrid grid) {
        return Math.min(1, MAX_SIZE / (19f * Math.max(grid.width(), grid.height())));
    }

    private static int getXPadding(GloveGrid grid) {
        return 3 + 50 - (int) (getScale(grid) * grid.width() * 19 * .5);
    }

    private static int getYPadding(GloveGrid grid) {
        return 3 + 50 - (int) (getScale(grid) * grid.height() * 19 * .5);
    }

    private static ItemStack resultStack(Recipe<CraftingInput> recipe) {
        if (recipe instanceof MechanicalCraftingRecipe mechanical) {
            return mechanical.result().create();
        }
        List<RecipeDisplay> displays = recipe.display();
        if (!displays.isEmpty()) {
            SlotDisplay result = displays.getFirst().result();
            if (result instanceof SlotDisplay.ItemStackSlotDisplay stackDisplay) {
                return stackDisplay.stack().create();
            }
            if (Minecraft.getInstance().level != null) {
                try {
                    return result.resolveForFirstStack(
                            SlotDisplayContext.fromLevel(Minecraft.getInstance().level));
                } catch (RuntimeException ignored) {
                    // 解不出来就给空槽，不在 JEI 渲染线程抛错
                }
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public void draw(RecipeHolder<Recipe<CraftingInput>> holder, IRecipeSlotsView slotsView,
                     GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
        Recipe<CraftingInput> recipe = holder.value();
        GloveGrid grid = gridOf(recipe);
        float scale = getScale(grid);

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(getXPadding(grid), getYPadding(grid));
        for (int row = 0; row < grid.height(); row++) {
            for (int col = 0; col < grid.width(); col++) {
                int index = row * grid.width() + col;
                if (index >= grid.cells().size()) {
                    break;
                }
                if (grid.cells().get(index).isEmpty()) {
                    continue;
                }
                pose.pushMatrix();
                pose.translate(col * 19 * scale, row * 19 * scale);
                pose.scale(scale, scale);
                AllGuiTextures.JEI_SLOT.render(graphics, 0, 0);
                pose.popMatrix();
            }
        }
        pose.popMatrix();

        AllGuiTextures.JEI_SLOT.render(graphics, SLOT_BG_X, SLOT_BG_Y);
        AllGuiTextures.JEI_DOWN_ARROW.render(graphics, ARROW_X, ARROW_Y);
        AnimatedCraftingGloveDepot.draw(graphics, DEPOT_X, DEPOT_Y);

        int amount = 0;
        for (Optional<Ingredient> cell : grid.cells()) {
            if (cell.isEmpty()) {
                continue;
            }
            amount++;
        }
        Font font = Minecraft.getInstance().font;
        graphics.text(font, String.valueOf(amount), COUNT_X, COUNT_Y, 0xFFFFFF);
    }

    /** 网格内格子的渲染器：按缩放画物品 + 缩略数量（照抄上游 {@code CrafterIngredientRenderer}）。 */
    private static final class GloveIngredientRenderer implements IIngredientRenderer<ItemStack> {

        private final float scale;

        private GloveIngredientRenderer(float scale) {
            this.scale = scale;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, ItemStack ingredient) {
            Matrix3x2fStack pose = graphics.pose();
            pose.pushMatrix();
            pose.scale(scale, scale);
            if (ingredient != null) {
                Minecraft minecraft = Minecraft.getInstance();
                Font font = getFontRenderer(minecraft, ingredient);
                graphics.item(ingredient, 0, 0);
                graphics.itemDecorations(font, ingredient, 0, 0, null);
            }
            pose.popMatrix();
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
            try {
                return ingredient.getTooltipLines(Item.TooltipContext.of(minecraft.level), minecraft.player,
                        tooltipFlag);
            } catch (RuntimeException | LinkageError e) {
                List<Component> list = new ArrayList<>();
                MutableComponent crash = Component.translatable("jei.tooltip.error.crash");
                list.add(crash.withStyle(ChatFormatting.RED));
                return list;
            }
        }
    }
}
