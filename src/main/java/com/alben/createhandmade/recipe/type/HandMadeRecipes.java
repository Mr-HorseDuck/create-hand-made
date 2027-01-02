package com.alben.createhandmade.recipe.type;

import com.alben.createhandmade.bellows.BellowsFanTypeNames;
import com.alben.createhandmade.bellows.BellowsMediaRegistry;
import com.alben.createhandmade.compat.jei.category.sequenced.BellowsAssemblySubCategory;
import com.alben.createhandmade.recipe.HandMadeAssemblyRecipe;
import com.alben.createhandmade.recipe.HandMadeAssemblyStep;
import com.alben.createhandmade.recipe.HandMadeRecipeTypes;
import com.alben.createhandmade.recipe.HandMadeToolRecipeLike;
import com.alben.createhandmade.recipe.ToolType;
import com.alben.createhandmade.registry.ModItems;
import com.google.gson.JsonObject;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.compat.jei.category.sequencedAssembly.SequencedAssemblySubCategory;
import com.simibubi.create.content.fluids.transfer.FillingRecipe;
import com.simibubi.create.content.kinetics.crusher.AbstractCrushingRecipe;
import com.simibubi.create.content.kinetics.deployer.ItemApplicationRecipe;
import com.simibubi.create.content.kinetics.press.PressingRecipe;
import com.simibubi.create.content.kinetics.saw.CuttingRecipe;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.content.processing.recipe.ProcessingRecipeBuilder.ProcessingRecipeParams;
import com.simibubi.create.foundation.fluid.FluidIngredient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraftforge.items.wrapper.RecipeWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 本模组 L3 独占配方的全部实现类 + {@code fan_type} 枚举，都放在这一个文件里。
 *
 * <p>它们都只服务 {@code create_hand_made:tool_recipe} / {@code stonecutting_recipe}
 * / {@code bellows_recipe} 三种自建类型，各自只有几十行，拆成 9 个文件没有收益。</p>
 *
 * <p>共同点：都是"继承 Create 的某个配方家族父类，只把 getType/getSerializer 改到自己的类型"，
 * 从而让手搓工具读到的配方与 Create 机器完全隔离。</p>
 */
public final class HandMadeRecipes {

    private HandMadeRecipes() {}

    /**
     * 该配方类型允许声明的 {@code results} 条数上限（Create 的 {@code ProcessingRecipe#validate}
     * 会用这个上限拒绝超标的配方）。
     *
     * <p>Create 1.20.1 的父类各自有一个 {@code protected getMaxOutputCount()}：
     * 压印 2、切削/注液/应用 4、粉碎 7；风箱是本模组自己的子类，给 12。
     * 序列组装解析步骤时拿不到子类的 protected 方法，所以在这里按 {@code instanceof} 兜一个
     * 公开版本 —— {@code HandMadeAssembly#stepOutputLimit(ProcessingRecipe)} 就是它的转发。</p>
     *
     * @param recipe 任意 {@code ProcessingRecipe}（可能是本模组 L3 子类，也可能是 Create 原生的）
     * @return 允许的最大 {@code results} 条数；未知类型退回 {@code getRollableResults().size()}
     */
    public static int maxOutputCount(ProcessingRecipe<?> recipe) {
        if (recipe instanceof Pressing) {
            return 2;
        }
        if (recipe instanceof Cutting || recipe instanceof Filling || recipe instanceof Application) {
            return 4;
        }
        if (recipe instanceof Crushing) {
            return 7;
        }
        if (recipe instanceof Bellows) {
            return 12;
        }
        return recipe.getRollableResults().size();
    }

