package com.craftingscontrol.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.CrafterBlock;

import com.craftingscontrol.server.AxeRemainder;

/** Crafter: o machado das receitas de stripped sai (com 1 de dano) junto com o resultado, como na bancada. */
@Mixin(CrafterBlock.class)
public abstract class CrafterBlockMixin {
	@ModifyExpressionValue(method = "dispenseFrom", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/item/crafting/CraftingRecipe;getRemainingItems(Lnet/minecraft/world/item/crafting/CraftingInput;)Lnet/minecraft/core/NonNullList;"))
	private NonNullList<ItemStack> craftingscontrol$damageAxe(NonNullList<ItemStack> remaining,
			@Local(argsOnly = true) ServerLevel level, @Local CraftingInput input, @Local RecipeHolder<CraftingRecipe> picked) {
		if (AxeRemainder.isStripRecipe(picked)) {
			AxeRemainder.apply(remaining, input, level, null);
		}
		return remaining;
	}
}
