package com.alben.createhandmade.recipe;

import com.alben.createhandmade.CreateHandMade;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.Locale;

/**
 * 本模组自己的 {@link RecipeType} / {@link RecipeSerializer} 注册表（L3 独占层的地基）。
 *
 * <p>独占配方活在独立的 RecipeType 下，Create 的机器查不到，只有本模组工具能读到。</p>
 */
public enum HandMadeRecipeTypes {

    /** 手工工具独占配方（六个家族共用）。 */
    TOOL_RECIPE,

    /** 手锯 · 切石独占配方。 */
    STONECUTTING_RECIPE,

    /** 风箱独占配方。 */
    BELLOWS_RECIPE,

    /**
     * 手工序列组装（{@code create_hand_made:hand_sequenced_assembly}）。
     *
     * <p>与 {@code create:sequenced_assembly} 是两个独立类型：Create 的机器看不到它，
     * 只有本模组的 6 个手工具会推进它。JSON 形状与 {@code create:sequenced_assembly} 一致
     * （步骤在解码期被 Create 的编解码器展开成普通配方，见 {@link HandMadeSequencedAssemblyRecipe}）。</p>
     */
    HAND_SEQUENCED_ASSEMBLY,

    /**
     * 合成手套独占配方（{@code create_hand_made:crafting_glove_recipe}）。
     *
     * <p>和 {@link #STONECUTTING_RECIPE} 一样属于「原版配方格式 + 独立 type」的 L3：
     * 合成手套的网格语义需要每行里有空格位置，塞不进 {@link #TOOL_RECIPE} 的线性
     * {@code ingredients} 表，所以单独给一个 type + serializer。</p>
     *
     * <p><b>独占性：</b>Create 的动力合成器查的是 {@code minecraft:crafting} 与
     * {@code create:mechanical_crafting}，永远看不到本 type 下的配方 —— 只有
     * 合成手套（{@link HandMadeTool#CRAFTING_GLOVE} 的候选集）会读到。</p>
     */
    CRAFTING_GLOVE_RECIPE;

    private final Identifier id;
    private RecipeSerializer<?> serializer;
    private RecipeType<?> type;

    HandMadeRecipeTypes() {
        this.id = Identifier.fromNamespaceAndPath(CreateHandMade.MODID, name().toLowerCase(Locale.ROOT));
    }

    public Identifier getId() {
        return id;
    }

    @SuppressWarnings("unchecked")
    public <T extends RecipeSerializer<?>> T getSerializer() {
        return (T) serializer;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public <I extends net.minecraft.world.item.crafting.RecipeInput, R extends Recipe<I>> RecipeType<R> getType() {
        return (RecipeType<R>) type;
    }

    /** 在 mod 初始化时调用，注册全部 type + serializer。 */
    public static void register() {
        for (HandMadeRecipeTypes entry : values()) {
            // ★ 26.1 的 RecipeType.register(String) 只会注册到 minecraft: 命名空间，
            //   自定义命名空间必须自己 new 一个并走 Registry.register。
            RecipeType<?> created = new RecipeType<Recipe<?>>() {
                @Override
                public String toString() {
                    return entry.id.toString();
                }
            };
            entry.type = Registry.register(BuiltInRegistries.RECIPE_TYPE, entry.id, created);
        }

        bindSerializers();
    }

    private static void bindSerializers() {
        TOOL_RECIPE.serializer = HandMadeRecipeSerializers.toolRecipe();
        STONECUTTING_RECIPE.serializer = HandMadeRecipeSerializers.stonecutting();
        BELLOWS_RECIPE.serializer = HandMadeRecipeSerializers.bellows();
        HAND_SEQUENCED_ASSEMBLY.serializer = HandMadeRecipeSerializers.handSequencedAssembly();
        CRAFTING_GLOVE_RECIPE.serializer = HandMadeRecipeSerializers.craftingGlove();

        for (HandMadeRecipeTypes entry : values()) {
            Registry.register(BuiltInRegistries.RECIPE_SERIALIZER, entry.id, entry.serializer);
        }
    }
}
