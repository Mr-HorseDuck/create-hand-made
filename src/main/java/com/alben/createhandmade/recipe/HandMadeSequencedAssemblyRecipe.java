package com.alben.createhandmade.recipe;

import com.alben.createhandmade.CreateHandMade;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.zurrtum.create.content.processing.recipe.ProcessingOutput;
import com.zurrtum.create.content.processing.sequenced.SequencedAssemblyRecipe;
import com.zurrtum.create.foundation.recipe.CreateRecipe;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 手工序列组装（{@code create_hand_made:hand_sequenced_assembly}）的配方外壳。
 *
 * <p><b>为什么是「包装 + 复用 Create 的编解码器」而不是 1.21 的继承：</b>
 * 26.1 Create Fly 的 {@link SequencedAssemblyRecipe} 是 {@code final} record，无法继承；
 * 它也没有 1.21 的 {@code SequencedRecipe} / {@code IAssemblyRecipe} / 静态
 * {@code getRecipe(...)}。它把 JSON 里的 {@code sequence} 在 <b>解码期</b>展开成一堆普通配方
 * （每步一条，独立 id），写进 {@link SequencedAssemblyRecipe#GENERATE_RECIPES}，再由
 * Create 的 {@code RecipeManagerMixin} 合并进配方表。这里原样复用
 * {@link SequencedAssemblyRecipe#MAP_CODEC} / {@link SequencedAssemblyRecipe#STREAM_CODEC}，
 * 于是展开、占位符替换、进度组件、junk 末步全部与 {@code create:sequenced_assembly} 一致。</p>
 *
 * <p><b>执行：</b>展开出来的步骤是普通配方，手工具的配方池（{@code HandMadeRecipePool}）会
 * 照常查到它们；{@link HandMadeRecipePool} 把步骤排到普通配方前面（先命中步骤），并对
 * {@code SequencedAssemblyRecipe.GENERATE_RECIPES} 里的 id 豁免 L2 过滤。因此不需要给
 * 6 个工具加任何新查询路径。</p>
 *
 * <p><b>与上游 1.21 的差异：</b>JSON 形状按 26.x：{@code result} 是单产物
 * （{@link ProcessingOutput}），可选 {@code junks}；而不是上游的 {@code results} 列表。
 * 字段语义（{@code ingredient} / {@code transitional_item} / {@code sequence} /
 * {@code loops} / {@code $ingredient} / {@code $result}）与 Create 完全一致。</p>
 */
public record HandMadeSequencedAssemblyRecipe(SequencedAssemblyRecipe delegate)
        implements CreateRecipe<SingleRecipeInput> {

    /**
     * 没有「步骤执行器」的工具：工作盆家族（冲压锤工作盆两支、搅拌杖三支）与切石。
     * 用它们写步骤能解码，但游戏里没有任何工具会去推进 —— 解码期 WARN。
     */
    private static final Set<HandMadeTool> TOOLS_WITHOUT_STEP_EXECUTOR = EnumSet.of(
            HandMadeTool.PRESS_HAMMER_BASIN,
            HandMadeTool.PRESS_HAMMER_AUTO_SQUARE,
            HandMadeTool.STIRRING_STAFF,
            HandMadeTool.STIRRING_STAFF_AUTO_SHAPELESS,
            HandMadeTool.STIRRING_STAFF_AUTO_BREWING,
            HandMadeTool.HAND_SAW_STONECUTTING);

    public static final MapCodec<HandMadeSequencedAssemblyRecipe> MAP_CODEC =
            SequencedAssemblyRecipe.MAP_CODEC.flatXmap(
                    HandMadeSequencedAssemblyRecipe::fromDecoded,
                    recipe -> DataResult.success(recipe.delegate()));

    public static final StreamCodec<RegistryFriendlyByteBuf, HandMadeSequencedAssemblyRecipe> STREAM_CODEC =
            SequencedAssemblyRecipe.STREAM_CODEC.map(
                    HandMadeSequencedAssemblyRecipe::new,
                    HandMadeSequencedAssemblyRecipe::delegate);

    /** 本类型的 {@link RecipeType}（{@code create_hand_made:hand_sequenced_assembly}）。 */
    @SuppressWarnings("unchecked")
    public static RecipeType<HandMadeSequencedAssemblyRecipe> recipeType() {
        return (RecipeType<HandMadeSequencedAssemblyRecipe>) (RecipeType<?>)
                HandMadeRecipeTypes.HAND_SEQUENCED_ASSEMBLY.getType();
    }

    private static DataResult<HandMadeSequencedAssemblyRecipe> fromDecoded(SequencedAssemblyRecipe delegate) {
        // 空 sequence 的配方永远推不动（getStepRecipe 拿不到任何步骤），留在表里只会让查看器
        // 拿着空列表去取下标。直接丢弃这一条：DataResult.error 只影响当前配方，
        // 与「抛异常让整个 RecipeManager 加载失败」是两件事。
        if (delegate.sequence().isEmpty()) {
            return DataResult.error(() -> "[hand_sequenced_assembly] empty 'sequence' -- recipe dropped, "
                    + "it can never advance");
        }
        warnAboutBadSteps(delegate);
        return DataResult.success(new HandMadeSequencedAssemblyRecipe(delegate));
    }

    /**
     * 解码期防呆：只 WARN 不抛异常 —— MapCodec 里抛错会让整个 {@code RecipeManager}
     * 加载失败（专用服务器直接起不来），代价远大于一条坏配方。
     */
    private static void warnAboutBadSteps(SequencedAssemblyRecipe recipe) {
        List<Recipe<?>> sequence = recipe.sequence();
        if (sequence.isEmpty()) {
            return;
        }
        int loops = Math.max(1, recipe.loops());
        int baseSteps = Math.max(1, sequence.size() / loops);
        Set<String> warned = new HashSet<>();

        for (int i = 0; i < Math.min(baseSteps, sequence.size()); i++) {
            Recipe<?> step = sequence.get(i);

            if (!(step instanceof HandMadeAssemblyStep)) {
                if (warned.add("type:" + step.getClass().getName())) {
                    CreateHandMade.LOGGER.warn(
                            "[hand_sequenced_assembly] step #{} '{}' is NOT a hand-crafted step; this recipe will "
                                    + "never advance. Only create_hand_made:tool_recipe / bellows_recipe steps are "
                                    + "supported here -- use create:sequenced_assembly for machine steps.",
                            i + 1, step.getClass().getSimpleName());
                }
                continue;
            }

            // 风箱步骤没有 tool 字段（按 fan_type 归类），不走工具执行器告警。
            if (!(step instanceof HandMadeToolRecipeLike like)) {
                continue;
            }

            HandMadeTool tool = like.getTool();
            if (tool == null || TOOLS_WITHOUT_STEP_EXECUTOR.contains(tool)) {
                if (warned.add("tool:" + tool)) {
                    CreateHandMade.LOGGER.warn(
                            "[hand_sequenced_assembly] step #{} uses tool '{}' which has NO step executor; "
                                    + "this step will never advance. Use a depot / belt / offhand tool instead.",
                            i + 1, tool == null ? "null" : tool.name().toLowerCase(java.util.Locale.ROOT));
                }
            }
        }

        ItemStackTemplate transitional = recipe.transitionalItem();
        // 解码期不能调用 create()：此时注册表组件尚未绑定，会抛 "Components not bound yet" 让整次配方加载失败。
        if (transitional == null || transitional.count() <= 0) {
            CreateHandMade.LOGGER.warn(
                    "[hand_sequenced_assembly] 'transitional_item' is empty; this recipe will never advance.");
        }
    }

    // ==================== 配方本体 ====================

    @SuppressWarnings("unchecked")
    @Override
    public RecipeType<? extends Recipe<SingleRecipeInput>> getType() {
        return (RecipeType<? extends Recipe<SingleRecipeInput>>) (RecipeType<?>) recipeType();
    }

    @Override
    public RecipeSerializer<? extends Recipe<SingleRecipeInput>> getSerializer() {
        return HandMadeRecipeSerializers.handSequencedAssembly();
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return delegate.matches(input, level);
    }

    @Override
    public net.minecraft.world.item.ItemStack assemble(SingleRecipeInput input) {
        return delegate.assemble(input);
    }

    // ==================== 访问器（供 JEI / 文档） ====================

    public Ingredient ingredient() {
        return delegate.ingredient();
    }

    public ItemStackTemplate transitionalItem() {
        return delegate.transitionalItem();
    }

    public ProcessingOutput result() {
        return delegate.result();
    }

    public List<ProcessingOutput> junks() {
        return delegate.junks();
    }

    public int loops() {
        return delegate.loops();
    }

    /** 展开后的步骤列表（长度 = 原始步骤数 × {@link #loops()}），元素是普通 {@link Recipe}。 */
    public List<Recipe<?>> sequence() {
        return delegate.sequence();
    }

    /** 原始步骤数（去掉 {@code loops} 的重复）。 */
    public int baseStepCount() {
        List<Recipe<?>> sequence = delegate.sequence();
        int loops = Math.max(1, delegate.loops());
        return Math.max(1, sequence.size() / loops);
    }

    /**
     * 可以安全展开的步骤数：空序列返回 0。
     *
     * <p>{@link #baseStepCount()} 的 {@code Math.max(1, ...)} 是给「能推进但只声明了 0 步」的
     * 畸形数据兜底用的，查看器不能拿它当访问上界 —— 空序列配 1 就会 {@code get(0)} 越界。
     * 渲染/提示这类场景一律走这里。</p>
     */
    public int safeStepCount() {
        List<Recipe<?>> sequence = delegate.sequence();
        if (sequence.isEmpty()) {
            return 0;
        }
        int loops = Math.max(1, delegate.loops());
        return Math.max(1, sequence.size() / loops);
    }
}
