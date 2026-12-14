package com.craftingscontrol.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

import com.craftingscontrol.recipe.GrindstoneRecipes;

/**
 * Quadrado de resultado da pedra de amolar (classe anonima 4 do menu): ao pegar o resultado de uma receita do
 * mod, gasta so 1 unidade de cada ingrediente em vez de esvaziar os dois quadrados.
 */
@Pseudo
@Mixin(targets = "net.minecraft.world.inventory.GrindstoneMenu$4")
public abstract class GrindstoneResultSlotMixin {
	@WrapOperation(method = "onTake", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/Container;setItem(ILnet/minecraft/world/item/ItemStack;)V"))
	private void craftingscontrol$keepExtras(Container container, int slot, ItemStack stack, Operation<Void> original) {
		original.call(container, slot, GrindstoneRecipes.afterTake(container, slot, stack));
	}
}
