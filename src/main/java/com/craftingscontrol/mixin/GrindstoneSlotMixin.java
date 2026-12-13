package com.craftingscontrol.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.item.ItemStack;

import com.craftingscontrol.recipe.GrindstoneRecipes;

/**
 * Os dois quadrados de entrada da pedra de amolar (classes anonimas 2 e 3 do menu) so aceitam itens com
 * durabilidade ou encantados; aqui tambem aceitam os ingredientes das receitas do mod.
 */
@Pseudo
@Mixin(targets = {"net.minecraft.world.inventory.GrindstoneMenu$2", "net.minecraft.world.inventory.GrindstoneMenu$3"})
public abstract class GrindstoneSlotMixin {
	@Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true, require = 0)
	private void craftingscontrol$ingredient(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
		if (GrindstoneRecipes.accepts(stack)) {
			cir.setReturnValue(true);
		}
	}
}
