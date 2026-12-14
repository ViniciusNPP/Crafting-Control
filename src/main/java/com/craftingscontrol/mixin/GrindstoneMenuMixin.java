package com.craftingscontrol.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;

import com.craftingscontrol.recipe.GrindstoneRecipes;

/** Pedra de amolar: se uma receita do mod combina com os dois quadrados, ela vale no lugar de reparar/desencantar. */
@Mixin(GrindstoneMenu.class)
public abstract class GrindstoneMenuMixin {
	@Shadow
	@Final
	private ContainerLevelAccess access;

	@Inject(method = "computeResult", at = @At("HEAD"), cancellable = true, require = 0)
	private void craftingscontrol$recipe(ItemStack input, ItemStack additional, CallbackInfoReturnable<ItemStack> cir) {
		if (GrindstoneRecipes.isEmpty()) {
			return;
		}
		// o registro de encantamentos so existe no lado com mundo (no cliente a lista segue a ordem do item)
		HolderLookup.Provider[] registries = new HolderLookup.Provider[1];
		this.access.execute((level, pos) -> registries[0] = level.registryAccess());
		GrindstoneRecipes.Match match = GrindstoneRecipes.compute(input, additional, registries[0]);
		if (match != null) {
			cir.setReturnValue(match.result());
		}
	}
}