    /**
     * 风箱独占配方（{@code create_hand_made:bellows_recipe}）的 {@code fan_type} 取值。
     *
     * <p>四种鼓风与 Create 的四个 {@code FanProcessingType} 一一对应，但这里<b>刻意不引用</b>
     * Create 的类型对象（{@code AllFanProcessingTypes.BlastingType} 等）：配方层只需要
     * "是哪一种鼓风"这一条信息，用本模组自己的枚举可以让 {@code recipe} 包完全不依赖
     * Create 的风扇实现类。</p>
     *
     * <p>常量名与 Create 的 4 个类型 id 的后缀一致：{@code create:blasting} → {@link #BLASTING}。</p>
     */
    public enum FanType {

        /** 鼓风熔炼（Create {@code create:blasting}）。 */
        BLASTING,

        /** 鼓风烟熏（Create {@code create:smoking}）。 */
        SMOKING,

        /** 鼓风缠魂（Create {@code create:haunting}）。 */
        HAUNTING,

        /** 鼓风洗涤（Create {@code create:splashing}）。 */
        SPLASHING;

        /** JSON / KubeJS 里写的字符串形式（{@code blasting} / {@code smoking} / …）。 */
        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** 解析 {@code fan_type} 字符串；未知取值返回 null（由调用方负责报错）。 */
        @Nullable
        public static FanType byId(String id) {
            for (FanType type : values()) {
                if (type.id().equals(id)) {
                    return type;
                }
            }
            return null;
        }

        /** 错误信息里列出的合法取值；从枚举推导，新增常量时不会漏改文案。 */
        public static String validIds() {
            StringBuilder sb = new StringBuilder();
            for (FanType type : values()) {
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(type.id());
            }
            return sb.toString();
        }
    }

    /**
     * 应用家族的 L3 独占配方，服务指杆（ToolType.POINTER）。
     *
     * <p>继承 ItemApplicationRecipe —— 2 槽 matches、keepHeldItem、
     * shouldKeepHeldItem 全部沿用父类。构造必须传一个 AllRecipeTypes 枚举
     * （父类唯一 public 构造要求），传 ITEM_APPLICATION；getType() 覆写为独立 type。</p>
     */
    public static class Application extends ItemApplicationRecipe
            implements HandMadeAssemblyRecipe {

        @Nullable
        private ToolType tool;

        public Application(ProcessingRecipeParams params) {
            super(AllRecipeTypes.ITEM_APPLICATION, params);
        }

        @Override
        public RecipeType<?> getType() {
            return HandMadeRecipeTypes.TOOL_RECIPE.get();
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return HandMadeRecipeTypes.TOOL_SERIALIZER.get();
        }

        @Nullable @Override public ToolType getTool() { return tool; }
        @Override public void setTool(@Nullable ToolType tool) { this.tool = tool; }

        // ==================== 序列组装（IAssemblyRecipe） ====================
        // ★ 必须显式覆写并委托给接口默认实现：切削 / 冲压 / 注液的 Create 父类已经实现了
        //   这几个方法（继承来的实体方法优先于接口默认方法），不覆写就会显示 Create 自己的
        //   文案与子类别，而不是「工具 · 附加物」。

        @Override
        public boolean supportsAssembly() {
            return HandMadeAssemblyRecipe.super.supportsAssembly();
        }

        @Override
        public Component getDescriptionForAssembly() {
            return HandMadeAssemblyRecipe.super.getDescriptionForAssembly();
        }

        @Override
        public void addRequiredMachines(Set<ItemLike> list) {
            HandMadeAssemblyRecipe.super.addRequiredMachines(list);
        }

        @Override
        public Supplier<Supplier<SequencedAssemblySubCategory>> getJEISubCategory() {
            return HandMadeAssemblyRecipe.super.getJEISubCategory();
        }

        /**
         * 序列组装里用来告诉 JEI「这一步还要准备手里那件物品」。
         *
         * <p>与 Create 的 {@code DeployerApplicationRecipe.addAssemblyIngredients} 一致：
         * 第 0 槽已被换成过渡物品，真正需要额外准备的是第 1 槽（手持物品 / 试剂）。</p>
         */
        @Override
        public void addAssemblyIngredients(List<Ingredient> list) {
            if (ingredients.size() > 1) {
                list.add(ingredients.get(1));
            }
        }

    }

