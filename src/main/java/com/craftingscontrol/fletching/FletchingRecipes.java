package com.craftingscontrol.fletching;

import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.Holder;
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

import com.craftingscontrol.recipe.CustomRecipe;
import com.craftingscontrol.recipe.Station;

/**
 * Receitas da mesa de flecheiro: [topo] [meio] [baixo]. As do jogador e as embutidas simples (flecha e espectral)
 * sao {@link CustomRecipe} (editaveis); as tres de flecha com efeito dependem da pocao e da quantidade e ficam no codigo.
 */
public final class FletchingRecipes {
	public static final String RULE = "fletching";
	private static final String PREFIX = "craftings_control:preset/fletching/";
	public static final String ARROW_ID = PREFIX + "arrow";
	public static final String SPECTRAL_ID = PREFIX + "spectral_arrow";
	/** Ids das tres receitas de flecha com efeito (pocao normal, splash, lingering). */
	public static final List<String> TIPPED_IDS = List.of(PREFIX + "tipped_arrow", PREFIX + "tipped_splash", PREFIX + "tipped_lingering");
	private static final int[] TIPPED_CAPS = {16, 32, 64};
	public static final String DEFAULT_POTION = "minecraft:poison";

	private static volatile List<CustomRecipe> custom = List.of();
	private static volatile boolean[] tippedOn = {true, true, true};

	private FletchingRecipes() {
	}

	/** Receita embutida que existe so no codigo; {@code editable} = pode ser aberta no editor. */
	public record Builtin(String origin, String rule, CustomRecipe recipe, boolean editable) {
	}

	public static List<Builtin> builtins() {
		return List.of(
				new Builtin(ARROW_ID, RULE, make("arrow", List.of("minecraft:flint", "minecraft:stick", "minecraft:feather"),
						"minecraft:arrow", 8, ""), true),
				new Builtin(SPECTRAL_ID, RULE, make("spectral_arrow", List.of("minecraft:glowstone_dust", "minecraft:arrow", ""),
						"minecraft:spectral_arrow", 1, ""), true),
				new Builtin(TIPPED_IDS.get(0), RULE, make("tipped_arrow", List.of("minecraft:potion", "minecraft:arrow", ""),
						CustomRecipe.TIPPED_ARROW, 16, DEFAULT_POTION), false),
				new Builtin(TIPPED_IDS.get(1), RULE, make("tipped_splash", List.of("minecraft:splash_potion", "minecraft:arrow", ""),
						CustomRecipe.TIPPED_ARROW, 32, DEFAULT_POTION), false),
				new Builtin(TIPPED_IDS.get(2), RULE, make("tipped_lingering", List.of("minecraft:lingering_potion", "minecraft:arrow", ""),
						CustomRecipe.TIPPED_ARROW, 64, DEFAULT_POTION), false));
	}

	private static CustomRecipe make(String name, List<String> cells, String result, int count, String extra) {
		return new CustomRecipe("", CustomRecipe.makeId(PREFIX.replace(':', '_') + name), false, cells, result, count,
				cells.get(0), "", Station.FLETCHING, 0, extra);
	}

	/** Receitas ativas do jogador e das embutidas editaveis, e quais das tres de flecha com efeito estao ligadas. */
	public static void set(List<CustomRecipe> list, boolean[] tipped) {
		custom = List.copyOf(list);
		tippedOn = tipped.clone();
	}

	// ------------------------------------------------------------------ itens

	public static @Nullable Holder<Potion> potion(String id) {
		return BuiltInRegistries.POTION.listElements()
				.filter(h -> BuiltInRegistries.POTION.getKey(h.value()).toString().equals(id))
				.map(h -> (Holder<Potion>) h).findFirst().orElse(null);
	}

	public static ItemStack tipped(String potionId, int count) {
		ItemStack stack = new ItemStack(Items.TIPPED_ARROW, count);
		Holder<Potion> holder = potion(potionId.isEmpty() ? DEFAULT_POTION : potionId);
		if (holder != null) {
			stack.set(DataComponents.POTION_CONTENTS, new PotionContents(holder));
		}
		return stack;
	}

