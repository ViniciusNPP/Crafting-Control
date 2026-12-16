package com.craftingscontrol.recipe;

import java.util.List;
import java.util.Map;

import net.minecraft.world.item.ItemStack;

/**
 * Quantidade minima/maxima de crafts de uma vez nas receitas da mesa de trabalho e da smithing table.
 * As receitas escaladas sao guardadas por identidade da receita; os mixins dos menus consultam aqui.
 *
 * <p>N = menor pilha entre os ingredientes que empilham (os demais gastam 1), limitado ao maximo; abaixo do minimo a receita
 * nao vale. Sai {@code quantidade * N} do resultado e cada ingrediente perde N.
 */
public final class RecipeScaling {
	private static volatile Map<Object, int[]> scaled = Map.of();

	/** Quantos crafts o ResultSlot/SmithingMenu vai gastar na retirada em andamento (1 = normal). */
	public static final ThreadLocal<Integer> TAKE = ThreadLocal.withInitial(() -> 1);

	private RecipeScaling() {
	}

	/** {@code map} deve ser um IdentityHashMap: receita -> {minimo, maximo}. */
	public static void set(Map<Object, int[]> map) {
		scaled = map;
	}

	public static boolean isScaled(Object recipe) {
		return scaled.containsKey(recipe);
	}

	/** 1 se a receita nao escala; 0 se esta abaixo do minimo; senao o N de crafts. */
	public static int crafts(Object recipe, List<ItemStack> inputs, ItemStack assembled) {
		int[] range = scaled.get(recipe);
		if (range == null) {
			return 1;
		}
		int n = Integer.MAX_VALUE;
		for (ItemStack s : inputs) {
			if (!s.isEmpty() && s.getMaxStackSize() > 1) {
				n = Math.min(n, s.getCount());
			}
		}
		n = Math.min(n == Integer.MAX_VALUE ? 1 : n, range[1]);
		int per = Math.max(1, assembled.getCount());
		n = Math.min(n, Math.max(1, assembled.getMaxStackSize() / per));
		return n < range[0] ? 0 : n;
	}
}
