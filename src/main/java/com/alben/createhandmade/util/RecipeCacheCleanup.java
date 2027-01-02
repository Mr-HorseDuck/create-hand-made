package com.alben.createhandmade.util;

import com.alben.createhandmade.CreateHandMade;
import com.alben.createhandmade.item.CraftingGloveItem;
import com.alben.createhandmade.item.PointerItem;
import com.alben.createhandmade.item.ToolRecipeCache;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 世界卸载时清掉「以 RecipeManager 实例为键」的静态缓存（审计 P3 #47）。
 *
 * <p>ToolRecipeCache（4 槽）、CraftingGloveItem.CANDIDATE_CACHE、PointerItem.RECIPE_MEMO 都用
 * 强引用把 RecipeManager（连带它持有的整张配方表）钉在静态字段里：退出世界 / 换存档后只要
 * 没再有新查询，旧存档的配方表就一直留在内存里。这里在 {@link LevelEvent.Unload} 时统一清掉
 * （专服与集成服务端都会触发）。客户端退服路径另见 {@code ClientLogoutEvents}。</p>
 */
@Mod.EventBusSubscriber(modid = CreateHandMade.MODID)
public final class RecipeCacheCleanup {

    private RecipeCacheCleanup() {
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        ToolRecipeCache.clear();
        CraftingGloveItem.clearCandidateCache();
        PointerItem.clearRecipeMemo();
    }
}
