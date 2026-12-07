package com.craftingscontrol.recipe;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.RegistryAccess;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;

import com.craftingscontrol.CraftingsControl;
import com.craftingscontrol.mixin.RecipeManagerAccessor;

/**
 * Aplica as receitas do mod no servidor em execucao, sem {@code /reload}.
 *
 * <p>Guarda uma copia "pristine" (sem nada nosso) das receitas do jogo. A cada aplicacao o mapa e
 * remontado a partir dela: receitas originais, menos as substituidas por nos, mais as nossas.
 * Apagar uma receita que substituia uma vanilla devolve a original automaticamente.
 */
public final class RecipeApplier {
	/** Receita ativa do mod e o item/tag que a desbloqueia no livro de receitas. */
	public record Active(RecipeHolder<?> holder, String unlock) {
	}

	private static volatile List<RecipeHolder<?>> pristine = List.of();
	private static volatile List<Active> active = List.of();

	private RecipeApplier() {
	}

	public static List<RecipeHolder<?>> pristine() {
		return pristine;
	}

	public static List<Active> active() {
		return active;
	}

	/**
	 * @param sync      se {@code true}, reenvia tags/receitas aos jogadores conectados
	 * @param recapture se {@code true}, le de novo as receitas originais do jogo (inicio do servidor / reload)
	 * @return quantidade de receitas do mod ativas depois da aplicacao
	 */
	public static int apply(MinecraftServer server, boolean sync, boolean recapture) {
		try {
			return applyUnsafe(server, sync, recapture);
		} catch (RuntimeException | LinkageError e) {
			// Nunca deixar uma falha aqui derrubar o servidor ou a entrada de jogadores.
			CraftingsControl.LOGGER.error("Nao foi possivel aplicar as receitas do Craftings control", e);
			return 0;
		}
	}

	public static int apply(MinecraftServer server, boolean sync) {
		return apply(server, sync, false);
	}

	private static int applyUnsafe(MinecraftServer server, boolean sync, boolean recapture) {
		RegistryAccess registries = server.registryAccess();
		RecipeManagerAccessor manager = (RecipeManagerAccessor) (Object) server.overworld().recipeAccess();
		RecipeMap old = manager.craftingscontrol$getRecipes();

		boolean hadOurs = false;
		if (recapture || pristine.isEmpty()) {
			List<RecipeHolder<?>> originals = new ArrayList<>();
			for (RecipeHolder<?> holder : old.values()) {
				if (CraftingsControl.MOD_ID.equals(holder.id().identifier().getNamespace())) {
					hadOurs = true;
				} else {
					originals.add(holder);
				}
			}
			pristine = List.copyOf(originals);
		} else {
			for (RecipeHolder<?> holder : old.values()) {
				if (CraftingsControl.MOD_ID.equals(holder.id().identifier().getNamespace())) {
					hadOurs = true;
					break;
				}
			}
		}

		List<RecipeHolder<?>> mine = new ArrayList<>();
		List<Active> newActive = new ArrayList<>();
		Set<String> replaced = new HashSet<>();
		for (CustomRecipe recipe : RecipeStore.load()) {
			RecipeBuilder.Built built = RecipeBuilder.build(registries, recipe);
			if (built.ok()) {
				mine.add(built.holder());
				newActive.add(new Active(built.holder(), recipe.unlockKey()));
				if (!recipe.replaces().isEmpty()) {
					replaced.add(recipe.replaces());
				}
			} else {
				CraftingsControl.LOGGER.warn("Receita '{}' ignorada: {}", recipe.name(), built.error());
			}
		}

		// Receitas pre-prontas (geradas a partir dos itens registrados), exceto as que o usuario ja substituiu
		Presets.Result presets = Presets.generate(registries, pristine, new HashSet<>(replaced));
		for (Presets.Gen gen : presets.recipes()) {
			mine.add(gen.holder());
			newActive.add(new Active(gen.holder(), gen.unlock()));
		}
		replaced.addAll(presets.replaced());
		active = List.copyOf(newActive);

		boolean anyRemoved = false;
		List<RecipeHolder<?>> all = new ArrayList<>(pristine.size() + mine.size());
		for (RecipeHolder<?> holder : pristine) {
			if (replaced.contains(holder.id().identifier().toString())) {
				anyRemoved = true;
			} else {
				all.add(holder);
			}
		}

		// Nada nosso (antes e agora) e nada substituido: nao encosta em nada do jogo.
		if (mine.isEmpty() && !hadOurs && !anyRemoved) {
			return 0;
		}

		all.addAll(mine);
		RecipeMap newMap = RecipeMap.create(all);
		try {
			// Passa pelo caminho oficial para o livro de receitas conhecer as novas receitas.
			manager.craftingscontrol$apply(newMap, server.getResourceManager(), Profiler.get());
		} catch (RuntimeException | LinkageError e) {
			CraftingsControl.LOGGER.warn("apply() oficial falhou; trocando o mapa diretamente", e);
			manager.craftingscontrol$setRecipes(newMap);
		}
		// apply() so troca o mapa; os "displays" do livro de receitas (e propriedades de bigorna/forja etc.)
		// so sao refeitos aqui. Sem isso o livro nao conhece as receitas novas.
		server.overworld().recipeAccess().finalizeRecipeLoading(server.overworld().enabledFeatures());

		if (sync) {
			server.getPlayerList().reloadResources();
		}
		return mine.size();
	}
}