    /**
     * 风箱的 L3 独占配方类，服务 {@code create_hand_made:bellows_recipe} 类型。
     *
     * <p>fan_type 用 ResourceLocation，支持任意第三方鼓风类型，
     * 必须是带命名空间的完整 id（如 {@code create:blasting}、{@code dndesires:sanding}）。</p>
     *
     * <p><b>也能当手搓流水线的一步：</b>它实现了 {@link HandMadeAssemblyStep}（{@code IAssemblyRecipe}
     * 的默认实现），所以 {@code create_hand_made:hand_sequenced_assembly} 的 {@code sequence}
     * 里可以直接写一条 {@code create_hand_made:bellows_recipe}（JSON 与普通风箱配方完全一致）。
     * 推进逻辑在 {@code BellowsItem#selectBestType} / {@code findL3Results}：命中过渡物品当前步骤、
     * 且步骤的 {@code fan_type} 与副手触媒解析出的类型一致时，用
     * {@code RecipeApplier.applyRecipeOn} 走「强制下一产物」通道（{@code enforceNextResult}）。</p>
     *
     * <p><b>注意：</b>风箱只加工<b>置物台 / 传送带上</b>的物品（见 {@code BellowsItem#applyToTarget}），
     * 所以风箱步骤的过渡物品也必须放在这两处；它不能像手锯/研钵那样在副手直接推进。</p>
     *
     * <p>★ 序列组装支持移植自 1.21.1 分支（0.7.1-beta）。</p>
     */
    public static class Bellows extends ProcessingRecipe<RecipeWrapper> implements HandMadeAssemblyStep {

        @Nullable
        private ResourceLocation fanType;

        public Bellows(ProcessingRecipeParams params) {
            super(HandMadeRecipeTypes.BELLOWS_RECIPE_INFO, params);
        }

        @Override
        public boolean matches(RecipeWrapper inv, Level level) {
            if (ingredients.isEmpty() || inv.getContainerSize() < 1) return false;
            if (inv.isEmpty()) return false;
            return ingredients.get(0).test(inv.getItem(0));
        }

        @Override protected int getMaxInputCount() { return 1; }
        @Override protected int getMaxOutputCount() { return 12; }
        @Override protected boolean canSpecifyDuration() { return false; }
        @Override protected int getMaxFluidInputCount() { return 0; }

        @Nullable public ResourceLocation getFanType() { return fanType; }
        public void setFanType(@Nullable ResourceLocation fanType) { this.fanType = fanType; }

        // ==================== 序列组装（IAssemblyRecipe） ====================

        /**
         * 过渡物品 tooltip 里的「下一步」：{@code 风箱鼓风 · <鼓风类型名>}（如「风箱鼓风 · 批量冷冻」）。
         *
         * <p>与 JEI 步骤悬停、{@code +N} 折叠列表<b>同一口径</b>：优先用类型名，类型名走
         * {@link BellowsFanTypeNames} 的译名探测（各模组 {@code recipe.fan_<type>} 语言键）。
         * 一个语言键都命中不了（很冷门的第三方类型）时，<b>不显示裸 id</b>，改用
         * {@link #mediaExample()} 的触媒示例（物品名永远有译名）；连触媒都没有才退回 id。</p>
         */
        @Override
        public Component getDescriptionForAssembly() {
            return Component.translatable("create_hand_made.recipe.assembly.bellows", displayName());
        }

        /**
         * 这一步显示什么：有译名的类型名 → 触媒示例 → 原始 id（兜底顺序）。
         */
        public Component displayName() {
            if (fanType != null && BellowsFanTypeNames.findKey(fanType) != null) {
                return fanTypeName();
            }
            return mediaExample();
        }

