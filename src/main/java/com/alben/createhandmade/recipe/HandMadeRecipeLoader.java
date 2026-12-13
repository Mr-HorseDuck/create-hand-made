package com.alben.createhandmade.recipe;

import com.alben.createhandmade.CreateHandMade;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 手搓配方数据包加载器 —— L2 过滤层，同时负责把自己挂进 {@code /reload} 列表。
 *
 * <pre>
 *   L2 过滤:  data/&lt;ns&gt;/handmade/filter/&lt;tool&gt;.json
 * </pre>
 *
 * <p>L3 独占配方已迁移到独立 RecipeType（{@code create_hand_made:tool_recipe} 等），
 * 由 Minecraft 原生加载 {@code data/<ns>/recipes/*.json}，不再经过本类。</p>
 *
 * <p>Fabric 移植：Forge 的 {@code AddReloadListenerEvent + @Mod.EventBusSubscriber} 自动注册
 * 换成 Fabric 的 {@link ResourceManagerHelper#get(PackType)}，由主入口调用 {@link #register()}。</p>
 */
public class HandMadeRecipeLoader extends SimplePreparableReloadListener<Void>
        implements IdentifiableResourceReloadListener {

    private static final Gson GSON = new Gson();

    private static final String FILTER_DIR = "handmade/filter";

    private static final ResourceLocation FABRIC_ID =
            new ResourceLocation(CreateHandMade.MODID, "recipe_filters");

    private static final HandMadeRecipeLoader INSTANCE = new HandMadeRecipeLoader();

    private static boolean registered;

    /** 注册到服务端数据包的重载监听列表（幂等）。 */
    public static void register() {
        if (registered) return;
        registered = true;
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(INSTANCE);
    }

    @Override
    public ResourceLocation getFabricId() {
        return FABRIC_ID;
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
            String toolName = path.substring(FILTER_DIR.length() + 1,
                    path.length() - ".json".length());
            ToolType tool = ToolType.byId(toolName);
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
