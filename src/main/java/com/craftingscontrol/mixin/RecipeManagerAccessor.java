package com.craftingscontrol.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeMap;

/**
 * Da acesso ao mapa de receitas carregado, para podermos troca-lo em tempo de execucao
 * (sem rodar /reload).
 */
@Mixin(RecipeManager.class)
public interface RecipeManagerAccessor {
	@Accessor("recipes")
	RecipeMap craftingscontrol$getRecipes();

	@Mutable
	@Accessor("recipes")
	void craftingscontrol$setRecipes(RecipeMap recipes);

	/** Mesmo metodo que o jogo usa ao (re)carregar receitas: troca o mapa e refaz os dados do livro de receitas. */
	@Invoker("apply")
	void craftingscontrol$apply(RecipeMap recipes, ResourceManager resourceManager, ProfilerFiller profiler);
}
