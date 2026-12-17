package com.craftingscontrol.fletching;

import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

import com.craftingscontrol.recipe.Attrs;
import com.craftingscontrol.recipe.CustomRecipe;
import com.craftingscontrol.recipe.Station;

/**
 * Receitas da mesa de flecheiro: [topo] [meio] [baixo]. Todas sao {@link CustomRecipe} (as do jogador e as embutidas).
 *
 * <p>Quantidade: a mesa faz N crafts de uma vez, onde N e a menor pilha entre os ingredientes empilhaveis (os que nao
 * empilham, como pocoes, gastam 1), limitado ao maximo da receita; abaixo do minimo a receita nao vale. Sai
 * {@code quantidade * N} do resultado.
 *
 * <p>Pocoes: cada campo e uma pocao escolhida, "none" (sem efeito) ou "auto" (padrao). Resultado automatico = a pocao do
 * ingrediente; ingrediente automatico = o efeito escolhido no resultado.
 */
public final class FletchingRecipes {
	public static final String RULE = "fletching";
	private static final String PREFIX = "craftings_control:preset/fletching/";
	public static final String ARROW_ID = PREFIX + "arrow";
	public static final String SPECTRAL_ID = PREFIX + "spectral_arrow";

	private static volatile List<CustomRecipe> custom = List.of();

	private FletchingRecipes() {
	}

	/** Receita embutida que existe so no codigo. */
	public record Builtin(String origin, String rule, CustomRecipe recipe, boolean editable) {
	}

	public static List<Builtin> builtins() {
		return List.of(
				builtin("arrow", List.of("minecraft:flint", "minecraft:stick", "minecraft:feather"), "minecraft:arrow", 8, 1),
				builtin("spectral_arrow", List.of("minecraft:glowstone_dust", "minecraft:arrow", ""), "minecraft:spectral_arrow", 1, 1),
				builtin("tipped_arrow", List.of("minecraft:potion", "minecraft:arrow", ""), CustomRecipe.TIPPED_ARROW, 1, 16),
				builtin("tipped_splash", List.of("minecraft:splash_potion", "minecraft:arrow", ""), CustomRecipe.TIPPED_ARROW, 1, 32),
				builtin("tipped_lingering", List.of("minecraft:lingering_potion", "minecraft:arrow", ""), CustomRecipe.TIPPED_ARROW, 1, 64));
	}

	private static Builtin builtin(String name, List<String> cells, String result, int count, int max) {
		CustomRecipe recipe = new CustomRecipe("", CustomRecipe.makeId(PREFIX.replace(':', '_') + name), false, cells, result, count,
				cells.get(0), "", Station.FLETCHING, 0, "", 1, max);
		return new Builtin(PREFIX + name, RULE, recipe, true);
	}

	/** Receitas ativas (do jogador e embutidas ligadas). */
	public static void set(List<CustomRecipe> list) {
		custom = List.copyOf(list);
	}

	// ------------------------------------------------------------------ itens e pocoes

	public static @Nullable Holder<Potion> potion(String id) {
		return BuiltInRegistries.POTION.listElements()
				.filter(h -> BuiltInRegistries.POTION.getKey(h.value()).toString().equals(id))
				.map(h -> (Holder<Potion>) h).findFirst().orElse(null);
	}

	private static @Nullable Item item(String itemId) {
		Identifier id = Identifier.tryParse(itemId);
		return id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
	}

	/** O item carrega uma pocao escolhida (pocoes e flecha com efeito)? */
	public static boolean bears(String itemId) {
		return itemId.equals(CustomRecipe.TIPPED_ARROW) || CustomRecipe.isPotionCell(itemId);
	}

	/**
	 * Pilha de um item com a pocao escolhida: pocao conhecida, "none" (sem efeito) ou "auto" (so o item padrao).
	 * {@code null} se o item nao existe. Serve para icones e para o resultado sem ingrediente de origem.
	 */
	public static @Nullable ItemStack stackOf(String itemId, String potionMode, int count) {
		Item item = item(itemId);
		if (item == null) {
			return null;
		}
		ItemStack stack = item.getDefaultInstance();
		stack.setCount(count);
		if (bears(itemId) && !potionMode.isEmpty() && !potionMode.equals(CustomRecipe.POTION_AUTO)) {
			if (potionMode.equals(CustomRecipe.POTION_NONE)) {
				plain(stack);
			} else {
				Holder<Potion> holder = Attrs.potionFor(potionMode);
				if (holder != null) {
					stack.set(DataComponents.POTION_CONTENTS, new PotionContents(holder));
				}
			}
		}
		return stack;
	}

