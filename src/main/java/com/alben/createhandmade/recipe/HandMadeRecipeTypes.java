package com.alben.createhandmade.recipe;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.recipe.serializer.HandMadeBellowsRecipeSerializer;
import com.alben.createhandmade.recipe.serializer.HandMadeCraftingGloveRecipeSerializer;
import com.alben.createhandmade.recipe.serializer.HandMadeSequencedAssemblyRecipeSerializer;
import com.alben.createhandmade.recipe.serializer.HandMadeStonecuttingRecipeSerializer;
import com.alben.createhandmade.recipe.serializer.HandMadeToolRecipeSerializer;
import com.alben.createhandmade.recipe.type.HandMadeRecipes;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.foundation.recipe.IRecipeTypeInfo;
import io.github.fabricators_of_create.porting_lib.transfer.item.RecipeWrapper;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.function.Supplier;

/**
 * 本模组自己的 RecipeType / RecipeSerializer 注册表（L3 独占层）。
 *
 * <p>Fabric 移植：Forge 的 {@code DeferredRegister} / {@code RegistryObject} 在 Fabric 上不存在，
 * 这里改成「静态实例 + {@code Supplier} 公开字段」的两段式 —— 实例在类加载时构造，
 * 真正写入 {@link BuiltInRegistries} 发生在 {@link #register()}，由主入口在注册表冻结前调用。
 * 公开字段保持 {@code Supplier} 形态，因此外部一律 {@code XXX.get()} 的调用点无需改动。</p>
 */
public class HandMadeRecipeTypes {

    private static final String MODID = CreateHandMade.MODID;

    private static boolean registered;

    // ==================== 实例（类加载时构造，register() 时写入注册表） ====================

    // PORT NOTE: 1.20.1 mojmap 的 RecipeType 只是接口，没有 Forge 的 RecipeType.simple(...)；
    // 用匿名实现承载，实际的 Registry.register 仍在 register() 里做。
    private static final RecipeType<HandMadeRecipes.Stonecutting> STONECUTTING_TYPE =
            new RecipeType<HandMadeRecipes.Stonecutting>() {
                @Override public String toString() { return MODID + ":stonecutting_recipe"; }
            };
    private static final RecipeSerializer<HandMadeRecipes.Stonecutting> STONECUTTING_SERIALIZER_IMPL =
            new HandMadeStonecuttingRecipeSerializer();

    @SuppressWarnings("rawtypes")
    private static final RecipeType<ProcessingRecipe<RecipeWrapper>> TOOL_TYPE =
            new RecipeType<ProcessingRecipe<RecipeWrapper>>() {
                @Override public String toString() { return MODID + ":tool_recipe"; }
            };
    private static final RecipeSerializer<ProcessingRecipe<RecipeWrapper>> TOOL_SERIALIZER_IMPL =
            new HandMadeToolRecipeSerializer();

    private static final RecipeType<HandMadeRecipes.Bellows> BELLOWS_TYPE =
            new RecipeType<HandMadeRecipes.Bellows>() {
                @Override public String toString() { return MODID + ":bellows_recipe"; }
            };
    private static final RecipeSerializer<HandMadeRecipes.Bellows> BELLOWS_SERIALIZER_IMPL =
            new HandMadeBellowsRecipeSerializer();

    private static final RecipeType<HandMadeSequencedAssemblyRecipe> HAND_SEQUENCED_ASSEMBLY_TYPE =
            new RecipeType<HandMadeSequencedAssemblyRecipe>() {
                @Override public String toString() { return MODID + ":hand_sequenced_assembly"; }
            };
    private static final RecipeSerializer<HandMadeSequencedAssemblyRecipe> HAND_SEQUENCED_ASSEMBLY_SERIALIZER_IMPL =
            new HandMadeSequencedAssemblyRecipeSerializer();

    // ==================== 对外字段（保持 .get() 调用点不变） ====================

    public static final Supplier<RecipeType<HandMadeRecipes.Stonecutting>> STONECUTTING_RECIPE =
            () -> STONECUTTING_TYPE;

    public static final Supplier<RecipeSerializer<HandMadeRecipes.Stonecutting>> STONECUTTING_SERIALIZER =
            () -> STONECUTTING_SERIALIZER_IMPL;

    /**
     * create_hand_made:tool_recipe —— 通用 L3 独占类型。
     *
     * <p>泛型升到 {@code ProcessingRecipe<RecipeWrapper>}，同时容纳所有家族：
     * {@link HandMadeRecipes.Cutting} / {@link HandMadeRecipes.Pressing} / ...
     * 按 JSON 的 tool 字段分派。</p>
     */
    public static final Supplier<RecipeType<ProcessingRecipe<RecipeWrapper>>> TOOL_RECIPE =
            () -> TOOL_TYPE;

    /** 按 tool 字段分派到对应家族 serializer 的自定义实现。 */
    public static final Supplier<RecipeSerializer<ProcessingRecipe<RecipeWrapper>>> TOOL_SERIALIZER =
            () -> TOOL_SERIALIZER_IMPL;

    /** IRecipeTypeInfo 包装，供 ProcessingRecipe 构造使用。 */
    public static final IRecipeTypeInfo TOOL_RECIPE_INFO = new IRecipeTypeInfo() {
        @Override
        public ResourceLocation getId() {
            return id("tool_recipe");
        }

        @SuppressWarnings("unchecked")
        @Override
        public <T extends RecipeSerializer<?>> T getSerializer() {
            return (T) TOOL_SERIALIZER_IMPL;
        }

        @SuppressWarnings("unchecked")
        @Override
        public <T extends RecipeType<?>> T getType() {
            return (T) TOOL_TYPE;
        }
    };

