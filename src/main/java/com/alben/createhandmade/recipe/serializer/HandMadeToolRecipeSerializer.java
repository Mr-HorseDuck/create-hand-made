package com.alben.createhandmade.recipe.serializer;

import com.alben.createhandmade.recipe.HandMadeToolRecipeLike;
import com.alben.createhandmade.recipe.ToolType;
import com.alben.createhandmade.recipe.type.*;
import com.google.gson.JsonObject;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingRecipeSerializer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraftforge.items.wrapper.RecipeWrapper;

import java.util.HashMap;
import java.util.Map;

/**
 * create_hand_made:tool_recipe 的 serializer。
 *
 * 按 JSON 里的 tool 字段，把解析分派到对应家族的 ProcessingRecipeSerializer。
 * 委托完成后写入 tool 归属。
 */
public class HandMadeToolRecipeSerializer
        implements RecipeSerializer<ProcessingRecipe<RecipeWrapper>> {

    private static final String TOOL_FIELD = "tool";

    /** tool → 家族 delegate */
    private static final Map<ToolType, ProcessingRecipeSerializer<?>> DELEGATES = new HashMap<>();

    static {
        DELEGATES.put(ToolType.HAND_SAW,
                new ProcessingRecipeSerializer<>(HandMadeRecipes.Cutting::new));
        DELEGATES.put(ToolType.PRESS_HAMMER_DEPOT,
                new ProcessingRecipeSerializer<>(HandMadeRecipes.Pressing::new));
        // 碾磨家族：研钵 + 碾钵共用同一个配方类
        DELEGATES.put(ToolType.MORTAR,
                new ProcessingRecipeSerializer<>(HandMadeRecipes.Crushing::new));
        DELEGATES.put(ToolType.CRUSHER_MORTAR,
                new ProcessingRecipeSerializer<>(HandMadeRecipes.Crushing::new));
        // 注液家族：灌注枪
        DELEGATES.put(ToolType.INFUSION_GUN,
                new ProcessingRecipeSerializer<>(HandMadeRecipes.Filling::new));
        // 应用家族：指杆
        DELEGATES.put(ToolType.POINTER,
                new ProcessingRecipeSerializer<>(HandMadeRecipes.Application::new));
        // ★ 工作盆家族：冲压锤 · 工作盆 + 搅拌杖
        DELEGATES.put(ToolType.PRESS_HAMMER_BASIN,
                new ProcessingRecipeSerializer<>(HandMadeRecipes.Tool::new));
        DELEGATES.put(ToolType.STIRRING_STAFF,
                new ProcessingRecipeSerializer<>(HandMadeRecipes.Tool::new));
    }

    @SuppressWarnings("unchecked")
    private static ProcessingRecipeSerializer<ProcessingRecipe<RecipeWrapper>> delegateFor(ToolType tool) {
        return (ProcessingRecipeSerializer<ProcessingRecipe<RecipeWrapper>>) DELEGATES.get(tool);
    }

    @Override
    public ProcessingRecipe<RecipeWrapper> fromJson(ResourceLocation id, JsonObject json) {
        ToolType tool = readToolOrThrow(json);

        ProcessingRecipeSerializer<ProcessingRecipe<RecipeWrapper>> delegate = delegateFor(tool);
        if (delegate == null) {
            throw new IllegalArgumentException(
                    "Tool '" + tool.id + "' does not support exclusive recipes yet");
        }

        ProcessingRecipe<RecipeWrapper> recipe = delegate.fromJson(id, json);
        ((HandMadeToolRecipeLike) recipe).setTool(tool);

        // ★ 注液家族必须有至少一个流体输入
        //   Create 的 validate 只检查上限，不检查下限——没有流体输入的配方能加载成功，
        //   然后在工具侧 getRequiredFluid() 抛 IllegalStateException，运行时崩。
        //   所以这里在加载期直接拒绝。
        if (tool == ToolType.INFUSION_GUN && recipe.getFluidIngredients().isEmpty()) {
            throw new IllegalArgumentException(
                    "Filling L3 recipe '" + id + "' must declare at least one fluid ingredient");
        }

        // ★ 物品输入的下限：Create 的 ProcessingRecipe#validate 只查上限。家族类的 matches() 直接取
        //   ingredients[0]（指杆还要 get(1) 当手持物），写少了能在加载期通过，运行时却抛
        //   IndexOutOfBounds / IllegalStateException，还会打断该工具整条 L3 查询。这里加载期就拒绝。
        int itemInputs = recipe.getIngredients().size();
        if (tool == ToolType.POINTER && itemInputs < 2) {
            throw new IllegalArgumentException("Item Application L3 recipe '" + id
                    + "' (tool pointer) must declare at least 2 item ingredients (target + held item)");
        }
        if ((tool == ToolType.HAND_SAW || tool == ToolType.PRESS_HAMMER_DEPOT || tool == ToolType.INFUSION_GUN)
                && itemInputs < 1) {
            throw new IllegalArgumentException("Tool recipe '" + id + "' (tool " + tool.id
                    + ") must declare at least one item ingredient");
        }

        return recipe;
    }

    @Override
    public void toNetwork(FriendlyByteBuf buf, ProcessingRecipe<RecipeWrapper> recipe) {
        ToolType tool = ((HandMadeToolRecipeLike) recipe).getTool();
        // ★ 线上格式必须自洽：原来 tool 为 null 时写的是 HAND_SAW，却按 null 去取 delegate
        //   → 枚举写了、负载没写，客户端读的时候会拿 HAND_SAW 的 delegate 去读不存在的负载，
        //   整条配方流的游标错位（审计 R11）。现在按「实际写进缓冲的那个 tool」取 delegate，
        //   与 fromNetwork 的读法严格对称，格式不变、不需要升协议号。
        ToolType wire = tool != null ? tool : ToolType.HAND_SAW;
        buf.writeEnum(wire);

        ProcessingRecipeSerializer<ProcessingRecipe<RecipeWrapper>> delegate = delegateFor(wire);
        if (delegate != null) {
            delegate.toNetwork(buf, recipe);
        }
    }

    @Override
    public ProcessingRecipe<RecipeWrapper> fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
        ToolType tool = buf.readEnum(ToolType.class);

        ProcessingRecipeSerializer<ProcessingRecipe<RecipeWrapper>> delegate = delegateFor(tool);
        if (delegate == null) {
            throw new IllegalStateException(
                    "Received exclusive recipe for unsupported tool: " + tool);
        }

        ProcessingRecipe<RecipeWrapper> recipe = delegate.fromNetwork(id, buf);
        ((HandMadeToolRecipeLike) recipe).setTool(tool);
        return recipe;
    }

    private static ToolType readToolOrThrow(JsonObject json) {
        String toolId = GsonHelper.getAsString(json, TOOL_FIELD);
        ToolType tool = ToolType.byId(toolId);
        if (tool == null) {
            throw new IllegalArgumentException("Unknown tool: '" + toolId + "'");
        }
        return tool;
    }
}
