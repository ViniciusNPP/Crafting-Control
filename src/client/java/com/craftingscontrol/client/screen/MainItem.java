package com.craftingscontrol.client.screen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

/**
 * Escolhe o "item principal" de uma receita (o que a desbloqueia no livro de receitas), quando o
 * jogador nao escolheu um manualmente. Ordem de prioridade:
 * <ol>
 *   <li>Quantidade: o item que mais aparece na grade (se todos aparecem igual, vai para a raridade);</li>
 *   <li>Raridade: o item da segunda raridade mais alta (se so existe uma raridade, ou houver mais de
 *       um item nela, vai para a categoria);</li>
 *   <li>Categoria: Ferramentas e Combate &gt; Ovos &gt; Ingredientes &gt; Redstone &gt; Funcionais &gt;
 *       Comidas &gt; Naturais/Coloridos/Construcao.</li>
 * </ol>
 */
public final class MainItem {
	private MainItem() {
	}

	/** @return o id ("ns:item" ou "#ns:tag") escolhido, ou "" se a grade estiver vazia */
	public static String pick(ItemIndex index, List<String> cells) {
		Map<String, Integer> counts = new LinkedHashMap<>();
		for (String c : cells) {
			if (c != null && !c.isEmpty()) {
				counts.merge(c, 1, Integer::sum);
			}
		}
		if (counts.isEmpty()) {
			return "";
		}
		List<String> candidates = new ArrayList<>(counts.keySet());
		if (candidates.size() == 1) {
			return candidates.get(0);
		}

		// 2. Quantidade
		int max = 0;
		int min = Integer.MAX_VALUE;
		for (int n : counts.values()) {
			max = Math.max(max, n);
			min = Math.min(min, n);
		}
		if (max != min) {
			List<String> top = new ArrayList<>();
			for (Map.Entry<String, Integer> e : counts.entrySet()) {
				if (e.getValue() == max) {
					top.add(e.getKey());
				}
			}
			if (top.size() == 1) {
				return top.get(0);
			}
			candidates = top;
		}

		// 3. Raridade (0 = comum, 1 = incomum, 2 = rara, 3 = epica)
		Map<String, Integer> rarity = new HashMap<>();
		TreeSet<Integer> levels = new TreeSet<>();
		for (String c : candidates) {
			int r = rarityOf(index.iconFor(c));
			rarity.put(c, r);
			levels.add(r);
		}
		if (levels.size() >= 2) {
			Integer rarest = levels.last();
			Integer second = levels.lower(rarest);
			List<String> inSecond = new ArrayList<>();
			for (String c : candidates) {
				if (rarity.get(c).equals(second)) {
					inSecond.add(c);
				}
			}
			if (inSecond.size() == 1) {
				return inSecond.get(0);
			}
			candidates = inSecond;
		}

		// 4. Categoria
		Map<String, Integer> ranks = categoryRanks();
		String best = candidates.get(0);
		int bestRank = Integer.MAX_VALUE;
		for (String c : candidates) {
			String id = BuiltInRegistries.ITEM.getKey(index.iconFor(c).getItem()).toString();
			int r = ranks.getOrDefault(id, 99);
			if (r < bestRank) {
				bestRank = r;
				best = c;
			}
		}
		return best;
	}

	private static int rarityOf(ItemStack stack) {
		try {
			return stack.getRarity().ordinal();
		} catch (RuntimeException e) {
			return 0;
		}
	}

	private static int tabRank(String path) {
		return switch (path) {
			case "tools_and_utilities", "combat" -> 0;
			case "spawn_eggs" -> 1;
			case "ingredients" -> 2;
			case "redstone_blocks" -> 3;
			case "functional_blocks" -> 4;
			case "food_and_drinks" -> 5;
			case "natural_blocks", "colored_blocks", "building_blocks" -> 6;
			default -> 99;
		};
	}

	/** Item id -> melhor (menor) prioridade entre as abas do modo criativo em que ele aparece. */
	private static Map<String, Integer> categoryRanks() {
		Map<String, Integer> ranks = new HashMap<>();
		try {
			for (CreativeModeTab tab : BuiltInRegistries.CREATIVE_MODE_TAB) {
				var key = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
				if (key == null) {
					continue;
				}
				int rank = tabRank(key.getPath());
				if (rank >= 99) {
					continue;
				}
				for (ItemStack stack : tab.getDisplayItems()) {
					ranks.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), rank, Math::min);
				}
			}
		} catch (RuntimeException ignored) {
			// abas ainda nao montadas: sem categoria, vale a ordem da grade
		}
		return ranks;
	}
}
