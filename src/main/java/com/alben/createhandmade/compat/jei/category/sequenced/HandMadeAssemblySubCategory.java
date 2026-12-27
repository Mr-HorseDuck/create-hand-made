package com.alben.createhandmade.compat.jei.category.sequenced;

import com.alben.createhandmade.recipe.HandMadeApplicationRecipe;
import com.alben.createhandmade.recipe.HandMadeAssembly;
import com.alben.createhandmade.recipe.HandMadeFillingRecipe;
import com.alben.createhandmade.recipe.HandMadeTool;
import com.alben.createhandmade.recipe.HandMadeToolRecipeLike;
import com.zurrtum.create.client.catnip.gui.element.GuiGameElement;
import com.zurrtum.create.client.compat.jei.CreateCategory;
import com.zurrtum.create.client.foundation.gui.AllGuiTextures;
import com.zurrtum.create.content.processing.recipe.ProcessingOutput;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;

import java.util.List;

/**
 * 手工组装里「普通工具步骤」（冲压 / 应用 / 切削 / 碾磨 / 搅拌 / 注液 / 点涂）的显示
 * （对应上游 0.8.1 的 {@code HandMadeAssemblySubCategory}）。
 *
 * <p><b>为什么不是子类</b>：上游继承 Create 的 {@code SequencedAssemblySubCategory}，而
 * Create Fly 26.1.2 没有这个类（已用 jar 清单核实）。本项目的
 * {@code HandSequencedAssemblyCategory} 直接继承 {@code CreateCategory}，步骤槽位全部在
 * {@code setRecipe(...)} 里逐列摆放 —— 这里做成一个纯静态助手，按上游 0.8.1 的列布局
 * （25px 宽：附加物在 {@code y=15}、工具图标在 {@code y=50}、副产物在 {@code y=68}）摆放。</p>
 *
 * <h3>26.1 适配</h3>
 * <ul>
 *   <li>上游 {@code draw} 用 {@code PoseStack.translate(x, y, 200)} +
 *       {@code graphics.renderItem(stack, 0, 0)} 画工具；26.1 没有 {@code renderItem}，
 *       改用 Create Fly 的 {@link GuiGameElement#of(ItemStack)}（物品路径自带 GUI 光照），
 *       {@code at(x, y, z)} 定位盒子的左上角，{@code scale(1)} 即 16×16。</li>
 *   <li>副产物槽照抄 Create Fly 自己的 {@code SequencedAssemblyCategory}：用
 *       {@link CreateCategory#addChanceSlot} —— 概率 &lt; 1 自动画 {@code JEI_CHANCE_SLOT} 背景
 *       并挂 Create 的 {@code recipe.processing.chance} 提示（与上游自己的
 *       {@code create_hand_made.recipe.assembly.chance} 等价，因此不新增语言键）。</li>
 *   <li>附加物槽用 {@code RENDER_ONLY}（JEI 29.47 没有 {@code CATALYST}），与
 *       {@link BellowsAssemblySubCategory} 的触媒槽一致：只展示、不参与聚焦搜索。</li>
 * </ul>
 */
public final class HandMadeAssemblySubCategory {

    /** 一列宽（与 HandSequencedAssemblyCategory.STEP_WIDTH 一致）。 */
    public static final int WIDTH = 25;
    /** 列内槽位横向留白。 */
    public static final int SLOT_DX = 4;
    /** 附加物（应用步骤的手持物 / 注液步骤的流体）槽 y。 */
    public static final int SLOT_Y = 15;
    /** 连接箭头横向宽（居中）。 */
    public static final int CONNECT_W = 18;
    /** 连接箭头 y（工具图标上方 2px）。 */
    public static final int CONNECT_Y = 34;
    /** 工具图标 x 偏移。 */
    public static final int TOOL_DX = 4;
    /** 工具图标 y。 */
    public static final int TOOL_Y = 50;
    /** 副产物槽相对列的 x 偏移。 */
    public static final int BYPRODUCT_SLOT_DX = 4;
    /** 副产物槽 y。 */
    public static final int BYPRODUCT_SLOT_Y = 68;

    private HandMadeAssemblySubCategory() {
    }

    /**
     * 摆一列普通步骤的槽位：附加物（应用 / 注液）、工具图标槽、第一件副产物。
     *
     * @param x 列的左边界（像素）
     */
    public static void addStep(IRecipeLayoutBuilder builder, Recipe<?> step, int x) {
        // 附加物：26.1 的步骤是解析后的普通配方，只有应用与注液有附加需求
        if (step instanceof HandMadeApplicationRecipe application && application.ingredient() != null) {
            builder.addSlot(RecipeIngredientRole.RENDER_ONLY, x + SLOT_DX, SLOT_Y)
                    .setBackground(CreateCategory.SLOT, -1, -1)
                    .add(application.ingredient());
        } else if (step instanceof HandMadeFillingRecipe filling && filling.fluidIngredient() != null) {
            CreateCategory.addFluidSlot(builder, x + SLOT_DX, SLOT_Y, filling.fluidIngredient());
        }

        // 工具图标：与上游一样，悬停时只显示物品名（产物 / 说明文字在类别自己的 tooltip 里）
        Item tool = toolItem(step);
        if (tool != null) {
            builder.addSlot(RecipeIngredientRole.RENDER_ONLY, x + TOOL_DX, TOOL_Y)
                    .setBackground(CreateCategory.SLOT, -1, -1)
                    .add(new ItemStack(tool));
        }

        // 副产物：第一步结果 results[0] 是过渡物品占位，stepByproducts 取 results[1..]
        List<ProcessingOutput> byproducts = HandMadeAssembly.stepByproducts(step);
        if (!byproducts.isEmpty()) {
            CreateCategory.addChanceSlot(builder, x + BYPRODUCT_SLOT_DX, BYPRODUCT_SLOT_Y,
                    byproducts.getFirst());
        }
    }

    /**
     * 画一列普通步骤的装饰：连接箭头 + 工具图标。
     *
     * <p>箭头在 {@code (x + (25-18)/2, 34)}，工具图标在 {@code (x+4, 50)}（25px 列里居中：
     * 4 + 16 + 5）。风箱步骤由 {@link BellowsAssemblySubCategory#draw} 负责，类别按步骤类型分派。</p>
     */
    public static void draw(GuiGraphicsExtractor graphics, Recipe<?> step, int x) {
        Item tool = toolItem(step);
        if (tool == null) {
            return;
        }
        AllGuiTextures.JEI_DOWN_ARROW.render(graphics, x + (WIDTH - CONNECT_W) / 2, CONNECT_Y);
        // scale = 1 且无旋转时 GuiGameElement 内部就是 2D 直画（graphics.item），但它要先建一个
        // ItemTransformRenderKey（里面有 appendItemLayers 解析）—— 这里直接走 2D 路径，
        // 并且用物品自带的共享实例，每帧零分配。
        graphics.item(tool.getDefaultInstance(), x + TOOL_DX, TOOL_Y);
    }

    /** 步骤归属的工具物品；没有工具（或工具未映射物品）返回 {@code null}。 */
    private static Item toolItem(Recipe<?> step) {
        HandMadeTool tool = null;
        if (step instanceof HandMadeApplicationRecipe application) {
            tool = application.getTool();
        } else if (step instanceof HandMadeFillingRecipe filling) {
            tool = filling.getTool();
        } else if (step instanceof HandMadeToolRecipeLike like) {
            tool = like.getTool();
        }
        return HandMadeAssembly.toolItem(tool);
    }
}
