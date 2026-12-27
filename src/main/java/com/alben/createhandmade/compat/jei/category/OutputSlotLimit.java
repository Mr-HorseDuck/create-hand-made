package com.alben.createhandmade.compat.jei.category;

/**
 * 配方页产物格的可见槽数上限。
 *
 * <p><b>问题</b>：本模组的风箱 / 碾钵等类别的产物槽是照抄 Create 的排法 —— 一列两格、
 * 每往上一行 {@code y -= 19}（{@code int yOffset = (i / 2) * -19;}）。配方只有 4 个产物时
 * 正好两行；再多一行（第 5~6 个）就顶到画布上沿，7 个以上直接画到背景外面去了。
 * Create 自己的类别同样如此，但 Create 的配方产物数很少超过 4，所以没暴露。</p>
 *
 * <p><b>做法</b>：不去动排版（保持与 Create 逐像素一致），只把「能完整落在画布内」的
 * 槽数算出来，超出部分由调用方注册成<b>隐藏产物</b> —— 看不见，但 JEI 的「用途查询」
 * 照样能从这些产物反查到这条配方，可见性和可发现性都保住。</p>
 *
 * <p>槽位几何取自 {@code AllGuiTextures.JEI_SLOT}（18×18）与 {@code getRenderedSlot()}
 * 的背景偏移 {@code (-1, -1)}：一格连同描边实际占 {@link #SLOT_SIZE}=18 像素，
 * 行距 {@link #ROW_STEP}=19。</p>
 */
public final class OutputSlotLimit {

    /** 一个产物格连同背景描边的占位高度。 */
    public static final int SLOT_SIZE = 18;
    /** 相邻两行的 y 间距（与 Create 的 {@code (i / 2) * -19} 一致）。 */
    public static final int ROW_STEP = 19;
    /** 每行两列（{@code i % 2}，x 偏移 0 / 19）。 */
    public static final int COLUMNS = 2;
    /** 防呆上限：任何正常画布也放不下这么多行。 */
    private static final int MAX_ROWS = 8;

    private OutputSlotLimit() {
    }

    /**
     * 从 {@code baseY}（第一行产物的槽位上边）开始往上排，能<b>完整</b>画在
     * {@code [0, canvasHeight)} 之内的产物槽总数。
     *
     * <p>例：背景 177×70、{@code baseY = 51} → 三行（y=51 / 32 / 13）→ 6 个；
     * 背景 177×70、{@code baseY = 37}（碾钵页）→ 两行（y=37 / 18）→ 4 个
     * （第三行 y=-1 会出画布）。</p>
     */
    public static int visibleSlots(int baseY, int canvasHeight) {
        int rows = 0;
        while (rows < MAX_ROWS) {
            int y = baseY - rows * ROW_STEP;
            if (y < 0 || y + SLOT_SIZE > canvasHeight) {
                break;
            }
            rows++;
        }
        return rows * COLUMNS;
    }
}
