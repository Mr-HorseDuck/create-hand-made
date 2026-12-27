package com.alben.createhandmade.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Optional;

/**
 * 「合成手套」的 L3 独占配方类（{@code create_hand_made:crafting_glove_recipe}）。
 *
 * <p><b>独占性：</b>它不是 Create 的配方类型，Create 的动力合成器（查
 * {@code RecipeType.CRAFTING} 与 {@code create:mechanical_crafting}）<b>永远看不到</b>它，
 * 只有合成手套（{@link HandMadeTool#CRAFTING_GLOVE} 的候选集）会读到。</p>
 *
 * <p><b>格式：</b>与原版有序合成配方一致（{@code pattern} + {@code key} + {@code result}），
 * 另外多两个可选字段：
 * <ul>
 *   <li>{@code accept_mirrored}（默认 {@code false}，与 Create 动力合成配方的
 *       字段名与默认值一致）；</li>
 *   <li>{@code mode}（{@code manual} / {@code motorless}，默认 {@code manual}）——
 *       这条 L3 配方归到 JEI 的哪个页（手动合成 / 无动力合成）。</li>
 * </ul>
 * 所以整合包作者可以从一条 {@code create:mechanical_crafting} 配方原样改 {@code type} 过来。</p>
 *
 * <p><b>为什么继承原版 {@link ShapedRecipe}：</b>它的
 * {@code (Recipe.CommonInfo, CraftingRecipe.CraftingBookInfo, ShapedRecipePattern, ItemStackTemplate)}
 * 构造、{@code getWidth()/getHeight()/getIngredients()/assemble()/display()} 都可以直接复用。
 * 原版 {@code ShapedRecipe} 的 {@code getType()} 返回 {@code RecipeType.CRAFTING}、
 * {@code getSerializer()} 返回原版 serializer，这里覆盖成自定义的。</p>
 *
 * <p><b>26.1 适配：</b>26.1 的 {@code ShapedRecipe} 把 {@code pattern} / {@code result}
 * 改成了 private 字段（没有公开访问器），所以本类自己保留一份引用用于 {@link #matches}
 * 与 {@link #assemble}。另外 26.1 没有 {@code canCraftInDimensions}，尺寸快速拒绝直接
 * 比较输入网格与配方宽高。</p>
 *
 * <p><b>镜像：</b>{@code accept_mirrored = true} 时沿用原版的对称匹配
 * （{@code pattern.matches(input)} 自带镜像容忍）；为 {@code false} 时只看原样摆放
 * （{@link #matches} 与 Create 的 {@code MechanicalCraftingRecipe#matches} 一致）。
 * 默认 {@code false}，与 Create 动力合成配方对齐：摆反了不算成。</p>
 */
public class HandMadeCraftingGloveRecipe extends ShapedRecipe {

    /** {@code accept_mirrored} 缺省时的值（与 Create 的 {@code mechanical_crafting} 一致）。 */
    public static final boolean DEFAULT_ACCEPT_MIRRORED = false;

    /**
     * 「这条 L3 配方算哪一类」——对应 JEI 的两个页（无动力合成 / 手动合成）。
     *
     * <ul>
     *   <li>{@link #MANUAL}（手动合成）：默认值。等价于原版 {@code crafting} 那一档 ——
     *       不需要任何动力，手套直接做；</li>
     *   <li>{@link #MOTORLESS}（无动力合成）：等价于 {@code create:mechanical_crafting} 那一档，
     *       由手套代劳（不用动力合成器）；</li>
     * </ul>
     */
    public enum Mode {
        /** 手动合成（默认）：出现在「手动合成」JEI 页。 */
        MANUAL("manual"),
        /** 无动力合成：出现在「无动力合成」JEI 页。 */
        MOTORLESS("motorless");

        private final String key;

        Mode(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }

        /** 反序列化用；识别不了的名字回落到 {@link #MANUAL}。 */
        public static Mode byKey(String key) {
            for (Mode m : values()) {
                if (m.key.equals(key)) {
                    return m;
                }
            }
            return MANUAL;
        }
    }

    public static final MapCodec<HandMadeCraftingGloveRecipe> MAP_CODEC = RecordCodecBuilder.mapCodec(
            instance -> instance.group(
                    Recipe.CommonInfo.MAP_CODEC.forGetter(r -> r.commonInfo),
                    CraftingRecipe.CraftingBookInfo.MAP_CODEC.forGetter(r -> r.bookInfo),
                    ShapedRecipePattern.MAP_CODEC.forGetter(r -> r.pattern),
                    ItemStackTemplate.CODEC.fieldOf("result").forGetter(r -> r.resultTemplate),
                    Codec.BOOL.optionalFieldOf("accept_mirrored", DEFAULT_ACCEPT_MIRRORED)
                            .forGetter(HandMadeCraftingGloveRecipe::acceptsMirrored),
                    Codec.STRING.optionalFieldOf("mode", Mode.MANUAL.key())
                            .forGetter(r -> r.mode().key())
            ).apply(instance, HandMadeCraftingGloveRecipe::create));

