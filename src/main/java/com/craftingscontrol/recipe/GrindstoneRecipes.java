package com.craftingscontrol.recipe;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import it.unimi.dsi.fastutil.objects.Object2IntMap;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/**
 * Receitas da pedra de amolar. O jogo nao tem receitas para ela (reparar e desencantar sao codigo fixo),
 * entao estas ficam so no mod e o {@code GrindstoneMenuMixin} as consulta antes do comportamento normal.
 *
 * <p>Tres modos (ver {@link CustomRecipe#grindMode()}): livre (craft), reparar o item de cima gastando o de baixo,
 * e desencantar (item encantado + livro = livro encantado). Os dois quadrados valem em qualquer ordem; cada
 * ingrediente so e gasto se a receita mandar.
 */
public final class GrindstoneRecipes {
	public static final String DISENCHANT_RULE = "grindstone_disenchant";
	/** Id da receita embutida de desencantar (aparece na lista como pre-pronta). */
	public static final String DISENCHANT_ID = "craftings_control:preset/grindstone/enchanted_book";

	private static final TagKey<Enchantment> CURSE = TagKey.create(Registries.ENCHANTMENT, Identifier.withDefaultNamespace("curse"));
	private static final TagKey<Enchantment> TOOLTIP_ORDER = TagKey.create(Registries.ENCHANTMENT,
			Identifier.withDefaultNamespace("tooltip_order"));

	private static volatile List<CustomRecipe> recipes = List.of();

	private GrindstoneRecipes() {
	}

	/** Receita pre-pronta que existe so no codigo (nao e uma receita do jogo). */
	public record Builtin(String origin, String rule, CustomRecipe recipe) {
	}

	public static List<Builtin> builtins() {
		// livro encantado com os encantamentos do item; o item perde os encantamentos mas nao e gasto, so o livro
		CustomRecipe disenchant = new CustomRecipe("", CustomRecipe.makeId(DISENCHANT_ID.replace(':', '_')), false,
				List.of("", "minecraft:book"), "minecraft:enchanted_book", 1, "minecraft:book", "", Station.GRINDSTONE,
				CustomRecipe.grindOptions(CustomRecipe.GRIND_DISENCHANT, CustomRecipe.PASS_ALL, false, true));
		return List.of(new Builtin(DISENCHANT_ID, DISENCHANT_RULE, disenchant));
	}

	public static void set(List<CustomRecipe> list) {
		recipes = List.copyOf(list);
	}

