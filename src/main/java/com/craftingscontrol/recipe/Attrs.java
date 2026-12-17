package com.craftingscontrol.recipe;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/**
 * Efeitos e encantamentos exigidos ou dados por um quadrado de receita.
 *
 * <p>Tokens de efeito: {@code fx:<efeito>:<nivel>} (nivel 0 = I) ou {@code fx:<efeito>:*} (qualquer nivel);
 * o id de uma pocao do jogo (formato antigo) tambem vale. Tokens de encantamento: {@code ns:id:<nivel>} ou {@code ns:id:*}.
 */
public final class Attrs {
	public static final String FX = "fx:";
	public static final String ANY = "*";

	private Attrs() {
	}

	/** Um efeito base com nivel, representado por uma pocao do jogo que o carrega. */
	public record FxEntry(String token, String effect, int amp, Holder<Potion> potion, Component name) {
		public boolean general() {
			return amp < 0;
		}
	}

	private static @Nullable List<FxEntry> catalog;

	/** Efeitos base (uma linha "(general)" e uma por nivel, de cada efeito), na ordem do registro. */
	public static synchronized List<FxEntry> effects() {
		if (catalog != null) {
			return catalog;
		}
		Map<String, Map<Integer, FxEntry>> byEffect = new LinkedHashMap<>();
		Map<String, Integer> duration = new LinkedHashMap<>();
		BuiltInRegistries.POTION.listElements().forEach(h -> {
			List<MobEffectInstance> list = h.value().getEffects();
			if (list.size() != 1) {
				return;
			}
			MobEffectInstance e = list.get(0);
			String effect = effectId(e);
			int amp = e.getAmplifier();
			String key = effect + "|" + amp;
			Integer known = duration.get(key);
			if (known != null && known <= e.getDuration()) {
				return; // a versao mais curta (sem "long") representa o nivel
			}
			duration.put(key, e.getDuration());
			Component name = PotionContents.getPotionDescription(e.getEffect(), amp);
			byEffect.computeIfAbsent(effect, k -> new LinkedHashMap<>())
					.put(amp, new FxEntry(fxToken(effect, amp), effect, amp, (Holder<Potion>) h, name));
		});
		List<FxEntry> out = new ArrayList<>();
		for (Map<Integer, FxEntry> levels : byEffect.values()) {
			List<Integer> amps = new ArrayList<>(levels.keySet());
			amps.sort(Integer::compare);
			FxEntry first = levels.get(amps.get(0));
			Component base = Component.translatable(first.effect().isEmpty() ? "" : effectKey(first.effect()));
			out.add(new FxEntry(fxToken(first.effect(), -1), first.effect(), -1, first.potion(), Component.empty().append(base).append(" (general)")));
			for (int amp : amps) {
				out.add(levels.get(amp));
			}
		}
		catalog = List.copyOf(out);
		return catalog;
	}

	private static String effectKey(String id) {
		int colon = id.indexOf(':');
		return "effect." + id.substring(0, colon) + "." + id.substring(colon + 1);
	}

	public static String effectId(MobEffectInstance e) {
		Identifier id = BuiltInRegistries.MOB_EFFECT.getKey(e.getEffect().value());
		return id == null ? "" : id.toString();
	}

	public static String fxToken(String effect, int amp) {
		return FX + effect + ":" + (amp < 0 ? ANY : String.valueOf(amp));
	}

	public static boolean isFx(String token) {
		return token.startsWith(FX);
	}

	/** Linha do catalogo para o token {@code fx:}; {@code null} se desconhecido. */
	public static @Nullable FxEntry fxEntry(String token) {
		for (FxEntry e : effects()) {
			if (e.token().equals(token)) {
				return e;
			}
		}
		return null;
	}

	/** Efeitos que o item tem (pocao e efeitos proprios). */
	public static List<MobEffectInstance> effectsOf(ItemStack stack) {
		List<MobEffectInstance> list = new ArrayList<>();
		PotionContents c = stack.get(DataComponents.POTION_CONTENTS);
		if (c != null) {
			c.getAllEffects().forEach(list::add);
		}
		return list;
	}

	/** O item aceita um efeito de pocao (pocoes, flecha com efeito)? */
	public static boolean takesEffect(String itemId) {
		return CustomRecipe.isPotionCell(itemId) || itemId.equals(CustomRecipe.TIPPED_ARROW);
	}

	/** A pocao do item combina com o token (efeito e nivel, ou so o efeito; ou o id de uma pocao)? */
	public static boolean potionMatches(String token, ItemStack stack) {
		if (!isFx(token)) {
			PotionContents c = stack.get(DataComponents.POTION_CONTENTS);
			return c != null && c.potion().isPresent() && BuiltInRegistries.POTION.getKey(c.potion().get().value()) != null
					&& BuiltInRegistries.POTION.getKey(c.potion().get().value()).toString().equals(token);
		}
		int cut = token.lastIndexOf(':');
		String effect = token.substring(FX.length(), cut);
		String level = token.substring(cut + 1);
		for (MobEffectInstance e : effectsOf(stack)) {
			if (effectId(e).equals(effect) && (level.equals(ANY) || level.equals(String.valueOf(e.getAmplifier())))) {
				return true;
			}
		}
		return false;
	}

