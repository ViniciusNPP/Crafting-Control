package com.craftingscontrol.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import com.craftingscontrol.server.AxeRemainder;

/** Bancada de trabalho / inventario: o machado das receitas de stripped volta com 1 de dano. */
@Mixin(ResultSlot.class)
public abstract class ResultSlotMixin {
	@Shadow
	@Final
	private Player player;

	@Inject(method = "getRemainingItems", at = @At("RETURN"))
	private void craftingscontrol$damageAxe(CraftingInput input, Level level, CallbackInfoReturnable<NonNullList<ItemStack>> cir) {
		if (level instanceof ServerLevel serverLevel
				&& serverLevel.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, serverLevel)
						.filter(AxeRemainder::isStripRecipe).isPresent()) {
			AxeRemainder.apply(cir.getReturnValue(), input, serverLevel, this.player instanceof ServerPlayer sp ? sp : null);
		}
	}
}
