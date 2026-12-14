package com.craftingscontrol.recipe;

import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Receitas da pedra de amolar. O jogo nao tem receitas para ela (reparar e desencantar sao codigo fixo),
 * entao estas ficam so no mod e o {@code GrindstoneMenuMixin} as consulta antes do comportamento normal.
 * Quadrado 0 e 1 aceitam os ingredientes em qualquer ordem; com um so ingrediente o outro quadrado fica vazio.
 */
public final class GrindstoneRecipes {
	private static volatile List<CustomRecipe> recipes = List.of();

	private GrindstoneRecipes() {
	}

	public static void set(List<CustomRecipe> list) {
		recipes = List.copyOf(list);
	}

	/** O item serve de ingrediente de alguma receita? (deixa colocar nos quadrados da pedra de amolar) */
	public static boolean accepts(ItemStack stack) {
		for (CustomRecipe r : recipes) {
			if (matches(r.cells().get(0), stack) || matches(r.cells().get(1), stack)) {
				return true;
			}
		}
		return false;
	}

	/** Resultado da primeira receita que combina com os dois quadrados, ou {@code null} para seguir o comportamento normal. */
	public static @Nullable ItemStack find(ItemStack input, ItemStack additional) {
		if (recipes.isEmpty() || (input.isEmpty() && additional.isEmpty())) {
			return null;
		}
		for (CustomRecipe r : recipes) {
			String a = r.cells().get(0);
			String b = r.cells().get(1);
			if (a.isEmpty()) {
				a = b;
				b = "";
			}
			if (a.isEmpty()) {
				continue;
			}
			boolean ok;
			if (b.isEmpty()) {
				ok = (matches(a, input) && additional.isEmpty()) || (matches(a, additional) && input.isEmpty());
			} else {
				ok = (matches(a, input) && matches(b, additional)) || (matches(b, input) && matches(a, additional));
			}
			if (ok) {
				Identifier id = Identifier.tryParse(r.result());
				Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
				if (item == null) {
					continue;
				}
				ItemStack out = new ItemStack(item);
				out.setCount(Math.min(r.count(), out.getMaxStackSize()));
				return out;
			}
		}
		return null;
	}

	private static @Nullable ItemStack pendingSecond;

	private static ItemStack leftover(ItemStack stack) {
		return stack.getCount() > 1 ? stack.copyWithCount(stack.getCount() - 1) : ItemStack.EMPTY;
	}

	/**
	 * Ao pegar o resultado, o jogo esvazia os dois quadrados. Numa receita do mod so 1 unidade de cada item e
	 * gasta; o resto fica. Chamado no lugar de {@code setItem(slot, vazio)} (primeiro o quadrado 0, depois o 1).
	 */
	public static synchronized ItemStack afterTake(Container container, int slot, ItemStack fallback) {
		if (slot == 0) {
			ItemStack a = container.getItem(0);
			ItemStack b = container.getItem(1);
			if (find(a, b) != null) {
				pendingSecond = leftover(b);
				return leftover(a);
			}
			pendingSecond = null;
		} else if (slot == 1 && pendingSecond != null) {
			ItemStack rest = pendingSecond;
			pendingSecond = null;
			return rest;
		}
		return fallback;
	}

	private static boolean matches(String cell, ItemStack stack) {
		if (cell.isEmpty() || stack.isEmpty()) {
			return false;
		}
		if (CustomRecipe.isTag(cell)) {
			Identifier tag = Identifier.tryParse(cell.substring(1));
			return tag != null && stack.is(TagKey.create(Registries.ITEM, tag));
		}
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(cell);
	}
}
