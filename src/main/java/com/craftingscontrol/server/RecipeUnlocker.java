package com.craftingscontrol.server;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import com.craftingscontrol.CraftingsControl;
import com.craftingscontrol.recipe.RecipeApplier;

/**
 * Coloca as receitas do mod no livro de receitas: quando o jogador tem no inventario o
 * "item principal" da receita, ela e desbloqueada (como as receitas vanilla).
 */
public final class RecipeUnlocker {
	private RecipeUnlocker() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 != 0) {
				return;
			}
			List<RecipeApplier.Active> active = RecipeApplier.active();
			if (active.isEmpty()) {
				return;
			}
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				unlockFor(player, active);
			}
		});
	}

	private static void unlockFor(ServerPlayer player, List<RecipeApplier.Active> active) {
		List<ItemStack> stacks = new ArrayList<>();
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (!stack.isEmpty()) {
				stacks.add(stack);
			}
		}
		if (stacks.isEmpty()) {
			return;
		}
		List<RecipeHolder<?>> toAward = new ArrayList<>();
		for (RecipeApplier.Active a : active) {
			if (matches(stacks, a.unlock())) {
				toAward.add(a.holder());
			}
		}
		if (!toAward.isEmpty()) {
			int added = player.awardRecipes(toAward);
			if (added > 0) {
				CraftingsControl.LOGGER.info("{} desbloqueou {} receita(s) do Craftings control", player.getName().getString(), added);
			}
		}
	}

	private static boolean matches(List<ItemStack> stacks, String unlock) {
		if (unlock.isEmpty()) {
			return false;
		}
		if (unlock.indexOf(',') >= 0) {
			for (String part : unlock.split(",")) {
				if (matches(stacks, part.trim())) {
					return true;
				}
			}
			return false;
		}
		if (unlock.startsWith("#")) {
			Identifier tagId = Identifier.tryParse(unlock.substring(1));
			if (tagId == null) {
				return false;
			}
			TagKey<Item> tag = TagKey.create(Registries.ITEM, tagId);
			for (ItemStack stack : stacks) {
				if (stack.is(tag)) {
					return true;
				}
			}
			return false;
		}
		for (ItemStack stack : stacks) {
			if (BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(unlock)) {
				return true;
			}
		}
		return false;
	}
}
