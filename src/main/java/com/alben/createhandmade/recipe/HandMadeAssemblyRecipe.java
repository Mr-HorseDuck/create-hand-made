package com.alben.createhandmade.recipe;

import java.util.Set;
import java.util.function.Supplier;

import com.alben.createhandmade.compat.jei.category.sequenced.HandMadeAssemblySubCategory;
import com.simibubi.create.compat.jei.category.sequencedAssembly.SequencedAssemblySubCategory;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.sequenced.IAssemblyRecipe;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ItemLike;

/**
 * <b>手搓工具</b>的 L3 独占配方接入序列组装的公共实现（{@code create:sequenced_assembly} 与
 * 本模组的 {@code create_hand_made:hand_sequenced_assembly} 都吃这一套）。
 *
 * <h2>为什么需要它</h2>
 * <p>Create 的 {@code SequencedRecipe#CODEC} 只接受同时满足两个条件的步骤配方：</p>
 * <ol>
 *   <li>{@code instanceof ProcessingRecipe} —— 我们的 6 个家族类都满足（它们继承
 *       Create 的 {@code StandardProcessingRecipe} / {@code BasinRecipe} /
 *       {@code AbstractCrushingRecipe}）；</li>
 *   <li>{@code instanceof IAssemblyRecipe} —— 此前<b>不</b>满足，所以整合包作者在
 *       {@code sequence} 里写 {@code create_hand_made:tool_recipe} 时，
 *       {@code SequencedRecipe.CODEC} 直接抛
 *       {@code "HandMadeXxxRecipe is not supported in Sequenced Assembly"}，
 *       整条序列组装配方加载失败。</li>
 * </ol>
 *
 * <h2>机器能不能执行我们的步骤：不能</h2>
 * <p>Create 的机器按「<b>自己的</b> type + 自己的配方类」查找序列组装步骤
 * （{@code SequencedAssemblyRecipe#getRecipe(level, inv, AllRecipeTypes.X.getType(), XRecipe.class)}），
 * 四台机器分别是：</p>
 * <ul>
 *   <li>部署器 {@code create:deploying} + {@code DeployerApplicationRecipe}</li>
 *   <li>机械压床 {@code create:pressing} + {@code PressingRecipe}</li>
 *   <li>机械锯 {@code create:cutting} + {@code CuttingRecipe}</li>
 *   <li>注液器 {@code create:filling} + {@code FillingRecipe}</li>
 * </ul>
 * <p>我们的 L3 配方 type 恒为 {@code create_hand_made:tool_recipe}，配方类也不是上述四个具体类
 * （见各家族类的 Javadoc），两道判定都过不了 —— 机器<b>永远不会</b>执行我们的步骤。
 * 这正是 L3「独占」的设计意图：机器读不到，只能手搓。</p>
 *
 * <p><b>必须知道的风险：</b>如果整合包作者把我们的配方写成序列组装的一步，又没有对应的手搓工具支持
 * （见 {@code PressHammerItem} / {@code HandSawItem} / {@code PointerItem} /
 * {@code InfusionGunItem} / {@code MortarItem} / {@code CrusherMortarItem} 里的
 * {@code SequencedAssemblyRecipe.getRecipe(...)} 调用），过渡物品会<b>原地停住</b>，
 * 不会自动前进，也不会报错。所以「能解析」不等于「能玩」。</p>
 *
 * <h2>与 {@link HandMadeAssemblyStep} 的分工</h2>
 * <p>「能不能当流水线一步」这件事本身（{@code supportsAssembly}、额外原料/流体的默认值）在
 * {@link HandMadeAssemblyStep} 里，<b>不含 {@code tool} 字段</b> —— 风箱（{@code bellows_recipe}）
 * 直接实现那个接口。本接口在它之上补「工具归属」这三个方法：
 * 描述文本、机器物品（＝工具物品）、JEI 子类别（画工具图标）。</p>
 *
 * <p>关于 {@code supportsAssembly()} 为什么必须是 true：见
 * {@link HandMadeAssemblyStep#supportsAssembly()}。</p>
 */
public interface HandMadeAssemblyRecipe extends HandMadeAssemblyStep, HandMadeToolRecipeLike {

    /**
     * 序列组装 tooltip / JEI 里显示的「这一步要做什么」。
     *
     * <p>格式：{@code <工具>}，有额外需求时追加 {@code · <附加物/流体>} —— 例如
     * {@code 指杆 · 燧石}、{@code 灌注枪 · 250 mB 水}，让玩家拿着过渡物品就知道下一步要准备什么
     * （Create 自己的写法是 “deploying item: sandpaper” / “spout filling fluid: water”）。</p>
     *
     * <p>Create 的四个实现在这里都标了 {@code @OnlyIn(Dist.CLIENT)}；我们这里只用
     * {@link Component#translatable} 拼语言键，没有客户端类引用，因此不注解，
     * 保持 common 侧随时可调用。</p>
     */
    @Override
    default Component getDescriptionForAssembly() {
        Component detail = this instanceof ProcessingRecipe<?, ?> recipe
                ? HandMadeAssembly.stepDetail(recipe)
                : null;
        return HandMadeAssembly.stepDescription(getTool(), detail);
    }

    /** 「这一步需要的机器」＝归属工具物品（JEI 显示用）。 */
    @Override
    default void addRequiredMachines(Set<ItemLike> list) {
        ItemLike toolItem = HandMadeAssembly.toolItem(getTool());
        if (toolItem != null) {
            list.add(toolItem);
        }
    }

    /**
     * JEI 子类别：画一个「归属工具物品」的图标，表示这一步要靠手搓。
     *
     * <p>注意 {@link IAssemblyRecipe#getJEISubCategory()} 的<b>返回类型本身</b>就引用了
     * Create 的客户端类 {@code SequencedAssemblySubCategory} —— 这是 Create 自己的设计
     * （{@code PressingRecipe} 等 common 配方类同样如此），因此这里沿用同一模式：
     * 只有 JEI 在客户端调用时才会真正加载 {@link HandMadeAssemblySubCategory}。</p>
     *
     * <p>本模组自己的流水线类别（{@code HandSequencedAssemblyCategory}）不用这个子类别
     * （它自己排版），这里只服务于「步骤被塞进原版 {@code create:sequenced_assembly}」的场合。</p>
     */
    @Override
    default Supplier<Supplier<SequencedAssemblySubCategory>> getJEISubCategory() {
        return () -> HandMadeAssemblySubCategory::new;
    }
}