    public static final StreamCodec<RegistryFriendlyByteBuf, HandMadeCraftingGloveRecipe> STREAM_CODEC =
            StreamCodec.composite(
                    Recipe.CommonInfo.STREAM_CODEC, r -> r.commonInfo,
                    CraftingRecipe.CraftingBookInfo.STREAM_CODEC, r -> r.bookInfo,
                    ShapedRecipePattern.STREAM_CODEC, r -> r.pattern,
                    ItemStackTemplate.STREAM_CODEC, r -> r.resultTemplate,
                    ByteBufCodecs.BOOL, HandMadeCraftingGloveRecipe::acceptsMirrored,
                    ByteBufCodecs.STRING_UTF8, r -> r.mode().key(),
                    HandMadeCraftingGloveRecipe::create);

    private final ShapedRecipePattern pattern;
    private final ItemStackTemplate resultTemplate;
    private final boolean acceptMirrored;
    private final Mode mode;

    public HandMadeCraftingGloveRecipe(Recipe.CommonInfo commonInfo,
                                       CraftingRecipe.CraftingBookInfo bookInfo,
                                       ShapedRecipePattern pattern,
                                       ItemStackTemplate result,
                                       boolean acceptMirrored,
                                       Mode mode) {
        super(commonInfo, bookInfo, pattern, result);
        this.pattern = pattern;
        this.resultTemplate = result;
        this.acceptMirrored = acceptMirrored;
        this.mode = mode == null ? Mode.MANUAL : mode;
    }

    /** codec 工厂：JSON / 网络里 {@code mode} 是字符串，需要转成枚举。 */
    private static HandMadeCraftingGloveRecipe create(Recipe.CommonInfo commonInfo,
                                                      CraftingRecipe.CraftingBookInfo bookInfo,
                                                      ShapedRecipePattern pattern,
                                                      ItemStackTemplate result,
                                                      boolean acceptMirrored,
                                                      String mode) {
        return new HandMadeCraftingGloveRecipe(commonInfo, bookInfo, pattern, result,
                acceptMirrored, Mode.byKey(mode));
    }

    /** 是否接受左右镜像摆放。 */
    public boolean acceptsMirrored() {
        return acceptMirrored;
    }

    /** 这条配方归到哪个 JEI 页（手动合成 / 无动力合成）。 */
    public Mode mode() {
        return mode;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Override
    public RecipeType<CraftingRecipe> getType() {
        return (RecipeType) HandMadeRecipeTypes.CRAFTING_GLOVE_RECIPE.getType();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Override
    public RecipeSerializer<ShapedRecipe> getSerializer() {
        return (RecipeSerializer) HandMadeRecipeTypes.CRAFTING_GLOVE_RECIPE.getSerializer();
    }

    @Override
    public int getWidth() {
        return pattern.width();
    }

    @Override
    public int getHeight() {
        return pattern.height();
    }

    @Override
    public List<Optional<Ingredient>> getIngredients() {
        return pattern.ingredients();
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        return resultTemplate.create();
    }

    /**
     * 网格判定。
     *
     * <p>统一走「滑窗 + 可选左右翻转」这一条路径：</p>
     * <ul>
     *   <li>滑窗：玩家把 2×2 的小配方摆在 3×3 连通块里的任意位置都算匹配
     *       （原版工作台就是这个语义，写法照 {@code MechanicalCraftingRecipe#matches}）；</li>
     *   <li>翻转：只有 {@code accept_mirrored} 为 true 的配方才多试一次镜像摆放。</li>
     * </ul>
     *
     * <p>改造前 {@code accept_mirrored} 分支直接交回 {@code pattern.matches(input)}，
     * 而那条原版路径对「打了镜像标记的配方」要求<b>位置完全对齐</b>，于是同一个配方
     * 只有不镜像时能错位摆放、镜像时必须对齐，手感上自相矛盾。</p>
     */
    @Override
    public boolean matches(CraftingInput input, Level level) {
        int width = getWidth();
        int height = getHeight();
        if (input.width() < width || input.height() < height) {
            return false;
        }
        for (int offsetX = 0; offsetX <= input.width() - width; offsetX++) {
            for (int offsetY = 0; offsetY <= input.height() - height; offsetY++) {
                if (matchesAt(input, offsetX, offsetY, false)) {
                    return true;
                }
                if (acceptMirrored && matchesAt(input, offsetX, offsetY, true)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 在给定偏移处逐格比对；{@code mirrored} 时把配方列序左右翻转。
     *
     * <p>配方范围外的格必须为空 —— 否则「3×3 里摆了 2×2 配方 + 一堆多余材料」会误判。</p>
     */
    private boolean matchesAt(CraftingInput input, int offsetX, int offsetY, boolean mirrored) {
        int width = getWidth();
        int height = getHeight();
        List<Optional<Ingredient>> ingredients = pattern.ingredients();
        int inputWidth = input.width();
        int inputHeight = input.height();
        for (int i = 0; i < inputWidth; i++) {
            for (int j = 0; j < inputHeight; j++) {
                int k = i - offsetX;
                int l = j - offsetY;
                Optional<Ingredient> expected = Optional.empty();
                if (k >= 0 && l >= 0 && k < width && l < height) {
                    int srcX = mirrored ? width - 1 - k : k;
                    expected = ingredients.get(srcX + l * width);
                }
                if (!Ingredient.testOptionalIngredient(expected, input.getItem(i + j * inputWidth))) {
                    return false;
                }
            }
        }
        return true;
    }
}
