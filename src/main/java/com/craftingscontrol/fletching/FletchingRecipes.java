package com.craftingscontrol.fletching;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;

/** Receitas fixas da mesa de flecheiro: [topo] [meio] [baixo]. */
public final class FletchingRecipes {
	private FletchingRecipes() {
	}

	/** Resultado e o que cada quadrado gasta; topLeft e o que volta ao quadrado do topo (frasco). */
	public record Result(ItemStack out, int useTop, int useMid, int useBot, ItemStack topLeft) {
	}

	public static boolean isPotion(ItemStack s) {
		return s.is(Items.POTION) || s.is(Items.SPLASH_POTION) || s.is(Items.LINGERING_POTION);
	}

	public static boolean acceptsTop(ItemStack s) {
		return s.is(Items.FLINT) || s.is(Items.GLOWSTONE_DUST) || isPotion(s);
	}

	public static boolean acceptsMid(ItemStack s) {
		return s.is(Items.STICK) || s.is(Items.ARROW);
	}

	public static boolean acceptsBottom(ItemStack s) {
		return s.is(Items.FEATHER);
	}

	public static @Nullable Result match(ItemStack top, ItemStack mid, ItemStack bot) {
		if (top.isEmpty() || mid.isEmpty()) {
			return null;
		}
		if (top.is(Items.FLINT) && mid.is(Items.STICK) && bot.is(Items.FEATHER)) {
			return new Result(new ItemStack(Items.ARROW, 8), 1, 1, 1, ItemStack.EMPTY);
		}
		if (!bot.isEmpty() || !mid.is(Items.ARROW)) {
			return null;
		}
		if (top.is(Items.GLOWSTONE_DUST)) {
			return new Result(new ItemStack(Items.SPECTRAL_ARROW, 1), 1, 1, 0, ItemStack.EMPTY);
		}
		if (isPotion(top)) {
			PotionContents contents = top.get(DataComponents.POTION_CONTENTS);
			if (contents == null || !contents.hasEffects()) {
				return null;
			}
			int cap = top.is(Items.POTION) ? 16 : top.is(Items.SPLASH_POTION) ? 32 : 64;
			int n = Math.min(mid.getCount(), cap);
			ItemStack out = new ItemStack(Items.TIPPED_ARROW, n);
			out.set(DataComponents.POTION_CONTENTS, contents);
			return new Result(out, 1, n, 0, new ItemStack(Items.GLASS_BOTTLE));
		}
		return null;
	}
}
