package com.craftingscontrol.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.NonNullList;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import com.craftingscontrol.recipe.RecipeScaling;
import com.craftingscontrol.server.AxeRemainder;

/** Bancada de trabalho / inventario: o machado das receitas de stripped volta com 1 de dano. */
@Mixin(ResultSlot.class)
public abstract class ResultSlotMixin {
	@Shadow
	@Final
	private Player player;

	@Shadow
	@Final
	private CraftingContainer craftSlots;

	/** Receita escalada (Min./Max.): descobre quantos crafts serao gastos nesta retirada. */
	@Inject(method = "onTake", at = @At("HEAD"))
	private void craftingscontrol$beginTake(Player taker, ItemStack carried, CallbackInfo ci) {
		int n = 1;
		if (taker.level() instanceof ServerLevel serverLevel) {
			CraftingInput input = this.craftSlots.asPositionedCraftInput().input();
			Optional<RecipeHolder<CraftingRecipe>> recipe = serverLevel.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, serverLevel);
			if (recipe.isPresent() && RecipeScaling.isScaled(recipe.get().value())) {
				List<ItemStack> items = new ArrayList<>();
				for (int i = 0; i < input.size(); i++) {
					items.add(input.getItem(i));
				}
				n = Math.max(1, RecipeScaling.crafts(recipe.get().value(), items, recipe.get().value().assemble(input)));
			}
		}
		RecipeScaling.TAKE.set(n);
	}

	/** O unico "1" de onTake e a quantidade tirada de cada quadrado do grid. */
	@ModifyConstant(method = "onTake", constant = @Constant(intValue = 1))
	private int craftingscontrol$amount(int one) {
		return RecipeScaling.TAKE.get();
	}

	@Inject(method = "onTake", at = @At("RETURN"))
	private void craftingscontrol$endTake(Player taker, ItemStack carried, CallbackInfo ci) {
		RecipeScaling.TAKE.set(1);
	}

	@Inject(method = "getRemainingItems", at = @At("RETURN"))
	private void craftingscontrol$damageAxe(CraftingInput input, Level level, CallbackInfoReturnable<NonNullList<ItemStack>> cir) {
		if (level instanceof ServerLevel serverLevel
				&& serverLevel.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, serverLevel)
						.filter(AxeRemainder::isStripRecipe).isPresent()) {
			AxeRemainder.apply(cir.getReturnValue(), input, serverLevel, this.player instanceof ServerPlayer sp ? sp : null);
		}
	}
}
