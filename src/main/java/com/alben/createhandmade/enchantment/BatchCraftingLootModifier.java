package com.alben.createhandmade.enchantment;

import com.alben.createhandmade.CreateHandMade;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.loot.v2.LootTableEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;

import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 让「批量加工」附魔书出现在指定宝箱战利品表里。
 *
 * <p>JSON 位置：{@code data/create_hand_made/loot_modifiers/*.json}（1.20.1 的 Forge 版还会在
 * {@code data/forge/loot_modifiers/global_loot_modifiers.json} 里登记，Fabric 不读那个文件）。</p>
 *
 * // PORT NOTE: Forge 侧靠 {@code IGlobalLootModifier} 在战利品表掷完之后追加物品；Fabric 没有这个
 * // PORT NOTE: 注册表，改为两条官方对位 API：
 * // PORT NOTE:   - {@link ResourceManagerHelper} 的数据包重载监听器 —— 读并解析上面那些 JSON；
 * // PORT NOTE:   - {@link LootTableEvents#MODIFY} —— 在匹配的表里插一个「只掷一次的池」。
 * // PORT NOTE: 因而不是「掷完再追加」，而是「池里多一条加权条目」：一次最多出一本，等级按 levels 权重抽，
 * // PORT NOTE: 概率条件与来源开关都挂在池上（开关是自定义 LootItemCondition，掷的时候才读配置，
 * // PORT NOTE: 所以热重载配置立刻生效，和 Forge 版时机一致）。
 */
public final class BatchCraftingLootModifier {

    /** 与 Forge 版逐字一致的 JSON 结构：{@code type} 字段在 Fabric 侧忽略。 */
    public static final Codec<BatchCraftingLootModifier> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.listOf().fieldOf("tables").forGetter(m -> m.tables),
            Codec.FLOAT.fieldOf("chance").forGetter(m -> m.chance),
            Codec.INT.listOf().optionalFieldOf("levels", List.of(1)).forGetter(m -> m.levelWeights)
    ).apply(inst, BatchCraftingLootModifier::new));

    private static final Gson GSON = new Gson();
    /** 目录路径，**不能带结尾斜杠**：1.20.1 的 {@code listResources} 遇到 "xxx/" 会抛
     *  {@code IllegalArgumentException: Trailing slash in path}，数据包加载直接失败、服务端起不来。 */
    private static final String DIR = "loot_modifiers";

    /** 生效的战利品表 id（完整字符串，如 {@code minecraft:chests/simple_dungeon}）。 */
    private final List<String> tables;
    /** 每个宝箱出书的概率，0~1。 */
    private final float chance;
    /** 各等级的权重：下标 0 = I 级、下标 1 = II 级、下标 2 = III 级…… */
    private final List<Integer> levelWeights;

    /** 数据包重载后解析出来的全部修饰器（不可变，整体替换）。 */
    private static volatile List<BatchCraftingLootModifier> loaded = List.of();

    private static boolean registered;

    public BatchCraftingLootModifier(List<String> tables, float chance, List<Integer> levelWeights) {
        this.tables = List.copyOf(tables);
        this.chance = chance;
        this.levelWeights = List.copyOf(levelWeights);
    }

    /**
     * 注册数据包重载监听器与战利品表修改钩子。幂等，由 {@code ModRegistries.LootModifiers} 调用。
     */
    public static void register() {
        if (registered) return;
        registered = true;

        // 两个自定义战利品类型必须赶在数据包加载之前注册好，这里显式触发类初始化
        BatchCraftingBookFunction.ensureRegistered();
        BatchCraftingChestLootCondition.ensureRegistered();

        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override
                    public ResourceLocation getFabricId() {
                        return new ResourceLocation(CreateHandMade.MODID, "batch_crafting_loot_modifiers");
                    }

                    @Override
                    public void onResourceManagerReload(ResourceManager manager) {
                        // 显式限定到外层静态方法：匿名类继承了 ResourceManagerReloadListener 的
                        // 六参 reload(...)，裸调 reload(manager) 会绑到那个重载上。
                        BatchCraftingLootModifier.reload(manager);
                    }
                });

        // 注意：MODIFY 的参数列表随 Fabric API 版本变过（1.1.13+ 多了 ResourceManager / LootDataManager 两个前置参数），
        // 这里用 lambda 全量接住，签名不匹配时编译期就会报错。
        LootTableEvents.MODIFY.register((resourceManager, lootDataManager, id, tableBuilder, source) -> {
            List<BatchCraftingLootModifier> modifiers = loaded;
            if (modifiers.isEmpty()) return;

            String tableId = id.toString();
            for (BatchCraftingLootModifier modifier : modifiers) {
                if (modifier.tables.contains(tableId)) {
                    modifier.inject(tableBuilder);
                }
            }
        });
    }

    /** 往表里插一个「掷一次、按权重挑等级、带概率与开关条件」的池。 */
    private void inject(LootTable.Builder tableBuilder) {
        LootPool.Builder pool = LootPool.lootPool()
                .when(LootItemRandomChanceCondition.randomChance(chance))
                .when(BatchCraftingChestLootCondition::new);

        boolean hasEntry = false;
        for (int i = 0; i < levelWeights.size(); i++) {
            int weight = levelWeights.get(i);
            if (weight <= 0) continue;   // 权重 0 = 这一级不出现

            int level = i + 1;
            pool.add(LootItem.lootTableItem(Items.ENCHANTED_BOOK)
                    .setWeight(weight)
                    .apply(() -> new BatchCraftingBookFunction(level)));
            hasEntry = true;
        }

        if (hasEntry) {
            tableBuilder.withPool(pool);
        }
    }

    /**
     * 扫描 {@code loot_modifiers/*.json} 并重建缓存的修饰器列表。
     *
     * <p>只认本模组命名空间下的文件；解析失败的文件单独 WARN 后跳过，不影响其它文件。</p>
     */
    private static void reload(ResourceManager manager) {
        List<BatchCraftingLootModifier> parsed = new ArrayList<>();

        Map<ResourceLocation, Resource> found = manager.listResources(DIR, path -> path.getPath().endsWith(".json"));
        for (Map.Entry<ResourceLocation, Resource> entry : found.entrySet()) {
            ResourceLocation fileId = entry.getKey();
            if (!isOurs(fileId)) continue;

            try (BufferedReader reader = entry.getValue().openAsReader()) {
                JsonElement json = GSON.fromJson(reader, JsonElement.class);
                if (json == null || !json.isJsonObject()) continue;

                JsonObject object = json.getAsJsonObject();
                DataResult<BatchCraftingLootModifier> result = CODEC.parse(JsonOps.INSTANCE, object);
                BatchCraftingLootModifier modifier = result.result().orElse(null);
                if (modifier == null) {
                    CreateHandMade.LOGGER.warn("batch_crafting loot modifier {} is invalid: {}",
                            fileId, result.error().orElse(null));
                    continue;
                }
                parsed.add(modifier);
            } catch (Exception e) {
                CreateHandMade.LOGGER.warn("failed to read batch_crafting loot modifier {}", fileId, e);
            }
        }

        loaded = List.copyOf(parsed);
        CreateHandMade.LOGGER.info("Loaded {} batch_crafting loot modifier(s)", parsed.size());
    }

    /**
     * 这份文件是不是本模组的修饰器。
     *
     * <p>1.20.1 的 {@code listResources} 返回的键有两种形态（命名空间在前 / 目录里带命名空间前缀），
     * 两种都认，避免不同 Fabric API 小版本的差异。</p>
     */
    private static boolean isOurs(ResourceLocation fileId) {
        return CreateHandMade.MODID.equals(fileId.getNamespace())
                || fileId.getPath().startsWith(CreateHandMade.MODID + "/");
    }
}