        /**
         * 这一步的「示例触媒」：优先 {@code minecraft:} 命名空间的原版物品（沙子 / 细雪桶 / 灵魂营火…），
         * 没有就取第一个；一个触媒都没有时退回类型名。
         */
        public Component mediaExample() {
            List<ItemStack> media = BellowsMediaRegistry.mediaFor(fanType);
            if (media.isEmpty()) {
                return fanTypeName();
            }

            ItemStack example = media.get(0);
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
            if (fanType == null) {
                return Component.literal("?");
            }
            String key = BellowsFanTypeNames.findKey(fanType);
            return key != null ? Component.translatable(key) : Component.literal(fanType.toString());
        }

        /** 鼓风类型的<b>原始 id</b>（诊断用：JEI「风箱 · 第三方兼容」类别靠它标出是哪家的类型）。 */
        public String fanTypeLabel() {
            return fanType == null ? "?" : fanType.toString();
        }

        /** 「这一步需要的机器」＝风箱物品（JEI 显示用）。风箱不在 {@code HandMadeTool} 体系里，直接给物品。 */
        @Override
        public void addRequiredMachines(Set<ItemLike> list) {
            list.add(ModItems.BELLOWS.get());
        }

        @Override
        public void addAssemblyIngredients(List<Ingredient> list) {
            // 风箱步骤的额外原料：第 0 槽是过渡物品，介质由 fan_type 动态决定，两者都不放进来
        }

        /**
         * JEI 子类别：风箱图标 + 该 {@code fan_type} 的触媒槽。
         *
         * <p>本模组自己的流水线类别（{@code HandSequencedAssemblyCategory}）自己排版、不走子类别；
         * 这里服务于「作者把 bellows 步骤塞进原版 {@code create:sequenced_assembly}」的场合。 */
        @Override
        public Supplier<Supplier<SequencedAssemblySubCategory>> getJEISubCategory() {
            return () -> BellowsAssemblySubCategory::new;
        }
    }

    /**
     * 碾磨家族的 L3 独占配方类，由研钵（ToolType.MORTAR）与
     * 碾钵（ToolType.CRUSHER_MORTAR）共用。
     *
     * <p>继承 AbstractCrushingRecipe，因为它提供了接受 IRecipeTypeInfo 的 public 构造，
     * 可以把本模组的 TOOL_RECIPE_INFO 传进去。代价：它不是 MillingRecipe 也不是
     * CrushingRecipe，所以工具侧与 JEI 侧的 instanceof 判定需要放宽。</p>
     */
    public static class Crushing extends AbstractCrushingRecipe
            implements HandMadeAssemblyRecipe {

        /** 上限取「研磨 4」与「粉碎 7」的并集，取最大值不误拒碾钵的多产物配方。 */
        private static final int MAX_OUTPUT_COUNT = 7;

        @Nullable
        private ToolType tool;

        public Crushing(ProcessingRecipeParams params) {
            super(HandMadeRecipeTypes.TOOL_RECIPE_INFO, params);
        }

        @Override
        public boolean matches(RecipeWrapper inv, Level level) {
            if (inv.isEmpty()) return false;
            return !ingredients.isEmpty() && ingredients.get(0).test(inv.getItem(0));
        }

        @Override
        protected int getMaxOutputCount() {
            return MAX_OUTPUT_COUNT;
        }

        @Nullable @Override
        public ToolType getTool() { return tool; }

        @Override
        public void setTool(@Nullable ToolType tool) { this.tool = tool; }

        // ==================== 序列组装（IAssemblyRecipe） ====================
        // ★ 必须显式覆写并委托给接口默认实现：切削 / 冲压 / 注液的 Create 父类已经实现了
        //   这几个方法（继承来的实体方法优先于接口默认方法），不覆写就会显示 Create 自己的
        //   文案与子类别，而不是「工具 · 附加物」。

        @Override
        public boolean supportsAssembly() {
            return HandMadeAssemblyRecipe.super.supportsAssembly();
        }

        @Override
        public Component getDescriptionForAssembly() {
            return HandMadeAssemblyRecipe.super.getDescriptionForAssembly();
        }

        @Override
        public void addRequiredMachines(Set<ItemLike> list) {
            HandMadeAssemblyRecipe.super.addRequiredMachines(list);
        }

        @Override
        public Supplier<Supplier<SequencedAssemblySubCategory>> getJEISubCategory() {
            return HandMadeAssemblyRecipe.super.getJEISubCategory();
        }

    }

