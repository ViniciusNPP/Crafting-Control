package com.craftingscontrol.recipe;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import com.craftingscontrol.CraftingsControl;

/**
 * Lista TODAS as receitas de mesa de trabalho (vanilla, de outros mods e do Craftings control)
 * no formato que a tela "Recipes list" entende.
 *
 * <p>Cada item e um {@link CustomRecipe} em JSON + {@code source} ("vanilla", "mod", "other"),
 * {@code editable} e {@code origin} (id original, para receitas que nao sao do mod).
 */
public final class RecipeCatalog {
	private RecipeCatalog() {
	}

	public static JsonArray build(MinecraftServer server) {
		RegistryAccess registries = server.registryAccess();
		RegistryOps<JsonElement> ops = registries.createSerializationContext(JsonOps.INSTANCE);

		List<CustomRecipe> mods = RecipeStore.load();
		Set<String> replaced = new HashSet<>();
		for (CustomRecipe r : mods) {
			if (!r.replaces().isEmpty()) {
				replaced.add(r.replaces());
			}
		}

		List<JsonObject> others = new ArrayList<>();
		for (RecipeHolder<?> holder : RecipeApplier.pristine()) {
			String origin = holder.id().identifier().toString();
			if (replaced.contains(origin)) {
				continue;
			}
			try {
				JsonObject entry = convert(ops, holder, origin);
				if (entry != null) {
					others.add(entry);
				}
			} catch (RuntimeException e) {
				CraftingsControl.LOGGER.debug("Receita {} ignorada na lista", origin, e);
			}
		}
		others.sort(Comparator.comparing((JsonObject o) -> o.get("result").getAsString())
				.thenComparing(o -> o.get("origin").getAsString()));

		JsonArray out = new JsonArray();
		for (CustomRecipe r : mods) {
			JsonObject o = r.toJson();
			o.addProperty("source", "mod");
			o.addProperty("editable", true);
			o.addProperty("origin", r.replaces());
			out.add(o);
		}
		for (JsonObject o : others) {
			out.add(o);
		}
		return out;
	}

	private static JsonObject convert(RegistryOps<JsonElement> ops, RecipeHolder<?> holder, String origin) {
		Optional<JsonElement> encoded = Recipe.CODEC.encodeStart(ops, holder.value()).result();
		if (encoded.isEmpty() || !encoded.get().isJsonObject()) {
			return null;
		}
		JsonObject json = encoded.get().getAsJsonObject();
		String type = json.has("type") ? json.get("type").getAsString() : "";
		boolean shapeless = type.equals("minecraft:crafting_shapeless");
		if (!shapeless && !type.equals("minecraft:crafting_shaped")) {
			return null;
		}
		if (!json.has("result")) {
			return null;
		}

		boolean editable = true;
		String result;
		int count = 1;
		JsonElement res = json.get("result");
		if (res.isJsonObject()) {
			JsonObject ro = res.getAsJsonObject();
			if (!ro.has("id")) {
				return null;
			}
			result = ro.get("id").getAsString();
			if (ro.has("count")) {
				count = ro.get("count").getAsInt();
			}
			if (ro.has("components")) {
				editable = false;
			}
		} else {
			result = res.getAsString();
		}

		List<String> cells = new ArrayList<>();
		for (int i = 0; i < CustomRecipe.SIZE; i++) {
			cells.add("");
		}
		if (shapeless) {
			JsonArray ing = json.getAsJsonArray("ingredients");
			if (ing.size() > CustomRecipe.SIZE) {
				return null;
			}
			for (int i = 0; i < ing.size(); i++) {
				String cell = cellOf(ing.get(i));
				if (cell == null) {
					editable = false;
					cell = firstOf(ing.get(i));
				}
				cells.set(i, cell);
			}
		} else {
			JsonArray pattern = json.getAsJsonArray("pattern");
			JsonObject key = json.getAsJsonObject("key");
			if (pattern.size() > 3) {
				return null;
			}
			for (int row = 0; row < pattern.size(); row++) {
				String line = pattern.get(row).getAsString();
				if (line.length() > 3) {
					return null;
				}
				for (int col = 0; col < line.length(); col++) {
					String symbol = String.valueOf(line.charAt(col));
					if (symbol.equals(" ") || !key.has(symbol)) {
						continue;
					}
					String cell = cellOf(key.get(symbol));
					if (cell == null) {
						editable = false;
						cell = firstOf(key.get(symbol));
					}
					cells.set(row * 3 + col, cell);
				}
			}
		}

		String source = "minecraft".equals(holder.id().identifier().getNamespace()) ? "vanilla" : "other";
		CustomRecipe recipe = new CustomRecipe("", CustomRecipe.makeId(origin.replace(':', '_')), shapeless, cells, result, count);
		JsonObject o = recipe.toJson();
		o.addProperty("source", source);
		o.addProperty("editable", editable && recipe.hasIngredient());
		o.addProperty("origin", origin);
		return o;
	}

	/** Um ingrediente simples ("ns:item" ou "#ns:tag"); {@code null} se for uma lista de alternativas. */
	private static String cellOf(JsonElement e) {
		if (e.isJsonPrimitive()) {
			return e.getAsString();
		}
		return null;
	}

	/** Para exibicao de ingredientes com alternativas: a primeira alternativa. */
	private static String firstOf(JsonElement e) {
		if (e.isJsonArray() && !e.getAsJsonArray().isEmpty() && e.getAsJsonArray().get(0).isJsonPrimitive()) {
			return e.getAsJsonArray().get(0).getAsString();
		}
		return "";
	}
}