	/** Sem efeito: a flecha fica sem pocao e a pocao vira agua. */
	private static void plain(ItemStack stack) {
		stack.set(DataComponents.POTION_CONTENTS, stack.is(Items.TIPPED_ARROW) ? PotionContents.EMPTY : new PotionContents(Potions.WATER));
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

	private static boolean fits(String cell, ItemStack stack) {
		return cell.isEmpty() ? stack.isEmpty() : matches(cell, stack);
	}

	public static boolean isPotion(ItemStack s) {
		return s.is(Items.POTION) || s.is(Items.SPLASH_POTION) || s.is(Items.LINGERING_POTION);
	}

	/** O quadrado aceita o item (com a pocao e os encantamentos exigidos pela receita)? */
	private static boolean fits(CustomRecipe r, int slot, ItemStack stack) {
		String cell = r.cells().get(slot);
		if (!fits(cell, stack)) {
			return false;
		}
		if (cell.isEmpty()) {
			return true;
		}
		if (!Attrs.enchantsMatch(r.enchantsAt(slot), stack)) {
			return false;
		}
		String mode = r.potionModeAt(slot);
		boolean potionCell = CustomRecipe.isPotionCell(cell);
		if (!potionCell && (mode.equals(CustomRecipe.POTION_AUTO) || !Attrs.takesEffect(cell))) {
			return true;
		}
		PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
		boolean effects = contents != null && contents.hasEffects();
		if (mode.equals(CustomRecipe.POTION_AUTO)) {
			// automatico: segue o resultado; resultado sem campo de pocao = sem efeito
			String res = bears(r.result()) ? r.potionModeAt(CustomRecipe.RESULT_SLOT) : CustomRecipe.POTION_NONE;
			if (res.equals(CustomRecipe.POTION_AUTO)) {
				return !r.result().equals(CustomRecipe.TIPPED_ARROW) || effects; // como no jogo: precisa ter efeito
			}
			mode = res;
		}
		if (mode.equals(CustomRecipe.POTION_NONE)) {
			return !effects;
		}
		return Attrs.potionMatches(mode, stack);
	}

	/** O item serve no quadrado {@code slot} (0 = topo, 1 = meio, 2 = baixo) de alguma receita? */
	public static boolean accepts(int slot, ItemStack s) {
		for (CustomRecipe r : custom) {
			if (matches(r.cells().get(slot), s)) {
				return true;
			}
		}
		return false;
	}

	// ------------------------------------------------------------------ busca

	/** Resultado, quanto cada quadrado gasta e o que volta a cada quadrado (frasco vazio no lugar da pocao). */
	public record Result(ItemStack out, int[] use, ItemStack[] left) {
	}

	public static @Nullable Result match(ItemStack top, ItemStack mid, ItemStack bot, HolderLookup.@Nullable Provider registries) {
		ItemStack[] in = {top, mid, bot};
		if (top.isEmpty() && mid.isEmpty() && bot.isEmpty()) {
			return null;
		}
		for (CustomRecipe r : custom) {
			if (fits(r, 0, top) && fits(r, 1, mid) && fits(r, 2, bot)) {
				Result result = build(r, in, registries);
				if (result != null) {
					return result;
				}
			}
		}
		return null;
	}

	private static @Nullable Result build(CustomRecipe r, ItemStack[] in, HolderLookup.@Nullable Provider registries) {
		ItemStack probe = stackOf(r.result(), "", 1);
		if (probe == null) {
			return null;
		}
		int n = Integer.MAX_VALUE;
		for (ItemStack s : in) {
			if (!s.isEmpty() && s.getMaxStackSize() > 1) {
				n = Math.min(n, s.getCount());
			}
		}
		n = Math.min(n == Integer.MAX_VALUE ? 1 : n, r.maxCount());
		int per = Math.max(1, r.count());
		n = Math.min(n, Math.max(1, probe.getMaxStackSize() / per));
		if (n < r.minCount()) {
			return null;
		}
		ItemStack out = crafted(r, in, per * n);
		if (out == null) {
			return null;
		}
		Attrs.applyEnchants(r.enchantsAt(CustomRecipe.RESULT_SLOT), out, registries);
		out.setCount(Math.min(per * n, out.getMaxStackSize()));
		int[] use = new int[3];
		ItemStack[] left = new ItemStack[3];
		for (int i = 0; i < 3; i++) {
			use[i] = in[i].isEmpty() ? 0 : in[i].getMaxStackSize() > 1 ? n : 1;
			left[i] = isPotion(in[i]) ? new ItemStack(Items.GLASS_BOTTLE) : ItemStack.EMPTY;
		}
		return new Result(out, use, left);
	}

	private static @Nullable ItemStack crafted(CustomRecipe r, ItemStack[] in, int count) {
		String mode = r.potionModeAt(CustomRecipe.RESULT_SLOT);
		if (!bears(r.result()) || !mode.equals(CustomRecipe.POTION_AUTO)) {
			return stackOf(r.result(), bears(r.result()) ? mode : "", count);
		}
		// automatico: a pocao do primeiro ingrediente que carrega uma; sem nenhum, sem efeito
		ItemStack out = stackOf(r.result(), CustomRecipe.POTION_NONE, count);
		if (out == null) {
			return null;
		}
		for (int i = 0; i < 3; i++) {
			if (!in[i].isEmpty() && CustomRecipe.isPotionCell(r.cells().get(i))) {
				PotionContents contents = in[i].get(DataComponents.POTION_CONTENTS);
				if (contents != null) {
					out.set(DataComponents.POTION_CONTENTS, contents);
				}
				break;
			}
		}
		return out;
	}
}
