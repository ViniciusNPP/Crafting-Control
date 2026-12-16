package com.craftingscontrol.recipe;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;

import com.craftingscontrol.CraftingsControl;
import com.craftingscontrol.fletching.FletchingRecipes;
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
	/** Todas as pre-prontas geradas, inclusive as que o jogador substituiu (servem para comparar ao restaurar). */
	private static volatile List<RecipeHolder<?>> presets = List.of();
	/** Pre-prontas que o jogador desligou (ficam listadas, mas fora do jogo). */
	private static volatile Set<String> disabledPresets = Set.of();
	/** Ids de receitas (do jogo ou pre-prontas) que estao escondidas por uma receita do mod. */
	private static volatile Set<String> replacedIds = Set.of();

	private RecipeApplier() {
	}

	public static List<RecipeHolder<?>> pristine() {
		return pristine;
	}

	public static List<Active> active() {
		return active;
	}

	public static List<RecipeHolder<?>> presets() {
		return presets;
	}

	public static Set<String> disabledPresets() {
		return disabledPresets;
	}

	public static Set<String> replacedIds() {
		return replacedIds;
	}

	public static boolean isPreset(RecipeHolder<?> holder) {
		Identifier id = holder.id().identifier();
		return CraftingsControl.MOD_ID.equals(id.getNamespace()) && id.getPath().startsWith(Presets.PATH_PREFIX);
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
		List<RecipeHolder<?>> originals = new ArrayList<>();
		for (RecipeHolder<?> holder : old.values()) {
			if (CraftingsControl.MOD_ID.equals(holder.id().identifier().getNamespace())) {
				hadOurs = true;
			} else {
				originals.add(holder);
			}
		}
		if (recapture || pristine.isEmpty()) {
			pristine = List.copyOf(originals);
		}

		List<RecipeHolder<?>> mine = new ArrayList<>();
		List<Active> newActive = new ArrayList<>();
		Set<String> replaced = new HashSet<>();
		List<CustomRecipe> grindstone = new ArrayList<>();
		List<CustomRecipe> fletching = new ArrayList<>();
		Map<Object, int[]> scaling = new IdentityHashMap<>();
		for (CustomRecipe recipe : RecipeStore.load()) {
			if (recipe.station() == Station.GRINDSTONE || recipe.station() == Station.FLETCHING) {
				String error = RecipeBuilder.validate(registries, recipe);
				if (error == null) {
					(recipe.station() == Station.GRINDSTONE ? grindstone : fletching).add(recipe);
				} else {
					CraftingsControl.LOGGER.warn("Receita '{}' ignorada: {}", recipe.name(), error);
				}
				continue;
			}
			RecipeBuilder.Built built = RecipeBuilder.build(registries, recipe);
			if (built.ok()) {
				mine.add(built.holder());
				newActive.add(new Active(built.holder(), recipe.unlockKey()));
				if (recipe.minCount() > 1 || recipe.maxCount() > 1) {
					scaling.put(built.holder().value(), new int[] {recipe.minCount(), recipe.maxCount()});
				}
				if (!recipe.replaces().isEmpty()) {
					replaced.add(recipe.replaces());
				}
			} else {
				CraftingsControl.LOGGER.warn("Receita '{}' ignorada: {}", recipe.name(), built.error());
			}
		}

		// Receitas pre-prontas (geradas a partir dos itens registrados). As que o jogador substituiu nao entram.
		Presets.Result generated = Presets.generate(registries, pristine, new HashSet<>(replaced));
		List<RecipeHolder<?>> allPresets = new ArrayList<>();
		Set<String> disabled = new HashSet<>();
		for (Presets.Gen gen : generated.recipes()) {
			allPresets.add(gen.holder());
			String id = gen.holder().id().identifier().toString();
			if (!gen.enabled()) {
				disabled.add(id);
			} else if (!replaced.contains(id)) {
				mine.add(gen.holder());
				newActive.add(new Active(gen.holder(), gen.unlock()));
				int[] range = Presets.range(id);
				if (range != null) {
					scaling.put(gen.holder().value(), range);
				}
			}
		}
		// receitas embutidas da pedra de amolar (nao sao receitas do jogo, entao nao passam pelo gerador)
		for (GrindstoneRecipes.Builtin builtin : GrindstoneRecipes.builtins()) {
			if (replaced.contains(builtin.origin())) {
				continue;
			}
			if (Presets.isRecipeEnabled(builtin.rule(), builtin.origin())) {
				grindstone.add(builtin.recipe());
			} else {
				disabled.add(builtin.origin());
			}
		}
		GrindstoneRecipes.set(grindstone);
		// receitas embutidas da mesa de flecheiro
		for (FletchingRecipes.Builtin builtin : FletchingRecipes.builtins()) {
			if (replaced.contains(builtin.origin())) {
				continue;
			}
			if (Presets.isRecipeEnabled(builtin.rule(), builtin.origin())) {
				fletching.add(builtin.recipe());
			} else {
				disabled.add(builtin.origin());
			}
		}
		FletchingRecipes.set(fletching);
		RecipeScaling.set(scaling);
		replaced.addAll(generated.replaced());
		presets = List.copyOf(allPresets);
		disabledPresets = Set.copyOf(disabled);
		active = List.copyOf(newActive);
		replacedIds = Set.copyOf(replaced);

		List<RecipeHolder<?>> all = new ArrayList<>(pristine.size() + mine.size());
		for (RecipeHolder<?> holder : pristine) {
			if (!replaced.contains(holder.id().identifier().toString())) {
				all.add(holder);
			}
		}

		// Nada nosso (antes e agora) e nada substituido: nao encosta em nada do jogo.
		if (mine.isEmpty() && !hadOurs && all.size() == pristine.size()) {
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
		// apply() so troca o mapa; os "displays" do livro de receitas so sao refeitos aqui.
		server.overworld().recipeAccess().finalizeRecipeLoading(server.overworld().enabledFeatures());

		if (sync) {
			server.getPlayerList().reloadResources();
		}
		return mine.size();
	}
}
