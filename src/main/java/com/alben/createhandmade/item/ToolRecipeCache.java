package com.alben.createhandmade.item;

import com.alben.createhandmade.recipe.HandMadeRecipePool;
import com.alben.createhandmade.recipe.HandMadeRecipeTypes;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraftforge.items.wrapper.RecipeWrapper;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * L3 独占配方池（{@code create_hand_made:tool_recipe}）的只读快照缓存。
 *
 * <p>五个手搓工具的 {@code findXxxRecipe} 都要扫这个桶（冲压锤/搅拌杖/研钵/碾钵/指杆），
 * 而 1.20.1 的 {@link RecipeManager#getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType)}
 * <b>每次调用都会新建列表</b>（内部按 type 过滤后再 {@code toList()}）。这类查询的调用点
 * 密度很高：冲压锤在传送带上是"每件物品一次"、研钵/碾钵一次研磨前后要查 3 次
 * （副手 → 输入槽 → 定案），指杆每个冷却窗口一次。
 *
 * <p>所以这里只做一件最保守的事：把"按类型过滤出来的那份列表"按
 * {@code (RecipeManager 实例, HandMadeRecipePool.cacheEpoch())} 缓存起来，
 * <b>不改各调用点自己的过滤/匹配顺序</b>——列表本身是配方注册顺序的快照，
 * 换回缓存与每次现取得到的是同一个序列，行为完全一致，只是省掉了重复的 stream 过滤与分配。
 *
 * <p>为什么键里要带 {@link RecipeManager} 而不是"变了就清表"：单人游戏里客户端线程
 * （配方书/JEI 侧）和服务端线程各持一份 RecipeManager，共用一个槽位会互相顶掉
 * （手锯的 {@code CUTTING_CACHE} 踩过同样的坑，见 HandSawItem）。配方重载会换掉
 * RecipeManager 实例，所以旧实例的列表自然不会被再次命中。
 *
 * <p>失效条件：过滤器增删、配方/脚本热重载都会让
 * {@link HandMadeRecipePool#cacheEpoch()} 自增，于是旧 epoch 的条目全部失效。
 *
 * <p>注意：这里缓存的只是“桶里的配方有哪些”，<b>不含</b> {@code isAvailable} 这种
 * 随禁用开关变化的判定——那种判定仍由各调用点每次现做。
 */
public final class ToolRecipeCache {

    /** 客户端/服务端 × 重载前后的 manager 实例，留一点余量即可；超出直接清表重来。 */
    private static final int MAX_ENTRIES = 4;

    private record Key(RecipeManager manager, int epoch) {}

    private static final Map<Key, List<ProcessingRecipe<RecipeWrapper>>> CACHE = new ConcurrentHashMap<>();

    private ToolRecipeCache() {}

    /**
     * 返回 L3 独占配方池当前的全部配方（注册顺序）。
     *
     * <p>返回值是共享的不可变列表，<b>调用方不许改</b>（{@link List#copyOf} 保证改不动）。
     */
    public static List<ProcessingRecipe<RecipeWrapper>> all(Level level) {
        RecipeManager manager = level.getRecipeManager();
        Key key = new Key(manager, HandMadeRecipePool.cacheEpoch());
        List<ProcessingRecipe<RecipeWrapper>> cached = CACHE.get(key);
        if (cached != null) return cached;

        if (CACHE.size() >= MAX_ENTRIES) CACHE.clear();   // 旧 manager 的条目已不可能再用
        List<ProcessingRecipe<RecipeWrapper>> built =
                List.copyOf(manager.getAllRecipesFor(HandMadeRecipeTypes.TOOL_RECIPE.get()));
        List<ProcessingRecipe<RecipeWrapper>> race = CACHE.putIfAbsent(key, built);
        return race != null ? race : built;
    }

    /** 世界卸载 / 退出存档时调用：丢掉缓存里对旧 RecipeManager 的强引用（审计 P3 #47）。 */
    public static void clear() {
        CACHE.clear();
    }
}