    /**
     * 切削家族的 L3 独占配方，服务手锯（ToolType.HAND_SAW）。
     * matches / 上限 / canSpecifyDuration 全部沿用父类 CuttingRecipe。
     */
    public static class Cutting extends CuttingRecipe
            implements HandMadeAssemblyRecipe {

        @Nullable
        private ToolType tool;

        public Cutting(ProcessingRecipeParams params) {
            super(params);
        }

        @Override
        public RecipeType<?> getType() {
            return HandMadeRecipeTypes.TOOL_RECIPE.get();
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return HandMadeRecipeTypes.TOOL_SERIALIZER.get();
        }

        @Nullable @Override public ToolType getTool() { return tool; }
        @Override public void setTool(@Nullable ToolType tool) { this.tool = tool; }

        // ==================== 序列组装（IAssemblyRecipe） ====================
        // ★ 必须显式覆写并委托给接口默认实现：切削 / 冲压 / 注液的 Create 父类已经实现了
        //   这几个方法（继承来的实体方法优先于接口默认方法），不覆写就会显示 Create 自己的
        //   文案与子类别，而不是「工具 · 附加物」。

        @Override
        public boolean supportsAssembly() {
            return HandMadeAssemblyRecipe.super.supportsAssembly();
        }

        @Override
        public Component getDescriptionForAssembly() {
            return HandMadeAssemblyRecipe.super.getDescriptionForAssembly();
        }

        @Override
        public void addRequiredMachines(Set<ItemLike> list) {
            HandMadeAssemblyRecipe.super.addRequiredMachines(list);
        }

        @Override
        public Supplier<Supplier<SequencedAssemblySubCategory>> getJEISubCategory() {
            return HandMadeAssemblyRecipe.super.getJEISubCategory();
        }

    }

