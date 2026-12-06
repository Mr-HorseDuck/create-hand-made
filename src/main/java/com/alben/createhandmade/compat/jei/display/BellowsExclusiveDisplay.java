package com.alben.createhandmade.compat.jei.display;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.List;

/**
 * 风箱 · 第三方介质独占配方的归一化显示（v2 新增，对应上游
 * {@code BellowsExclusiveCategory} 的数据形态）。
 *
 * <p><b>为什么要单独一个显示类型：</b>介质体系 v2 起，{@code fan_type} 可以是任意已注册的
 * 鼓风类型 id —— 例如 Create: Dragons Plus 的 {@code coloring_red}、Create: More Catalysts
 * 的 {@code exploding}。这些类型没有对应的原版烹饪 / 缠魂 / 喷溅类别可挂，
 * 又都需要「风箱 + 某个专属配方」的展示，于是统一收进一个「风箱独占」类别。</p>
 *
 * <p><b>为什么带 {@code fanType} 而不是每种类型一个显示类型：</b>第三方类型是运行时才知道的
 * （由它们的模组注册），静态编译期不可能给每个类型写一个 record。所以一个 record 带
 * {@code fanType} 字段，类别按类型分实例、显示类型仍各自独立（{@code IRecipeType} 不共享，
 * 免得 JEI 的配方 id 在不同类别之间撞车）。</p>
 *
 * @param id      配方 id（取原生配方 holder 的 id：JEI 的收藏 / 书签 / 历史据此稳定）
 * @param fanType 这条配方需要的鼓风类型 id
 * @param input   输入原料
 * @param results 产物列表（多产物、各自带概率 —— 独占配方没有烹饪语义，全部显示）
 */
public record BellowsExclusiveDisplay(Identifier id, Identifier fanType, Ingredient input,
                                      List<ItemStackTemplate> results) {
}