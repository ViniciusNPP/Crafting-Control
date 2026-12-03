package com.craftingscontrol.recipe;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.loader.api.FabricLoader;

import com.craftingscontrol.CraftingsControl;

/**
 * Guarda as receitas em {@code config/craftings_control/recipes.json}.
 * As receitas sao globais: valem para todos os mundos (e para o servidor, quando o mod roda nele).
 */
public final class RecipeStore {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	private RecipeStore() {
	}

	public static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("craftings_control").resolve("recipes.json");
	}

	public static synchronized List<CustomRecipe> load() {
		Path file = file();
		List<CustomRecipe> list = new ArrayList<>();
		if (!Files.isRegularFile(file)) {
			return list;
		}
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			JsonElement root = JsonParser.parseReader(reader);
			if (root.isJsonObject() && root.getAsJsonObject().has("recipes")) {
				for (JsonElement e : root.getAsJsonObject().getAsJsonArray("recipes")) {
					try {
						list.add(CustomRecipe.fromJson(e.getAsJsonObject()));
					} catch (RuntimeException ex) {
						CraftingsControl.LOGGER.warn("Receita ignorada (invalida): {}", e, ex);
					}
				}
			}
		} catch (IOException | RuntimeException e) {
			CraftingsControl.LOGGER.error("Nao foi possivel ler {}", file, e);
		}
		return list;
	}

	public static synchronized void saveAll(List<CustomRecipe> recipes) {
		Path file = file();
		try {
			Files.createDirectories(file.getParent());
			JsonObject root = new JsonObject();
			root.addProperty("version", 1);
			JsonArray arr = new JsonArray();
			for (CustomRecipe r : recipes) {
				arr.add(r.toJson());
			}
			root.add("recipes", arr);
			Path tmp = file.resolveSibling("recipes.json.tmp");
			try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
				GSON.toJson(root, writer);
			}
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			CraftingsControl.LOGGER.error("Nao foi possivel salvar {}", file, e);
		}
	}

	/** Salva (ou substitui) uma receita. {@code replacesId} remove uma receita antiga (renomeada). */
	public static synchronized void upsert(CustomRecipe recipe, String replacesId) {
		List<CustomRecipe> all = load();
		all.removeIf(r -> r.id().equals(recipe.id()) || (replacesId != null && !replacesId.isEmpty() && r.id().equals(replacesId)));
		all.add(recipe);
		saveAll(all);
	}

	public static synchronized boolean delete(String id) {
		List<CustomRecipe> all = load();
		boolean removed = all.removeIf(r -> r.id().equals(id));
		if (removed) {
			saveAll(all);
		}
		return removed;
	}

	public static synchronized CustomRecipe find(String idOrName) {
		for (CustomRecipe r : load()) {
			if (r.id().equalsIgnoreCase(idOrName) || r.name().equalsIgnoreCase(idOrName)) {
				return r;
			}
		}
		return null;
	}

	public static JsonArray toJsonArray(List<CustomRecipe> recipes) {
		JsonArray arr = new JsonArray();
		for (CustomRecipe r : recipes) {
			arr.add(r.toJson());
		}
		return arr;
	}

	public static List<CustomRecipe> fromJsonArray(JsonArray arr) {
		List<CustomRecipe> list = new ArrayList<>();
		for (JsonElement e : arr) {
			try {
				list.add(CustomRecipe.fromJson(e.getAsJsonObject()));
			} catch (RuntimeException ex) {
				CraftingsControl.LOGGER.warn("Receita ignorada (invalida): {}", e);
			}
		}
		return list;
	}
}
