import io
import re
import sys

path = 'src/main/java/com/alben/createhandmade/item/InfusionGunItem.java'
src = open(path, encoding='utf-8').read()
lines = src.split('\n')

# ---- 1) 定位 tryInjectItemsImpl 方法整体范围（按大括号配平） ----
start = None
for i, ln in enumerate(lines):
    if 'private static HandMadeResult tryInjectItemsImpl(' in ln:
        start = i
        break
assert start is not None, 'method start not found'

# 方法体从签名行开始，到下一个同级方法（finishInject）之前结束
end = None
for i in range(start + 1, len(lines)):
    if lines[i].startswith('    private static TransportedResult finishInject('):
        end = i - 1
        break
assert end is not None, 'method end not found'
print('method lines', start + 1, '..', end + 1)

new_method = '''    private static HandMadeResult tryInjectItemsImpl(Level level, BlockPos pos, LivingEntity entity,
                                                     ItemStack gun, @Nullable FilterItemStack filter,
                                                     boolean simulate) {
        if (level.isClientSide) return HandMadeResult.CLIENT_SIDE;

        TransportedItemStackHandlerBehaviour handler =
                BlockEntityBehaviour.get(level, pos, TransportedItemStackHandlerBehaviour.TYPE);
        if (handler == null) return HandMadeResult.INVALID_TARGET;

        InfusionGunContents contents = getContents(gun);
        if (contents.isEmpty()) return HandMadeResult.NO_FLUID;

        boolean[] success = {false};
        // ★ 批量加工附魔：一次注入按等级连做 N 次（2/4/8），耐久仍只扣 1 点。
        //   每份都重新判定"还需要多少流体"——不够就停（部分完成、已灌的保留）。
        int batch = BatchCrafting.getBatchSize(gun);
        long[] fluidLeft = {contents.fluid().getAmount()};

        handler.handleProcessingOnAllItems(item -> {
            if (success[0]) return TransportedResult.doNothing();
            ItemStack stack = item.stack;
            if (stack.isEmpty()) return TransportedResult.doNothing();

            int done = 0;
            long fluidNow = fluidLeft[0];
            List<ItemStack> allResults = new ArrayList<>();

            while (done < batch && done < stack.getCount()) {
                FluidStack available =
                        new FluidStack(contents.fluid().getFluid(), fluidNow, contents.fluid().getTag());

                Recipe<?> recipe = findFillingRecipe(level, stack, available);
                if (recipe != null) {
                    FluidIngredient required = getRequiredFluidOf(recipe);
                    if (required == null) break;

                    List<FluidStack> matching = required.getMatchingFluidStacks();
                    // PORT NOTE: create-fabric 的 FluidStack#getAmount() 是 long
                    long requiredAmount = matching.isEmpty() ? 0L : matching.get(0).getAmount();
                    if (requiredAmount <= 0L || fluidNow < requiredAmount) break;

                    List<ItemStack> results;
                    if (recipe instanceof ProcessingRecipe<?> pr) {
                        results = pr.rollResults();
                    } else {
                        results = new ArrayList<>();
                        results.add(recipe.getResultItem(level.registryAccess()).copy());
                    }

                    // ★ 过滤产物
                    if (!resultsPassFilter(level, results, filter)) break;

                    allResults.addAll(results);
                    fluidNow -= requiredAmount;
                    done++;
                    continue;
                }

                if (GenericItemFilling.canItemBeFilled(level, stack)) {
                    int required = GenericItemFilling.getRequiredAmountForItem(level, stack, available);
                    if (required <= 0 || fluidNow < required) break;

                    ItemStack simulatedResult = GenericItemFilling.fillItem(
                            level, required, stack.copy(), available.copy());
                    if (simulatedResult.isEmpty()) break;

                    List<ItemStack> results = new ArrayList<>();
                    results.add(simulatedResult);

                    // ★ 过滤产物
                    if (!resultsPassFilter(level, results, filter)) break;

                    allResults.addAll(results);
                    fluidNow -= required;
                    done++;
                    continue;
                }

                break;
            }

            if (done == 0) return TransportedResult.doNothing();

            success[0] = true;
            if (simulate) return TransportedResult.doNothing();   // 预演：到此为止

            fluidLeft[0] = fluidNow;
            long consumed = contents.fluid().getAmount() - fluidNow;
            if (consumed > 0L) {
                setContents(gun, contents.withDrain((int) consumed));
                broadcastFluidParticles(level, pos, contents.fluid());
            }

            return finishInjectCount(item, stack, allResults, done);
        });

        if (simulate) {
            return success[0] ? HandMadeResult.SUCCESS : HandMadeResult.NO_RECIPE;
        }

        if (success[0]) {
            damageGun(gun, entity);
            level.playSound(null, pos, FluidHelper.getEmptySound(contents.fluid()),
                    SoundSource.PLAYERS, 0.8f, 1.0f + level.random.nextFloat() * 0.2f);
            return HandMadeResult.SUCCESS;
        }
        return HandMadeResult.NO_RECIPE;
    }'''

lines[start:end + 1] = new_method.split('\n')

# ---- 2) 清理 onRightClickBlock 里的冲突块（保留 ours 的 InteractionResult 语义） ----
src2 = '\n'.join(lines)
conflict = re.search(
    r'<<<<<<< ours\n(.*?)=======\n(.*?)>>>>>>> theirs\n',
    src2, re.S)
assert conflict, 'right-click conflict not found'
lines = src2.split('\n')
# 该块位于 onRightClickBlock：ours 的写法已经带上 player 参数并返回 InteractionResult
for i, ln in enumerate(lines):
    if ln.startswith('<<<<<<< ours'):
        # 找配对的 ======= 与 >>>>>>>，删掉 theirs 与三个标记行，保留 ours
        j = i + 1
        keep = []
        while not lines[j].startswith('======='):
            keep.append(lines[j])
            j += 1
        k = j + 1
        while not lines[k].startswith('>>>>>>>'):
            k += 1
        lines[i:k + 1] = keep
        break

open(path, 'w', encoding='utf-8').write('\n'.join(lines))
print('done')
