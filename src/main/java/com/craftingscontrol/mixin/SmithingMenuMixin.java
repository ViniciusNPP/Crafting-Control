package com.craftingscontrol.mixin;

import java.util.List;
import java.util.Optional;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.Level;

import com.craftingscontrol.recipe.RecipeScaling;

/** Smithing table: aplica o Min./Max. de crafts ao resultado e ao gasto dos ingredientes. */
@Mixin(SmithingMenu.class)
public abstract class SmithingMenuMixin {
	@Shadow
	@Final
	private Level level;

	/** Crafts desta mesa agora: 1 se a receita nao escala, 0 se esta abaixo do minimo. {@code -1} = sem receita escalada. */
	private int craftingscontrol$crafts(ItemStack[] items, ItemStack[] assembledOut) {
		if (!(this.level instanceof ServerLevel serverLevel)) {
			return -1;
		}
		SmithingRecipeInput input = new SmithingRecipeInput(items[0], items[1], items[2]);
		Optional<RecipeHolder<SmithingRecipe>> recipe = serverLevel.recipeAccess().getRecipeFor(RecipeType.SMITHING, input, serverLevel);
		if (recipe.isEmpty() || !RecipeScaling.isScaled(recipe.get().value())) {
			return -1;
		}
		assembledOut[0] = recipe.get().value().assemble(input);
		return RecipeScaling.crafts(recipe.get().value(), List.of(items), assembledOut[0]);
	}

	private ItemStack[] craftingscontrol$items() {
		SmithingMenu self = (SmithingMenu) (Object) this;
		return new ItemStack[] {self.getSlot(0).getItem(), self.getSlot(1).getItem(), self.getSlot(2).getItem()};
	}

	/** Opcional: ajusta a quantidade do resultado mostrado. */
	@Inject(method = "createResult", at = @At("TAIL"), require = 0)
	private void craftingscontrol$scaleResult(CallbackInfo ci) {
		SmithingMenu self = (SmithingMenu) (Object) this;
		ItemStack[] assembled = new ItemStack[1];
		int n = craftingscontrol$crafts(craftingscontrol$items(), assembled);
		if (n < 0) {
			return;
		}
		ItemStack shown = self.getSlot(SmithingMenu.RESULT_SLOT).getItem();
		if (n == 0) {
			self.getSlot(SmithingMenu.RESULT_SLOT).set(ItemStack.EMPTY);
		} else if (n > 1 && !shown.isEmpty()) {
			shown.setCount(Math.min(shown.getCount() * n, shown.getMaxStackSize()));
		}
	}

	@Inject(method = "onTake", at = @At("HEAD"))
	private void craftingscontrol$beginTake(Player player, ItemStack carried, CallbackInfo ci) {
		int n = craftingscontrol$crafts(craftingscontrol$items(), new ItemStack[1]);
		RecipeScaling.TAKE.set(Math.max(1, n));
	}

	@Inject(method = "onTake", at = @At("RETURN"))
	private void craftingscontrol$endTake(Player player, ItemStack carried, CallbackInfo ci) {
		RecipeScaling.TAKE.set(1);
	}

	/** Cada quadrado perde N (os que nao empilham, so o que tem). */
	@WrapOperation(method = "shrinkStackInSlot", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;shrink(I)V"))
	private void craftingscontrol$shrink(ItemStack stack, int amount, Operation<Void> original) {
		original.call(stack, Math.min(RecipeScaling.TAKE.get(), stack.getCount()));
	}
}