    /**
     * 注液家族的 L3 独占配方，服务灌注枪（ToolType.INFUSION_GUN）。
     * matches / 上限 / getRequiredFluid 全部沿用父类 FillingRecipe。
     */
    public static class Filling extends FillingRecipe
            implements HandMadeAssemblyRecipe {

        @Nullable
        private ToolType tool;

        public Filling(ProcessingRecipeParams params) {
            super(params);
        }

        /**
         * 上限<b>不照抄</b> {@code FillingRecipe.getMaxOutputCount()}（Create 1.20.1 那个是 1）。
         *
         * <p><b>为什么放宽到 4</b>：本类也会作为序列组装（{@code hand_sequenced_assembly}）的一步被引用
         * （{@code infusion_gun} 工具 + {@code tool_recipe} 类型）。序列组装推进时，步骤配方的
         * {@code results[0]} 会被强制替换成「推进后的过渡物品」，<b>之后的结果才是副产物</b>
         * （{@code results[1..]}，带 {@code chance} 的概率掉落）。上限若是 1，就一条副产物都写不了：
         * {@code ProcessingRecipe#validate} 会报 {@code "has more item outputs (2) than supported (1)"}，
         * 与本模组自己的 {@code HandMadeAssembly.stepOutputLimit}（注液 = 4）口径也对不上。</p>
         *
         * <p>选 4：与同家族的 {@link Application} / {@link Cutting} 同档，够写「过渡物品 + 3 条副产物」。
         * 这个值只用于 {@code validate()} 的加载期校验，不影响任何运行期行为 —— 消费走
         * {@code rollResults}，不做数量校验。</p>
         */
        @Override
        protected int getMaxOutputCount() {
            return 4;
        }

        @Override
        public RecipeType<?> getType() {
            return HandMadeRecipeTypes.TOOL_RECIPE.get();
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return HandMadeRecipeTypes.TOOL_SERIALIZER.get();
        }

        @Nullable @Override public ToolType getTool() { return tool; }
        @Override public void setTool(@Nullable ToolType tool) { this.tool = tool; }

        // ==================== 序列组装（IAssemblyRecipe） ====================
        // ★ 必须显式覆写并委托给接口默认实现：切削 / 冲压 / 注液的 Create 父类已经实现了
        //   这几个方法（继承来的实体方法优先于接口默认方法），不覆写就会显示 Create 自己的
        //   文案与子类别，而不是「工具 · 附加物」。

        @Override
        public boolean supportsAssembly() {
            return HandMadeAssemblyRecipe.super.supportsAssembly();
        }

        @Override
        public Component getDescriptionForAssembly() {
            return HandMadeAssemblyRecipe.super.getDescriptionForAssembly();
        }

        @Override
        public void addRequiredMachines(Set<ItemLike> list) {
            HandMadeAssemblyRecipe.super.addRequiredMachines(list);
        }

        @Override
        public Supplier<Supplier<SequencedAssemblySubCategory>> getJEISubCategory() {
            return HandMadeAssemblyRecipe.super.getJEISubCategory();
        }


        /**
         * 序列组装里把「这一步要注多少流体」交给 JEI 显示。
         *
         * <p>与 Create 的 {@code FillingRecipe.addAssemblyFluidIngredients} 等价：
         * 流体输入不在 {@code ingredients} 里，需要单独登记。</p>
         */
        @Override
        public void addAssemblyFluidIngredients(List<FluidIngredient> list) {
            list.add(getRequiredFluid());
        }

    }

