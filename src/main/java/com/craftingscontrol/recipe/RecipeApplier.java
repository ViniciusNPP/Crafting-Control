package com.craftingscontrol.recipe;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.RegistryAccess;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;

import com.craftingscontrol.CraftingsControl;
import com.craftingscontrol.mixin.RecipeManagerAccessor;

/**
 * Aplica as receitas do mod no servidor em execucao, sem {@code /reload}.
 *
 * <p>Em vez de reler todos os datapacks, so trocamos o {@link RecipeMap} do gerenciador de receitas
 * por um novo contendo as receitas do jogo + as nossas, e reenviamos o que os jogadores precisam.
 */
public final class RecipeApplier {
	private RecipeApplier() {
	}

	/**
	 * @param sync se {@code true}, reenvia tags/receitas aos jogadores conectados
	 * @return quantidade de receitas do mod ativas depois da aplicacao
	 */
	public static int apply(MinecraftServer server, boolean sync) {
		try {
			return applyUnsafe(server, sync);
		} catch (RuntimeException | LinkageError e) {
			// Nunca deixar uma falha aqui derrubar o servidor ou a entrada de jogadores.
			CraftingsControl.LOGGER.error("Nao foi possivel aplicar as receitas do Craftings control", e);
			return 0;
		}
	}

	private static int applyUnsafe(MinecraftServer server, boolean sync) {
		RegistryAccess registries = server.registryAccess();
		List<RecipeHolder<?>> mine = new ArrayList<>();
		for (CustomRecipe recipe : RecipeStore.load()) {
			RecipeBuilder.Built built = RecipeBuilder.build(registries, recipe);
			if (built.ok()) {
				mine.add(built.holder());
			} else {
				CraftingsControl.LOGGER.warn("Receita '{}' ignorada: {}", recipe.name(), built.error());
			}
		}

		RecipeManagerAccessor manager = (RecipeManagerAccessor) (Object) server.overworld().recipeAccess();
		RecipeMap old = manager.craftingscontrol$getRecipes();
		List<RecipeHolder<?>> all = new ArrayList<>();
		boolean hadOurs = false;
		for (RecipeHolder<?> holder : old.values()) {
			if (CraftingsControl.MOD_ID.equals(holder.id().identifier().getNamespace())) {
				hadOurs = true;
			} else {
				all.add(holder);
			}
		}

		// Sem receitas do mod (antes e agora): nao encosta em nada do jogo.
		if (mine.isEmpty() && !hadOurs) {
			return 0;
		}

		all.addAll(mine);
		manager.craftingscontrol$setRecipes(RecipeMap.create(all));

		if (sync) {
			server.getPlayerList().reloadResources();
		}
		return mine.size();
	}
}
