package com.alben.createhandmade.compat.emi;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * ★ 通用 EMI 配方：自己摆槽位，坐标以配方左上角为原点（像素）。
 *
 * <p>不继承 Create 的 JEI 类别布局（那套依赖 {@code CreateRecipeCategory}，是 JEI 专用），
 * 所以这里用最简单的「输入槽 → 箭头 → 输出槽」排法，坐标由 {@link EmiLayouts} 统一算。
 * {@code width}/{@code height} 决定 EMI 里的画布尺寸（会自动居中，超界的控件会被裁掉）。</p>
 *
 * <p>{@link #output} 里传入的 {@code EmiStack} 会同时进 {@code outputs}，
 * 于是 EMI 的「这个物品怎么来 / 用来做什么」反查、配方树都能正常工作；
 * {@link #catalyst} 只进 {@code catalysts}，用于「用工具/介质」这类不消耗的东西。</p>
 */
public class HandMadeEmiRecipe extends BasicEmiRecipe {

    private record Slot(EmiIngredient stack, int x, int y) {
    }

    private record Label(Component text, int x, int y, int color) {
    }

    private final List<Slot> slots = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private int arrowX = -1;
    private int arrowY = -1;

    public HandMadeEmiRecipe(EmiRecipeCategory category, ResourceLocation id, int width, int height) {
        super(category, id, width, height);
    }

    public HandMadeEmiRecipe input(EmiIngredient stack, int x, int y) {
        if (stack != null && !stack.isEmpty()) {
            inputs.add(stack);
            slots.add(new Slot(stack, x, y));
        }
        return this;
    }

    public HandMadeEmiRecipe catalyst(EmiIngredient stack, int x, int y) {
        if (stack != null && !stack.isEmpty()) {
            catalysts.add(stack);
            slots.add(new Slot(stack, x, y));
        }
        return this;
    }

    public HandMadeEmiRecipe output(EmiStack stack, int x, int y) {
        if (stack != null && !stack.isEmpty()) {
            outputs.add(stack);
            slots.add(new Slot(stack, x, y));
        }
        return this;
    }

    public HandMadeEmiRecipe label(Component text, int x, int y) {
        labels.add(new Label(text, x, y, 0x404040));
        return this;
    }

    /** 箭头左上角；不设就不画。 */
    public HandMadeEmiRecipe arrow(int x, int y) {
        this.arrowX = x;
        this.arrowY = y;
        return this;
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        for (Slot slot : slots) {
            widgets.addSlot(slot.stack, slot.x, slot.y).drawBack(true);
        }
        if (arrowX >= 0) {
            widgets.addFillingArrow(arrowX, arrowY, 10000);
        }
        for (Label label : labels) {
            widgets.addText(label.text, label.x, label.y, label.color, false);
        }
    }
}
