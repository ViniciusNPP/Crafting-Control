package com.craftingscontrol.server;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;

import com.craftingscontrol.CraftingsControl;
import com.craftingscontrol.recipe.Presets;

/**
 * Receitas de stripped (tronco/madeira descascado): o machado nao some, so perde 1 de durabilidade
 * (respeitando Unbreaking e afins, e nao gasta nada no criativo). Usado pelos mixins de bancada e crafter.
 */
public final class AxeRemainder {
	private static final TagKey<Item> AXES = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("minecraft", "axes"));

	private AxeRemainder() {
	}

	public static boolean isStripRecipe(@Nullable RecipeHolder<?> holder) {
		if (holder == null) {
			return false;
		}
		Identifier id = holder.id().identifier();
		return CraftingsControl.MOD_ID.equals(id.getNamespace()) && id.getPath().startsWith(Presets.PATH_PREFIX + "strip_");
	}

	/** Troca, em {@code remaining}, o machado usado pelo mesmo machado com 1 de dano (ou nada, se quebrar). */
	public static void apply(NonNullList<ItemStack> remaining, CraftingInput input, ServerLevel level, @Nullable ServerPlayer player) {
		for (int i = 0; i < input.size() && i < remaining.size(); i++) {
			ItemStack used = input.getItem(i);
			if (used.isEmpty() || !used.is(AXES)) {
				continue;
			}
			ItemStack axe = used.copy();
			if (axe.isDamageableItem()) {
				axe.hurtAndBreak(1, level, player, item -> {
				});
			}
			remaining.set(i, axe);
		}
	}
}