    /**
     * 冲压家族的 L3 独占配方，服务冲压锤 · 置物台（ToolType.PRESS_HAMMER_DEPOT）。
     * matches / 上限 / canSpecifyDuration 全部沿用父类 PressingRecipe。
     */
    public static class Pressing extends PressingRecipe
            implements HandMadeAssemblyRecipe {

        @Nullable
        private ToolType tool;

        /**
         * 是否把 {@code results} 当作「互斥权重表」而不是 Create 默认的「每条独立摇」。
         *
         * <p>默认 {@code false} = 原版语义：每个产物各自按 chance 摇一次，可能同时出好几个。
         * 置 true 后一次只摇出<b>一个</b>：把每条 chance 当权重累加，摇一次落在哪段就出哪个；
         * 权重总和小于 1 时，剩下那段表示「什么也不出」（料照扣，和概率配方摇空一致）。</p>
         *
         * <p>由 JSON 的可选字段 {@code exclusive_chance} 打开，见
         * {@link com.alben.createhandmade.recipe.serializer.HandMadeToolRecipeSerializer}。</p>
         */
        private boolean exclusiveChance;

        public Pressing(ProcessingRecipeParams params) {
            super(params);
        }

        public boolean isExclusiveChance() {
            return exclusiveChance;
        }

        public void setExclusiveChance(boolean exclusiveChance) {
            this.exclusiveChance = exclusiveChance;
        }

        /**
         * 自己留一份「强制下一产物」。
         *
         * <p>Create 把它塞在 {@code ProcessingRecipe} 的 <b>private</b> 字段里，只有无参
         * {@code rollResults()} 会去读；序列组装推进过渡物品走的却是
         * {@code RecipeApplier} → {@code rollResults(getRollableResults())} 这个带参重载。
         * 所以这里自己记一份。</p>
         *
         * <p><b>取用不清空</b>：批量加工会拿同一件输入连着 roll 多次，每次都该拿到「推进一步」的
         * 产物；取一次就清的话第二份起退回普通 results。换输入 / 撤销时由
         * {@link #enforceNextResult} 覆盖或传 null 清掉。</p>
         */
        @Nullable
        private java.util.function.Supplier<ItemStack> handMadeForcedResult;

        @Override
        public void enforceNextResult(@Nullable java.util.function.Supplier<ItemStack> supplier) {
            this.handMadeForcedResult = supplier;
            super.enforceNextResult(supplier);
        }

        /** 当前挂着的强制产物（没有则 null）；<b>不消费</b>，同一批的多次 roll 都能拿到。 */
        @Nullable
        private ItemStack peekForcedResult() {
            java.util.function.Supplier<ItemStack> supplier = this.handMadeForcedResult;
            return supplier == null ? null : supplier.get();
        }

        @Override
        public List<ItemStack> rollResults() {
            return rollResults(getRollableResults());
        }

        /**
         * ★ 工具侧真正走的是这个重载：{@code RecipeApplier.applyRecipeOn} 调的是
         * {@code rollResults(getRollableResults())}，所以互斥逻辑必须覆盖带参版本。
         *
         * <p>只有 {@code exclusive_chance} 的配方走本类自己的互斥权重表：有强制产物（序列组装推进）
         * 时只出 forced 一条。没有 exclusive_chance 的配方一律交回 Create 原生口径：forced 只替换
         * {@code results[0]}，{@code results[1..]} 副产物照常逐条摇（审计 P2 #10——以前 forced 分支
         * 直接 {@code return List.of(forced)}，把冲压锤步骤声明的副产物整段丢掉了）。</p>
         */
        @Override
        public List<ItemStack> rollResults(List<ProcessingOutput> rollableResults) {
            if (!exclusiveChance) {
                return super.rollResults(rollableResults);
            }

            // ★ 互斥权重表：序列组装步骤（强制产物优先，只出它一条）
            ItemStack forced = peekForcedResult();
            if (forced != null) {
                return forced.isEmpty() ? List.of() : List.of(forced);
            }

            if (rollableResults.isEmpty()) {
                return super.rollResults(rollableResults);
            }

            float roll = ThreadLocalRandom.current().nextFloat();
            float cursor = 0.0F;
            for (ProcessingOutput output : rollableResults) {
                cursor += output.getChance();
                if (roll >= cursor) continue;
                ItemStack picked = output.getStack().copy();
                return picked.isEmpty() ? List.of() : List.of(picked);
            }
            // 权重总和不足 1：落在"什么都没摇到"那一段
            return List.of();
        }

        // ================= JSON / 网络附加值 =================
        // Create 的 ProcessingRecipe 预留了这四个钩子，由 ProcessingRecipeSerializer 在
        // 解析 JSON 与 fromNetwork/toNetwork 时各调一次，所以只需要在这里读写、不必改 serializer。

        @Override
        public void readAdditional(JsonObject json) {
            this.exclusiveChance = GsonHelper.getAsBoolean(json, "exclusive_chance", false);
        }

        @Override
        public void readAdditional(FriendlyByteBuf buffer) {
            this.exclusiveChance = buffer.readBoolean();
        }

        @Override
        public void writeAdditional(FriendlyByteBuf buffer) {
            buffer.writeBoolean(exclusiveChance);
        }

        @Override
        public RecipeType<?> getType() {
            return HandMadeRecipeTypes.TOOL_RECIPE.get();
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return HandMadeRecipeTypes.TOOL_SERIALIZER.get();
        }

        @Nullable @Override public ToolType getTool() { return tool; }
        @Override public void setTool(@Nullable ToolType tool) { this.tool = tool; }

        // ==================== 序列组装（IAssemblyRecipe） ====================
        // ★ 必须显式覆写并委托给接口默认实现：切削 / 冲压 / 注液的 Create 父类已经实现了
        //   这几个方法（继承来的实体方法优先于接口默认方法），不覆写就会显示 Create 自己的
        //   文案与子类别，而不是「工具 · 附加物」。

        @Override
        public boolean supportsAssembly() {
            return HandMadeAssemblyRecipe.super.supportsAssembly();
        }

        @Override
        public Component getDescriptionForAssembly() {
            return HandMadeAssemblyRecipe.super.getDescriptionForAssembly();
        }

        @Override
        public void addRequiredMachines(Set<ItemLike> list) {
            HandMadeAssemblyRecipe.super.addRequiredMachines(list);
        }

        @Override
        public Supplier<Supplier<SequencedAssemblySubCategory>> getJEISubCategory() {
            return HandMadeAssemblyRecipe.super.getJEISubCategory();
        }

    }