	public static boolean isEmpty() {
		return recipes.isEmpty();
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

	// ------------------------------------------------------------------ busca

	/** O que sai e o que sobra em cada quadrado depois de pegar o resultado. */
	public record Match(ItemStack result, ItemStack keep0, ItemStack keep1) {
	}

	private record Out(ItemStack result, ItemStack keepTop, ItemStack keepBottom) {
	}

	private record Last(ItemStack a, ItemStack b, @Nullable Match match) {
	}

	private static final ThreadLocal<Last> LAST = new ThreadLocal<>();
	private static final ThreadLocal<ItemStack> PENDING_SECOND = new ThreadLocal<>();

	/** {@link #find} guardando o resultado, para o que sobra ao pegar o item ser exatamente o que foi mostrado. */
	public static @Nullable Match compute(ItemStack s0, ItemStack s1, HolderLookup.@Nullable Provider registries) {
		Match match = find(s0, s1, registries);
		LAST.set(new Last(s0, s1, match));
		return match;
	}

	public static @Nullable Match find(ItemStack s0, ItemStack s1, HolderLookup.@Nullable Provider registries) {
		if (recipes.isEmpty() || (s0.isEmpty() && s1.isEmpty())) {
			return null;
		}
		for (CustomRecipe r : recipes) {
			for (int swap = 0; swap < 2; swap++) {
				ItemStack top = swap == 0 ? s0 : s1; // quem faz o papel do quadrado de cima da receita
				ItemStack bottom = swap == 0 ? s1 : s0;
				Out out = switch (r.grindMode()) {
					case CustomRecipe.GRIND_REPAIR -> repair(r, top, bottom);
					case CustomRecipe.GRIND_DISENCHANT -> disenchant(r, top, bottom, registries);
					default -> craft(r, top, bottom, registries);
				};
				if (out != null) {
					return swap == 0 ? new Match(out.result(), out.keepTop(), out.keepBottom())
							: new Match(out.result(), out.keepBottom(), out.keepTop());
				}
			}
		}
		return null;
	}

	private static @Nullable Out craft(CustomRecipe r, ItemStack top, ItemStack bottom, HolderLookup.@Nullable Provider registries) {
		if (!fits(r.cells().get(0), top) || !fits(r.cells().get(1), bottom)
				|| !Attrs.ingredientOk(r, 0, top) || !Attrs.ingredientOk(r, 1, bottom)) {
			return null;
		}
		Identifier id = Identifier.tryParse(r.result());
		Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
		if (item == null) {
			return null;
		}
		// N crafts de uma vez: a menor pilha entre os itens empilhaveis (os demais gastam 1), de minimo a maximo da receita
		int n = Integer.MAX_VALUE;
		for (ItemStack s : List.of(top, bottom)) {
			if (!s.isEmpty() && s.getMaxStackSize() > 1) {
				n = Math.min(n, s.getCount());
			}
		}
		ItemStack result = new ItemStack(item);
		int per = Math.max(1, r.count());
		n = Math.min(Math.min(n == Integer.MAX_VALUE ? 1 : n, r.maxCount()), Math.max(1, result.getMaxStackSize() / per));
		if (n < r.minCount()) {
			return null;
		}
		Attrs.applyResult(r, result, registries);
		result.setCount(Math.min(per * n, result.getMaxStackSize()));
		return new Out(result, keep(top, r.consumesTop(), n), keep(bottom, r.consumesBottom(), n));
	}

	/** Repara o item de cima por completo; ele sempre sai do quadrado (o resultado e ele mesmo reparado). */
	private static @Nullable Out repair(CustomRecipe r, ItemStack top, ItemStack bottom) {
		if (!matches(r.cells().get(0), top) || !top.isDamaged() || !matches(r.cells().get(1), bottom)) {
			return null;
		}
		ItemStack result = top.copy();
		result.setDamageValue(0);
		return new Out(result, ItemStack.EMPTY, keep(bottom, r.consumesBottom()));
	}

	/** Passa os encantamentos (sem as maldicoes) do item para um livro encantado; o item perde o que passou. */
	private static @Nullable Out disenchant(CustomRecipe r, ItemStack top, ItemStack bottom, HolderLookup.@Nullable Provider registries) {
		String book = r.cells().get(1).isEmpty() ? "minecraft:book" : r.cells().get(1);
		String wanted = r.cells().get(0);
		if (top.isEmpty() || top.getCount() != 1 || top.is(Items.ENCHANTED_BOOK) || !matches(book, bottom)
				|| (!wanted.isEmpty() && !matches(wanted, top)) || !EnchantmentHelper.hasAnyEnchantments(top)) {
			return null;
		}
		Map<Holder<Enchantment>, Integer> found = new LinkedHashMap<>();
		for (Object2IntMap.Entry<Holder<Enchantment>> entry : EnchantmentHelper.getEnchantmentsForCrafting(top).entrySet()) {
			if (!entry.getKey().is(CURSE)) {
				found.put(entry.getKey(), entry.getIntValue());
			}
		}
		if (found.isEmpty()) {
			return null;
		}
		// ordem da lista que o jogo mostra no tooltip (tag tooltip_order primeiro); sem registro, a ordem do item
		List<Holder<Enchantment>> ordered = new ArrayList<>();
		if (registries != null) {
			registries.lookupOrThrow(Registries.ENCHANTMENT).get(TOOLTIP_ORDER).ifPresent(set -> set.forEach(h -> {
				if (found.containsKey(h) && !ordered.contains(h)) {
					ordered.add(h);
				}
			}));
		}
		for (Holder<Enchantment> h : found.keySet()) {
			if (!ordered.contains(h)) {
				ordered.add(h);
			}
		}
		Map<Holder<Enchantment>, Integer> picked = new LinkedHashMap<>();
		switch (r.grindPass()) {
			case CustomRecipe.PASS_TOP -> picked.put(ordered.get(0), found.get(ordered.get(0)));
			case CustomRecipe.PASS_DOWN -> picked.put(ordered.get(ordered.size() - 1), found.get(ordered.get(ordered.size() - 1)));
			default -> ordered.forEach(h -> picked.put(h, found.get(h)));
		}
		ItemStack result = new ItemStack(Items.ENCHANTED_BOOK);
		EnchantmentHelper.updateEnchantments(result, m -> picked.forEach((h, level) -> m.upgrade(h, level)));
		ItemStack stripped = top.copy();
		EnchantmentHelper.updateEnchantments(stripped, m -> m.removeIf(picked::containsKey));
		return new Out(result, r.consumesTop() ? ItemStack.EMPTY : stripped, keep(bottom, r.consumesBottom()));
	}

	private static ItemStack keep(ItemStack stack, boolean consume) {
		return keep(stack, consume, 1);
	}

	/** O que sobra de um quadrado depois de gastar {@code n} (itens que nao empilham gastam 1). */
	private static ItemStack keep(ItemStack stack, boolean consume, int n) {
		if (!consume) {
			return stack.copy();
		}
		int left = stack.getCount() - (stack.getMaxStackSize() > 1 ? n : 1);
		return left > 0 ? stack.copyWithCount(left) : ItemStack.EMPTY;
	}

	/**
	 * Ao pegar o resultado, o jogo esvazia os dois quadrados. Aqui o que a receita manda ficar volta para eles.
	 * Chamado no lugar de {@code setItem(slot, vazio)} (primeiro o quadrado 0, depois o 1).
	 */
	public static ItemStack afterTake(Container container, int slot, ItemStack fallback) {
		if (slot == 0) {
			ItemStack a = container.getItem(0);
			ItemStack b = container.getItem(1);
			Last last = LAST.get();
			Match match = last != null && last.a() == a && last.b() == b ? last.match() : find(a, b, null);
			if (match != null) {
				PENDING_SECOND.set(match.keep1());
				return match.keep0();
			}
			PENDING_SECOND.remove();
		} else if (slot == 1 && PENDING_SECOND.get() != null) {
			ItemStack rest = PENDING_SECOND.get();
			PENDING_SECOND.remove();
			return rest;
		}
		return fallback;
	}

	private static boolean fits(String cell, ItemStack stack) {
		return cell.isEmpty() ? stack.isEmpty() : matches(cell, stack);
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