	/** Pocao do jogo que representa o token (o nivel I para "(general)"); {@code null} se nao ha. */
	public static @Nullable Holder<Potion> potionFor(String token) {
		if (!isFx(token)) {
			return findPotion(token);
		}
		FxEntry e = fxEntry(token);
		if (e == null) {
			return null;
		}
		if (e.general()) {
			for (FxEntry other : effects()) {
				if (other.effect().equals(e.effect()) && !other.general()) {
					return other.potion();
				}
			}
			return null;
		}
		return e.potion();
	}

	private static @Nullable Holder<Potion> findPotion(String id) {
		return BuiltInRegistries.POTION.listElements()
				.filter(h -> BuiltInRegistries.POTION.getKey(h.value()).toString().equals(id))
				.map(h -> (Holder<Potion>) h).findFirst().orElse(null);
	}

	/** Poe a pocao do token no item (sem efeito se o token nao existe). */
	public static void applyPotion(String token, ItemStack stack) {
		Holder<Potion> potion = potionFor(token);
		if (potion != null) {
			stack.set(DataComponents.POTION_CONTENTS, new PotionContents(potion));
		}
	}

	// ------------------------------------------------------------------ encantamentos

	public static String enchantId(Holder<Enchantment> h) {
		Optional<ResourceKey<Enchantment>> key = h.unwrapKey();
		return key.map(k -> k.identifier().toString()).orElse("");
	}

	public static String enchantToken(String id, int level) {
		return id + ":" + (level < 0 ? ANY : String.valueOf(level));
	}

	public static String enchantOfToken(String token) {
		return token.substring(0, token.lastIndexOf(':'));
	}

	/** Nivel pedido pelo token; {@code -1} para "(general)". */
	public static int levelOfToken(String token) {
		String level = token.substring(token.lastIndexOf(':') + 1);
		try {
			return level.equals(ANY) ? -1 : Integer.parseInt(level);
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** Encantamentos do item (tambem livro encantado) por id. */
	public static Map<String, Integer> enchantsOf(ItemStack stack) {
		Map<String, Integer> map = new LinkedHashMap<>();
		for (Object2IntMap.Entry<Holder<Enchantment>> e : EnchantmentHelper.getEnchantmentsForCrafting(stack).entrySet()) {
			map.put(enchantId(e.getKey()), e.getIntValue());
		}
		return map;
	}

	/** O item tem todos os encantamentos pedidos (no nivel exato, ou em qualquer nivel quando "(general)")? */
	public static boolean enchantsMatch(List<String> tokens, ItemStack stack) {
		if (tokens.isEmpty()) {
			return true;
		}
		Map<String, Integer> have = enchantsOf(stack);
		for (String t : tokens) {
			Integer level = have.get(enchantOfToken(t));
			int want = levelOfToken(t);
			if (level == null || want >= 0 && level != want) {
				return false;
			}
		}
		return true;
	}

	/** Poe os encantamentos pedidos no item ("(general)" vira nivel 1). */
	public static void applyEnchants(List<String> tokens, ItemStack stack, HolderLookup.@Nullable Provider registries) {
		if (tokens.isEmpty() || registries == null) {
			return;
		}
		HolderLookup<Enchantment> lookup = registries.lookupOrThrow(Registries.ENCHANTMENT);
		for (String t : tokens) {
			Identifier id = Identifier.tryParse(enchantOfToken(t));
			if (id == null) {
				continue;
			}
			int level = Math.max(1, levelOfToken(t));
			lookup.get(ResourceKey.create(Registries.ENCHANTMENT, id)).ifPresent(holder ->
					EnchantmentHelper.updateEnchantments(stack, m -> m.set(holder, level)));
		}
	}

	/** O item colocado no quadrado cumpre o efeito e os encantamentos que a receita exige dele (nada escolhido = qualquer)? */
	public static boolean ingredientOk(CustomRecipe r, int slot, ItemStack stack) {
		if (!enchantsMatch(r.enchantsAt(slot), stack)) {
			return false;
		}
		String mode = r.potionAt(slot);
		if (mode.isEmpty() || mode.equals(CustomRecipe.POTION_AUTO) || !takesEffect(r.cells().get(slot))) {
			return true;
		}
		if (mode.equals(CustomRecipe.POTION_NONE)) {
			return effectsOf(stack).isEmpty();
		}
		return potionMatches(mode, stack);
	}

	/** Poe no resultado o efeito e os encantamentos escolhidos na receita. */
	public static void applyResult(CustomRecipe r, ItemStack out, HolderLookup.@Nullable Provider registries) {
		String mode = r.potionAt(CustomRecipe.RESULT_SLOT);
		if (takesEffect(r.result()) && !mode.isEmpty() && !mode.equals(CustomRecipe.POTION_AUTO)) {
			if (mode.equals(CustomRecipe.POTION_NONE)) {
				out.set(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
			} else {
				applyPotion(mode, out);
			}
		}
		applyEnchants(r.enchantsAt(CustomRecipe.RESULT_SLOT), out, registries);
	}

	/** Separa a lista guardada ("a,b,c") em tokens. */
	public static List<String> split(String list) {
		List<String> out = new ArrayList<>();
		for (String part : list.split(",")) {
			if (!part.isBlank()) {
				out.add(part.trim());
			}
		}
		return out;
	}
}
