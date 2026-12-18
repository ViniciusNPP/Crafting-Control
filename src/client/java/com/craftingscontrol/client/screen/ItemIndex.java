package com.craftingscontrol.client.screen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Indice de busca com todos os itens do jogo (inclusive de mods) e, dentro de um mundo, as tags de itens. */
public final class ItemIndex {
	private final List<SearchEntry> items = new ArrayList<>();
	private final List<SearchEntry> tags = new ArrayList<>();
	private final Map<String, SearchEntry> byId = new HashMap<>();

	public static ItemIndex build(Minecraft mc) {
		ItemIndex index = new ItemIndex();

		for (Item item : BuiltInRegistries.ITEM) {
			if (item == Items.AIR) {
				continue;
			}
			ItemStack stack = item.getDefaultInstance();
			if (item == Items.TIPPED_ARROW) {
				stack.remove(DataComponents.POTION_CONTENTS); // na busca, a flecha com efeito vem sem efeito
			}
			String id = BuiltInRegistries.ITEM.getKey(item).toString();
			String name = stack.getHoverName().getString();
			SearchEntry e = new SearchEntry(id, false, stack, name, (name + " " + id).toLowerCase(Locale.ROOT), 1);
			index.items.add(e);
			index.byId.put(id, e);
		}
		index.items.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));

		// Dentro de um mundo: tags reais (inclui as de datapacks). Fora: le as tags dos arquivos do jogo/mods.
		if (mc.level != null) {
			try {
				Registry<Item> registry = mc.level.registryAccess().lookupOrThrow(Registries.ITEM);
				registry.listTags().forEach(named -> addTag(index, named));
			} catch (RuntimeException ignored) {
				// cai no leitor de arquivos abaixo
			}
		}
		if (index.tags.isEmpty()) {
			TagScanner.scan().forEach((tag, ids) -> index.addScannedTag(tag, ids));
		}
		index.tags.sort((a, b) -> a.id().compareToIgnoreCase(b.id()));
		return index;
	}

	private static void addTag(ItemIndex index, HolderSet.Named<Item> named) {
		Optional<Holder<Item>> first = named.stream().findFirst();
		if (first.isEmpty()) {
			return;
		}
		Identifier tagId = named.key().location();
		String id = "#" + tagId;
		SearchEntry e = new SearchEntry(id, true, first.get().value().getDefaultInstance(), id, id.toLowerCase(Locale.ROOT), named.size());
		index.tags.add(e);
		index.byId.put(id, e);
	}

	private void addScannedTag(String tag, List<String> itemIds) {
		SearchEntry first = null;
		for (String itemId : itemIds) {
			first = byId.get(itemId);
			if (first != null) {
				break;
			}
		}
		if (first == null) {
			return;
		}
		String id = "#" + tag;
		SearchEntry e = new SearchEntry(id, true, first.icon(), id, id.toLowerCase(Locale.ROOT), itemIds.size());
		tags.add(e);
		byId.put(id, e);
	}

	/** Filtra por nome/id. Comecar com '#' mostra so tags. Varias palavras = todas precisam combinar. */
	public List<SearchEntry> search(String query) {
		String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		List<SearchEntry> out = new ArrayList<>();
		if (q.startsWith("#")) {
			String[] words = q.substring(1).trim().split("\\s+");
			for (SearchEntry e : tags) {
				if (matches(e, words)) {
					out.add(e);
				}
			}
			return out;
		}
		String[] words = q.isEmpty() ? new String[0] : q.split("\\s+");
		for (SearchEntry e : items) {
			if (matches(e, words)) {
				out.add(e);
			}
		}
		for (SearchEntry e : tags) {
			if (matches(e, words)) {
				out.add(e);
			}
		}
		return out;
	}

	private static boolean matches(SearchEntry e, String[] words) {
		for (String w : words) {
			if (!w.isEmpty() && !e.key().contains(w)) {
				return false;
			}
		}
		return true;
	}

	/** Icone para um id de celula ("minecraft:stone" ou "#minecraft:planks"). */
	public ItemStack iconFor(String id) {
		SearchEntry e = byId.get(id);
		if (e != null) {
			return e.icon();
		}
		return new ItemStack(Items.BARRIER);
	}

	public @org.jspecify.annotations.Nullable SearchEntry entryFor(String id) {
		return byId.get(id);
	}

	public String labelFor(String id) {
		SearchEntry e = byId.get(id);
		return e != null ? e.label() : id;
	}
}