    public static final Supplier<RecipeType<HandMadeRecipes.Bellows>> BELLOWS_RECIPE =
            () -> BELLOWS_TYPE;

    public static final Supplier<RecipeSerializer<HandMadeRecipes.Bellows>> BELLOWS_SERIALIZER =
            () -> BELLOWS_SERIALIZER_IMPL;

    public static final IRecipeTypeInfo BELLOWS_RECIPE_INFO = new IRecipeTypeInfo() {
        @Override
        public ResourceLocation getId() {
            return id("bellows_recipe");
        }

        @SuppressWarnings("unchecked")
        @Override
        public <T extends RecipeSerializer<?>> T getSerializer() {
            return (T) BELLOWS_SERIALIZER_IMPL;
        }

        @SuppressWarnings("unchecked")
        @Override
        public <T extends RecipeType<?>> T getType() {
            return (T) BELLOWS_TYPE;
        }
    };

    /**
     * L3 通用类型的完整 id：序列组装的步骤必须是这个 type，加载期用它做校验。
     */
    public static final String TOOL_RECIPE_ID = MODID + ":tool_recipe";

    /**
     * 风箱独占类型的完整 id。
     *
     * <p>序列组装的 {@code sequence} 里也可以写风箱步骤（它实现 {@code HandMadeAssemblyStep}），
     * 那一步的 {@code type} 就是这个 —— 加载期校验要放行两种 id。</p>
     */
    public static final String BELLOWS_RECIPE_ID = MODID + ":bellows_recipe";

    /**
     * create_hand_made:hand_sequenced_assembly —— 手搓专属序列组装。
     *
     * <p>与 Create 的 {@code create:sequenced_assembly} 是<b>两个独立类型</b>：
     * 原版机器（部署器 / 压床 / 机械锯 / 注液器）只查 Create 自己的桶，看不到本类型；
     * 本类型只有本模组的手搓工具会查询并推进（见
     * {@link HandMadeSequencedAssemblyRecipe#getStepRecipe}）。</p>
     *
     * <p>JSON 字段与原版一致，{@code type} 换成 {@code create_hand_made:hand_sequenced_assembly} 即可；
     * 但 {@code sequence} 里的每一步必须是本模组的 L3 配方（{@code create_hand_made:tool_recipe}），
     * serializer 会在加载期校验。</p>
     */
    public static final Supplier<RecipeType<HandMadeSequencedAssemblyRecipe>> HAND_SEQUENCED_ASSEMBLY =
            () -> HAND_SEQUENCED_ASSEMBLY_TYPE;

    public static final Supplier<RecipeSerializer<HandMadeSequencedAssemblyRecipe>> HAND_SEQUENCED_ASSEMBLY_SERIALIZER =
            () -> HAND_SEQUENCED_ASSEMBLY_SERIALIZER_IMPL;

    // ==================== crafting_glove_recipe（合成手套 L3 独占） ====================

    private static final RecipeType<HandMadeCraftingGloveRecipe> CRAFTING_GLOVE_RECIPE_TYPE =
            new RecipeType<HandMadeCraftingGloveRecipe>() {
                @Override public String toString() { return MODID + ":crafting_glove_recipe"; }
            };
    private static final RecipeSerializer<HandMadeCraftingGloveRecipe> CRAFTING_GLOVE_SERIALIZER_IMPL =
            new HandMadeCraftingGloveRecipeSerializer();

    /**
     * create_hand_made:crafting_glove_recipe —— 合成手套专属的有序配方（L3 独占）。
     * 只有合成手套的网格检测会查询本类型；原版工作台 / Create 动力合成器看不到。
     */
    public static final Supplier<RecipeType<HandMadeCraftingGloveRecipe>> CRAFTING_GLOVE_RECIPE =
            () -> CRAFTING_GLOVE_RECIPE_TYPE;

    public static final Supplier<RecipeSerializer<HandMadeCraftingGloveRecipe>> CRAFTING_GLOVE_SERIALIZER =
            () -> CRAFTING_GLOVE_SERIALIZER_IMPL;

    private HandMadeRecipeTypes() {
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(MODID, path);
    }

    /**
     * 把所有类型与序列化器写入 {@link BuiltInRegistries}。
     *
     * <p>必须在注册表冻结之前（mod 初始化的最早阶段）调用一次，且幂等。</p>
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void register() {
        if (registered) return;
        registered = true;

        Registry.register(BuiltInRegistries.RECIPE_TYPE, id("stonecutting_recipe"), STONECUTTING_TYPE);
        Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, id("stonecutting_recipe"), STONECUTTING_SERIALIZER_IMPL);

        Registry.register(BuiltInRegistries.RECIPE_TYPE, id("tool_recipe"), TOOL_TYPE);
        Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, id("tool_recipe"), TOOL_SERIALIZER_IMPL);

        Registry.register(BuiltInRegistries.RECIPE_TYPE, id("bellows_recipe"), BELLOWS_TYPE);
        Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, id("bellows_recipe"), BELLOWS_SERIALIZER_IMPL);

        Registry.register(BuiltInRegistries.RECIPE_TYPE, id("hand_sequenced_assembly"), HAND_SEQUENCED_ASSEMBLY_TYPE);
        Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, id("hand_sequenced_assembly"),
                HAND_SEQUENCED_ASSEMBLY_SERIALIZER_IMPL);

        Registry.register(BuiltInRegistries.RECIPE_TYPE, id("crafting_glove_recipe"), CRAFTING_GLOVE_RECIPE_TYPE);
        Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, id("crafting_glove_recipe"),
                CRAFTING_GLOVE_SERIALIZER_IMPL);
    }
}