    /** 手锯的切石配方（{@code create_hand_made:stonecutting_recipe}）。 */
    public static class Stonecutting extends SingleItemRecipe {

        /** 1.20.1 的 SingleItemRecipe 构造需要 ResourceLocation 作为第三个参数。 */
        public Stonecutting(ResourceLocation id, String group,
                            Ingredient ingredient, ItemStack result) {
            super(HandMadeRecipeTypes.STONECUTTING_RECIPE.get(),
                    HandMadeRecipeTypes.STONECUTTING_SERIALIZER.get(),
                    id, group, ingredient, result);
        }

        @Override
        public boolean matches(Container container, Level level) {
            return !container.isEmpty() && this.ingredient.test(container.getItem(0));
        }
    }

    /**
     * 工作盆家族的 L3 独占配方类，服务冲压锤（ToolType.PRESS_HAMMER_BASIN）
     * 和搅拌杖（ToolType.STIRRING_STAFF）。
     *
     * <p>继承 BasinRecipe（而非 ProcessingRecipe），因为它提供
     * protected BasinRecipe(IRecipeTypeInfo, ProcessingRecipeParams) 构造。
     * 白拿的好处：工具侧的 BasinRecipe.match(basin, recipe) / apply(...) 直接可用，
     * JEI 现有类别的 instanceof BasinRecipe 判定也能识别它。</p>
     *
     * <p>注意：BasinRecipe.matches(Container, Level) 恒返回 false（Create 的原设计），
     * 匹配走静态 BasinRecipe.match，所以本类不需要覆写 matches。</p>
     */
    public static class Tool extends BasinRecipe
            implements HandMadeAssemblyRecipe {

        @Nullable
        private ToolType tool;

        public Tool(ProcessingRecipeParams params) {
            super(HandMadeRecipeTypes.TOOL_RECIPE_INFO, params);
        }

        @Nullable @Override
        public ToolType getTool() { return tool; }

        @Override
        public void setTool(@Nullable ToolType tool) { this.tool = tool; }

        // ==================== 序列组装（IAssemblyRecipe） ====================
        // ★ 必须显式覆写并委托给接口默认实现：切削 / 冲压 / 注液的 Create 父类已经实现了
        //   这几个方法（继承来的实体方法优先于接口默认方法），不覆写就会显示 Create 自己的
        //   文案与子类别，而不是「工具 · 附加物」。

        @Override
        public boolean supportsAssembly() {
            return HandMadeAssemblyRecipe.super.supportsAssembly();
        }

        @Override
        public Component getDescriptionForAssembly() {
            return HandMadeAssemblyRecipe.super.getDescriptionForAssembly();
        }

        @Override
        public void addRequiredMachines(Set<ItemLike> list) {
            HandMadeAssemblyRecipe.super.addRequiredMachines(list);
        }

        @Override
        public Supplier<Supplier<SequencedAssemblySubCategory>> getJEISubCategory() {
            return HandMadeAssemblyRecipe.super.getJEISubCategory();
        }

    }
}
