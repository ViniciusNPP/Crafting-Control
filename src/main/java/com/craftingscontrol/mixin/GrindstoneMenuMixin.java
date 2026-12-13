package com.craftingscontrol.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;

import com.craftingscontrol.recipe.GrindstoneRecipes;

/** Pedra de amolar: se uma receita do mod combina com os dois quadrados, ela vale no lugar de reparar/desencantar. */
@Mixin(GrindstoneMenu.class)
public abstract class GrindstoneMenuMixin {
	@Inject(method = "computeResult", at = @At("HEAD"), cancellable = true, require = 0)
	private void craftingscontrol$recipe(ItemStack input, ItemStack additional, CallbackInfoReturnable<ItemStack> cir) {
		ItemStack custom = GrindstoneRecipes.find(input, additional);
		if (custom != null) {
			cir.setReturnValue(custom);
		}
	}
}