	/** Pilha de um item com a pocao escolhida (pocoes e flecha com efeito); {@code null} se o item nao existe. */
	public static @Nullable ItemStack stackOf(String itemId, String potionId, int count) {
		Identifier id = Identifier.tryParse(itemId);
		Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
		if (item == null) {
			return null;
		}
		ItemStack stack = new ItemStack(item, count);
		if (CustomRecipe.isPotionCell(itemId) || itemId.equals(CustomRecipe.TIPPED_ARROW)) {
			Holder<Potion> holder = potion(potionId.isEmpty() ? DEFAULT_POTION : potionId);
			if (holder != null) {
				stack.set(DataComponents.POTION_CONTENTS, new PotionContents(holder));
			}
		}
		return stack;
	}

	/** O quadrado {@code slot} da receita aceita o item (e a pocao escolhida, se houver)? */
	private static boolean fits(CustomRecipe r, int slot, ItemStack stack) {
		String cell = r.cells().get(slot);
		if (!fits(cell, stack)) {
			return false;
		}
		String potion = r.potionAt(slot);
		if (cell.isEmpty() || potion.isEmpty() || !CustomRecipe.isPotionCell(cell)) {
			return true;
		}
		Holder<Potion> holder = potion(potion);
		PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
		return holder != null && contents != null && contents.is(holder);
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

	// ------------------------------------------------------------------ aceitacao dos quadrados

	public static boolean isPotion(ItemStack s) {
		return s.is(Items.POTION) || s.is(Items.SPLASH_POTION) || s.is(Items.LINGERING_POTION);
	}

	/** O item serve no quadrado {@code slot} (0 = topo, 1 = meio, 2 = baixo) de alguma receita? */
	public static boolean accepts(int slot, ItemStack s) {
		boolean builtin = switch (slot) {
			case 0 -> s.is(Items.FLINT) || s.is(Items.GLOWSTONE_DUST) || isPotion(s);
			case 1 -> s.is(Items.STICK) || s.is(Items.ARROW);
			default -> s.is(Items.FEATHER);
		};
		if (builtin) {
			return true;
		}
		for (CustomRecipe r : custom) {
			if (matches(r.cells().get(slot), s)) {
				return true;
			}
		}
		return false;
	}

	// ------------------------------------------------------------------ busca

	/** Resultado e o que cada quadrado gasta; topLeft e o que volta ao quadrado do topo (frasco). */
	public record Result(ItemStack out, int useTop, int useMid, int useBot, ItemStack topLeft) {
	}

	public static @Nullable Result match(ItemStack top, ItemStack mid, ItemStack bot) {
		if (top.isEmpty() && mid.isEmpty() && bot.isEmpty()) {
			return null;
		}
		for (CustomRecipe r : custom) {
			if (fits(r, 0, top) && fits(r, 1, mid) && fits(r, 2, bot)) {
				ItemStack out = stackOf(r.result(), r.potionAt(CustomRecipe.RESULT_SLOT), r.count());
				if (out == null) {
					continue;
				}
				out.setCount(Math.min(r.count(), out.getMaxStackSize()));
				return new Result(out, top.isEmpty() ? 0 : 1, mid.isEmpty() ? 0 : 1, bot.isEmpty() ? 0 : 1, ItemStack.EMPTY);
			}
		}
		if (top.isEmpty() || mid.isEmpty() || !bot.isEmpty() || !mid.is(Items.ARROW) || !isPotion(top)) {
			return null;
		}
		int kind = top.is(Items.POTION) ? 0 : top.is(Items.SPLASH_POTION) ? 1 : 2;
		PotionContents contents = top.get(DataComponents.POTION_CONTENTS);
		if (!tippedOn[kind] || contents == null || !contents.hasEffects()) {
			return null;
		}
		int n = Math.min(mid.getCount(), TIPPED_CAPS[kind]);
		ItemStack out = new ItemStack(Items.TIPPED_ARROW, n);
		out.set(DataComponents.POTION_CONTENTS, contents);
		return new Result(out, 1, n, 0, new ItemStack(Items.GLASS_BOTTLE));
	}
}
