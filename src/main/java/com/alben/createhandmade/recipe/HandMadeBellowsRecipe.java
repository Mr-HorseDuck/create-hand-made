package com.alben.createhandmade.recipe;

import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import com.alben.createhandmade.bellows.BellowsFanTypeNames;
import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.compat.jei.category.sequenced.BellowsAssemblySubCategory;
import com.alben.createhandmade.item.ModItems;
import com.simibubi.create.compat.jei.category.sequencedAssembly.SequencedAssemblySubCategory;
import com.simibubi.create.content.processing.recipe.ProcessingRecipeParams;
import com.simibubi.create.content.processing.recipe.StandardProcessingRecipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 风箱的 L3 独占配方类，服务 {@code create_hand_made:bellows_recipe} 类型。
 *
 * <p><b>为什么直接继承 {@link StandardProcessingRecipe}：</b>与其它 6 个 L3 家族同样的理由
 * —— Create 各具体配方类（{@code HauntingRecipe} / {@code SplashingRecipe} 等）的公共构造
 * 把 {@code RecipeType} 写死成自己的枚举（{@code HauntingRecipe.java:15-17}），子类化会让配方
 * 落进 {@code create:haunting}，Create 的鼓风机也就读得到了，独占性直接失效。
 * {@link StandardProcessingRecipe} 提供了接受自定义 {@code IRecipeTypeInfo} 的 public 构造
 * （{@code StandardProcessingRecipe.java:18}），于是 {@code getType()} 返回
 * {@code create_hand_made:bellows_recipe} —— Create 的机器与鼓风机都查不到。</p>
 *
 * <p><b>{@link #fanTypeId} 不在 params 里：</b>{@code ProcessingRecipeParams} 的字段是
 * {@code protected}（{@code ProcessingRecipeParams.java:27-32}），外部包读不到；
 * 所以它由 {@link HandMadeBellowsRecipeSerializer} 自己从 JSON 读 {@code fan_type} 后写入。
 * T11 批次 1 起它是<b>鼓风类型的 id</b>（{@code create:blasting} 等），不再是本模组的 4 值枚举。</p>
 *
 * <p><b>也能当手搓流水线的一步：</b>它实现了 {@link HandMadeAssemblyStep}（{@code IAssemblyRecipe}
 * 的默认实现），所以 {@code create_hand_made:hand_sequenced_assembly} 的 {@code sequence}
 * 里可以直接写一条 {@code create_hand_made:bellows_recipe}（JSON 与普通风箱配方完全一致）。
 * 推进逻辑在 {@code BellowsItem#selectBestType}：命中过渡物品当前步骤、且步骤的
 * {@code fan_type} 与副手触媒解析出的类型一致时，用
 * {@code RecipeApplier.applyRecipeOn} 走「强制下一产物」通道（{@code enforceNextResult}）。</p>
 * <p><b>注意：</b>风箱只加工<b>置物台 / 传送带上</b>的物品（见 {@code BellowsItem#applyToTarget}），
 * 所以风箱步骤的过渡物品也必须放在这两处；它不能像手锯/研钵那样在副手直接推进。</p>
 *
 * <p><b>上限的取值依据：</b></p>
 * <ul>
 *   <li>输入 1 / 输出 12 —— 与 Create 的鼓风配方一致
 *       （{@code HauntingRecipe.java:27-35}、{@code SplashingRecipe.java:27-35}）；</li>
 *   <li>不允许 {@code processing_time} —— 风箱是<b>瞬发</b>的（松手一次结算，没有 tick 累计；
 *       Create 鼓风的时长来自全局 config {@code fanProcessingTime}，不是配方字段）。
 *       写了会在 {@code validate()} 里被拒（{@code ProcessingRecipe.java:108}）；</li>
 *   <li>不允许流体输入 —— 与 {@code ProcessingRecipe} 的默认值一致
 *       （{@code ProcessingRecipe.java:76-78}），显式写出来是为了把语义摆在明面上；
 *       风箱的"介质"是副手物品，不在配方里。</li>
 * </ul>
 */
public class HandMadeBellowsRecipe extends StandardProcessingRecipe<RecipeInput> implements HandMadeAssemblyStep {

    /**
     * 这条独占配方属于哪种鼓风（类型 id，如 {@code create:blasting}）；
     * 由 {@link HandMadeBellowsRecipeSerializer} 在 decode 后写入。
     */
    @Nullable
    private ResourceLocation fanTypeId;

    public HandMadeBellowsRecipe(ProcessingRecipeParams params) {
        super(HandMadeRecipeTypes.BELLOWS_RECIPE, params);
    }

    /**
     * 单品判定，照抄 Create 的鼓风配方
     * （{@code HauntingRecipe.java:19-25} / {@code SplashingRecipe.java:19-25}）：
     * 输入为空则 false，否则只测第一个原料。
     *
     * <p>比 Create 那两份多了两个守卫：Create 的入参是 {@code SingleRecipeInput}（永远有 1 槽），
     * 而这里为了复用现有 L3 家族的泛型用的是 {@link RecipeInput}，槽数由调用方决定；
     * 另外 {@code ProcessingRecipe.validate()} 只检查上限、<b>不检查下限</b>
     * （{@code ProcessingRecipe.java:84-115}），所以一条 0 原料的配方也能加载成功 ——
     * 两个守卫保证这种情况在匹配阶段返回 false，而不是抛 IndexOutOfBounds。</p>
     */
    @Override
    public boolean matches(RecipeInput input, Level level) {
        if (ingredients.isEmpty() || input.size() < 1) {
            return false;
        }
        if (input.isEmpty()) {
            return false;
        }
        return ingredients.get(0).test(input.getItem(0));
    }

    /** 与 {@code HauntingRecipe.getMaxInputCount()} 一致（{@code HauntingRecipe.java:27-30}）。 */
    @Override
    protected int getMaxInputCount() {
        return 1;
    }

    /** 与 {@code HauntingRecipe.getMaxOutputCount()} 一致（{@code HauntingRecipe.java:32-35}）。 */
    @Override
    protected int getMaxOutputCount() {
        return 12;
    }

    /**
     * 风箱瞬发，不接受 {@code processing_time}；同时也是 {@code ProcessingRecipe} 的默认值
     * （{@code ProcessingRecipe.java:72-74}），显式写出来避免将来 Create 改默认值时静默变行为。
     */
    @Override
    protected boolean canSpecifyDuration() {
        return false;
    }

    /** 禁止流体原料（= 默认值，见类注释）。 */
    @Override
    protected int getMaxFluidInputCount() {
        return 0;
    }

    // ==================== 序列组装（IAssemblyRecipe） ====================

    /**
     * 过渡物品 tooltip 里的「下一步」：{@code 风箱鼓风 · <鼓风类型名>}（如「风箱鼓风 · 批量冷冻」）。
     *
     * <p>与 JEI 步骤悬停、{@code +N} 折叠列表**同一口径**：优先用类型名，类型名走
     * {@link BellowsFanTypeNames} 的译名探测（各模组 {@code recipe.fan_<type>} 语言键）。
     * 一个语言键都命中不了（很冷门的第三方类型）时，<b>不显示裸 id</b>，改用
     * {@link #mediaExample()} 的触媒示例（物品名永远有译名）；连触媒都没有才退回 id。</p>
     *
     * <p>注意这里用的是 {@code CreateLang.translateDirect("recipe.assembly.next", ...)} 那条链路 ——
     * 它会把整行放到 tooltip 的下一行，所以文本要尽量短（类型名 / 单个物品名都够短）。</p>
     */
    @Override
    public Component getDescriptionForAssembly() {
        return Component.translatable("create_hand_made.recipe.assembly.bellows", displayName());
    }

    /**
     * 这一步显示什么：有译名的类型名 → 触媒示例 → 原始 id（兜底顺序）。
     *
     * <p>译名优先是因为它比"某个触媒物品"更能说明这一步属于哪种鼓风；触媒示例则是
     * 没有译名时的体面退路（绝不会把 {@code some_mod:weird_type} 这种裸 id 甩给玩家）。</p>
     */
    public Component displayName() {
        if (fanTypeId != null && BellowsFanTypeNames.findKey(fanTypeId) != null) {
            return fanTypeName();
        }
        return mediaExample();
    }

    /**
     * 这一步的「示例触媒」：优先 {@code minecraft:} 命名空间的原版物品（沙子 / 细雪桶 / 灵魂营火…），
     * 没有就取第一个；一个触媒都没有时退回类型名。
     */
    public Component mediaExample() {
        List<ItemStack> media = BellowsMediaRegistry.mediaFor(fanTypeId);
        if (media.isEmpty()) {
            return fanTypeName();
        }

        ItemStack example = media.getFirst();
        for (ItemStack stack : media) {
            if (BuiltInRegistries.ITEM.getKey(stack.getItem())
                    .getNamespace()
                    .equals("minecraft")) {
                example = stack;
                break;
            }
        }

        Component name = example.getHoverName();
        return media.size() == 1
                ? name
                : Component.translatable("create_hand_made.recipe.assembly.bellows_media_more", name, media.size());
    }

    /** 鼓风类型的<b>显示名</b>：有语言键就用译名（"批量扬砂"），否则退回原始 id。 */
    public Component fanTypeName() {
        if (fanTypeId == null) {
            return Component.literal("?");
        }
        String key = BellowsFanTypeNames.findKey(fanTypeId);
        return key != null ? Component.translatable(key) : Component.literal(fanTypeId.toString());
    }

    /** 鼓风类型的<b>原始 id</b>（诊断用：JEI「风箱 · 第三方兼容」类别靠它标出是哪家的类型）。 */
    public String fanTypeLabel() {
        return fanTypeId == null ? "?" : fanTypeId.toString();
    }

    /** 「这一步需要的机器」＝风箱物品（JEI 显示用）。风箱不在 {@code HandMadeTool} 体系里，直接给物品。 */
    @Override
    public void addRequiredMachines(Set<ItemLike> list) {
        list.add(ModItems.BELLOWS.get());
    }

    /**
     * JEI 子类别：风箱图标 + 该 {@code fan_type} 的触媒槽。
     *
     * <p>本模组自己的流水线类别（{@code HandSequencedAssemblyCategory}）自己排版、不走子类别；
     * 这里服务于「作者把 bellows 步骤塞进原版 {@code create:sequenced_assembly}」的场合 ——
     * Create 的类别会按配方类型缓存并调用它（{@code SequencedAssemblyCategory:101}）。</p>
     */
    @Override
    public Supplier<Supplier<SequencedAssemblySubCategory>> getJEISubCategory() {
        return () -> BellowsAssemblySubCategory::new;
    }

    @Nullable
    public ResourceLocation getFanTypeId() {
        return fanTypeId;
    }

    public void setFanTypeId(@Nullable ResourceLocation fanTypeId) {
        this.fanTypeId = fanTypeId;
    }
}
