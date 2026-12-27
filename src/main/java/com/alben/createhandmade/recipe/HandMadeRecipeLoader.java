package com.alben.createhandmade.recipe;

import com.alben.createhandmade.CreateHandMade;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 手搓配方数据包加载器 —— L2 过滤层，同时充当"注册自己到 /reload 列表"的事件订阅者。
 *
 * <pre>
 *   L2 过滤:  data/&lt;ns&gt;/handmade/filter/&lt;tool&gt;.json
 * </pre>
 *
 * <p>L3 独占配方已迁移到独立 RecipeType（{@code create_hand_made:tool_recipe} 等），
 * 由 Minecraft 原生加载 {@code data/<ns>/recipes/*.json}，不再经过本类。</p>
 */
@Mod.EventBusSubscriber(modid = CreateHandMade.MODID)
public class HandMadeRecipeLoader extends SimplePreparableReloadListener<Void> {

    private static final Gson GSON = new Gson();

    private static final String FILTER_DIR = "handmade/filter";

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new HandMadeRecipeLoader());
    }

    /**
     * 客户端：配方表被整批替换（进服拿配方包、服务端 {@code /reload} 推送）时，
     * {@link net.minecraft.world.item.crafting.RecipeManager} 实例不变、内容全换，
     * 而 {@code HandMadeRecipePool} 的反查表只按 manager 身份判失效 —— 不补这一刀，
     * 客户端会继续拿旧表的 ID 做 L2 过滤（审计 R1）。
     *
     * <p>只失效缓存，<b>不</b>清过滤表：联机时那张表来自服务端的 {@code FilterSyncPacket}，
     * 客户端这里没资格清。</p>
     */
    @SubscribeEvent
    public static void onRecipesUpdated(net.minecraftforge.client.event.RecipesUpdatedEvent event) {
        HandMadeRecipePool.invalidateIdCache();
        com.alben.createhandmade.bellows.BellowsMediaRegistry.clearResolveCache();
    }

    @Override
    protected Void prepare(ResourceManager manager, ProfilerFiller profiler) {
        return null;
    }

    @Override
    protected void apply(Void unused, ResourceManager manager, ProfilerFiller profiler) {
        // 只重建数据包那一层：不要把 KubeJS 的过滤一起清掉
        HandMadeRecipePool.resetData();
        loadFilters(manager);
    }

    // ================= L2 =================

    private void loadFilters(ResourceManager manager) {
        Map<ResourceLocation, Resource> files = manager.listResources(
                FILTER_DIR, loc -> loc.getPath().endsWith(".json"));

        for (Map.Entry<ResourceLocation, Resource> entry : files.entrySet()) {
            ResourceLocation fileId = entry.getKey();
            String path = fileId.getPath();
            // ★ 只认 <dir>/<tool>.json 这一层：嵌套目录（<dir>/sub/<tool>.json）取出来的
            //   「工具名」里会带斜杠，ToolType.byId 必然失败，原来会报成「Unknown tool」，
            //   作者根本看不出是路径写错了（审计 R12）。这里单独点明。
            String relative = path.substring(FILTER_DIR.length() + 1, path.length() - ".json".length());
            if (relative.indexOf('/') >= 0) {
                CreateHandMade.LOGGER.warn(
                        "Ignoring nested filter file {} -- put <tool>.json directly under data/<namespace>/{}",
                        fileId, FILTER_DIR);
                continue;
            }
            ToolType tool = ToolType.byId(relative);
            if (tool == null) {
                CreateHandMade.LOGGER.warn("Unknown tool in filter: {}", fileId);
                continue;
            }

            try (BufferedReader reader = entry.getValue().openAsReader()) {
                JsonObject json = GSON.fromJson(reader, JsonObject.class);
                if (json == null || !json.has("remove")) continue;

                List<ResourceLocation> ids = new ArrayList<>();
                for (JsonElement e : json.getAsJsonArray("remove")) {
                    ids.add(new ResourceLocation(e.getAsString()));
                }
                HandMadeRecipePool.addFilter(tool, ids);
            } catch (Exception ex) {
                CreateHandMade.LOGGER.error("Failed to load filter {}", fileId, ex);
            }
        }
    }
}