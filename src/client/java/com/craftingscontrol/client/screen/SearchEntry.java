package com.craftingscontrol.client.screen;

import net.minecraft.world.item.ItemStack;

/** Um item ou uma tag que aparece na lista de busca. */
public record SearchEntry(String id, boolean tag, ItemStack icon, String name, String key, int size) {
	/** Texto mostrado na lista/tabela. */
	public String label() {
		return tag ? id : name;
	}
}
