package com.craftingscontrol.recipe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import com.craftingscontrol.CraftingsControl;
import com.craftingscontrol.fletching.FletchingRecipes;

/**
 * Lista TODAS as receitas de mesa de trabalho (vanilla, de outros mods e do Craftings control)
 * no formato que a tela "Recipes list" entende.
 *
 * <p>Cada item e um {@link CustomRecipe} em JSON + {@code source} ("vanilla", "mod", "other"),
 * {@code editable}, {@code origin} (id da receita que ela substitui ou, para as que nao sao do jogador,
 * o proprio id) e {@code preset} (receita pre-pronta do mod).
 */
public final class RecipeCatalog {
	private RecipeCatalog() {
	}

	private static RegistryOps<JsonElement> ops(MinecraftServer server) {
		return server.registryAccess().createSerializationContext(JsonOps.INSTANCE);
	}

	/** Ordem: receitas do jogador, pre-prontas (ambas "mod") e depois as do jogo/outros mods, por resultado. */
	public static JsonArray build(MinecraftServer server) {
		RegistryOps<JsonElement> ops = ops(server);
		Set<String> hidden = RecipeApplier.replacedIds();

		JsonArray out = new JsonArray();
		for (CustomRecipe r : RecipeStore.load()) {
			JsonObject o = r.toJson();
			o.addProperty("source", "mod");
			o.addProperty("editable", true);
			o.addProperty("origin", r.replaces());
			out.add(o);
		}
		for (GrindstoneRecipes.Builtin b : GrindstoneRecipes.builtins()) {
			if (!hidden.contains(b.origin())) {
				JsonObject o = b.recipe().toJson();
				o.addProperty("source", "mod");
				o.addProperty("editable", true);
				o.addProperty("origin", b.origin());
				o.addProperty("preset", true);
				o.addProperty("disabled", RecipeApplier.disabledPresets().contains(b.origin()));
				out.add(o);
			}
		}
		for (FletchingRecipes.Builtin b : FletchingRecipes.builtins()) {
			if (!hidden.contains(b.origin())) {
				JsonObject o = b.recipe().toJson();
				o.addProperty("source", "mod");
				o.addProperty("editable", b.editable());
				o.addProperty("origin", b.origin());
				o.addProperty("preset", true);
				o.addProperty("disabled", RecipeApplier.disabledPresets().contains(b.origin()));
				out.add(o);
			}
		}
		sorted(ops, RecipeApplier.presets().stream().filter(h -> !hidden.contains(id(h))).toList()).forEach(out::add);
		sorted(ops, RecipeApplier.pristine().stream().filter(h -> !hidden.contains(id(h))).toList()).forEach(out::add);
		return out;
	}

	/**
	 * {@code true} se a receita do jogador substitui outra (do jogo ou pre-pronta) e esta igual a ela:
	 * nesse caso ela volta a ser a original e nao precisa mais existir como receita do mod.
	 */
	public static boolean restoresOriginal(MinecraftServer server, CustomRecipe recipe) {
		if (recipe.replaces().isEmpty()) {
			return false;
		}
		for (GrindstoneRecipes.Builtin b : GrindstoneRecipes.builtins()) {
			if (b.origin().equals(recipe.replaces())) {
				CustomRecipe base = b.recipe();
				return base.cells().equals(recipe.cells()) && base.result().equals(recipe.result()) && base.count() == recipe.count()
						&& base.time() == recipe.time() && base.station() == recipe.station() && base.samePotions(recipe)
						&& base.minCount() == recipe.minCount() && base.maxCount() == recipe.maxCount();
			}
		}
		for (FletchingRecipes.Builtin b : FletchingRecipes.builtins()) {
			if (b.origin().equals(recipe.replaces())) {
				CustomRecipe base = b.recipe();
				return base.cells().equals(recipe.cells()) && base.result().equals(recipe.result()) && base.count() == recipe.count()
						&& base.samePotions(recipe) && base.minCount() == recipe.minCount() && base.maxCount() == recipe.maxCount()
						&& base.station() == recipe.station();
			}
		}
		RegistryOps<JsonElement> ops = ops(server);
		for (List<RecipeHolder<?>> group : List.of(RecipeApplier.pristine(), RecipeApplier.presets())) {
			for (RecipeHolder<?> holder : group) {
				if (id(holder).equals(recipe.replaces())) {
					JsonObject entry = convert(ops, holder);
					return entry != null && entry.get("editable").getAsBoolean() && recipe.minCount() == origRange(recipe.replaces())[0]
							&& recipe.maxCount() == origRange(recipe.replaces())[1] && sameCrafting(CustomRecipe.fromJson(entry), recipe);
				}
			}
		}
		return false;
	}

	/** Min./Max. da receita original (1 a 1, salvo a pre-pronta que escala). */
	private static int[] origRange(String id) {
		int[] range = Presets.range(id);
		return range == null ? new int[] {1, 1} : range;
	}

	private static String id(RecipeHolder<?> holder) {
		return holder.id().identifier().toString();
	}

	private static List<JsonObject> sorted(RegistryOps<JsonElement> ops, List<RecipeHolder<?>> holders) {
		List<JsonObject> list = new ArrayList<>();
		for (RecipeHolder<?> holder : holders) {
			try {
				JsonObject entry = convert(ops, holder);
				if (entry != null) {
					list.add(entry);
				}
			} catch (RuntimeException e) {
				CraftingsControl.LOGGER.debug("Receita {} ignorada na lista", id(holder), e);
			}
		}
		list.sort(Comparator.comparing((JsonObject o) -> o.get("result").getAsString())
				.thenComparing(o -> o.get("origin").getAsString()));
		return list;
	}

	// ------------------------------------------------------------------ comparacao

	/** Mesmo resultado, quantidade e receita. Com formato: o desenho vale em qualquer posicao da grade e espelhado. */
	private static boolean sameCrafting(CustomRecipe a, CustomRecipe b) {
		if (!a.result().equals(b.result()) || a.count() != b.count() || a.shapeless() != b.shapeless()
				|| a.station() != b.station() || a.cookTime() != b.cookTime()) {
			return false;
		}
		if (a.station() != Station.CRAFTING) {
			return a.cells().equals(b.cells());
		}
		if (a.shapeless()) {
			return sortedIngredients(a).equals(sortedIngredients(b));
		}
		List<List<String>> shape = shape(a);
		List<List<String>> other = shape(b);
		if (shape.equals(other)) {
			return true;
		}
		List<List<String>> mirrored = new ArrayList<>();
		for (List<String> row : other) {
			List<String> copy = new ArrayList<>(row);
			Collections.reverse(copy);
			mirrored.add(copy);
		}
		return shape.equals(mirrored);
	}

	private static List<String> sortedIngredients(CustomRecipe r) {
		return r.cells().stream().filter(c -> !c.isEmpty()).sorted().toList();
	}

	/** O desenho da receita sem as linhas e colunas vazias das bordas. */
	private static List<List<String>> shape(CustomRecipe r) {
		int minRow = 3, maxRow = -1, minCol = 3, maxCol = -1;
		for (int i = 0; i < CustomRecipe.SIZE; i++) {
			if (!r.cells().get(i).isEmpty()) {
				minRow = Math.min(minRow, i / 3);
				maxRow = Math.max(maxRow, i / 3);
				minCol = Math.min(minCol, i % 3);
				maxCol = Math.max(maxCol, i % 3);
			}
		}
		List<List<String>> rows = new ArrayList<>();
		for (int row = minRow; row <= maxRow; row++) {
			rows.add(new ArrayList<>(r.cells().subList(row * 3 + minCol, row * 3 + maxCol + 1)));
		}
		return rows;
	}

	private static JsonObject convert(RegistryOps<JsonElement> ops, RecipeHolder<?> holder) {
		String origin = id(holder);
		Optional<JsonElement> encoded = Recipe.CODEC.encodeStart(ops, holder.value()).result();
		if (encoded.isEmpty() || !encoded.get().isJsonObject()) {
			return null;
		}
		JsonObject json = encoded.get().getAsJsonObject();
		String type = json.has("type") ? json.get("type").getAsString() : "";
		Station station = Station.fromType(type);
		if (station == null) {
			return null;
		}
		boolean shapeless = type.equals("minecraft:crafting_shapeless");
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
		int time = 0;
		if (station != Station.CRAFTING) {
			String[] parts = station == Station.SMITHING ? new String[] {"template", "base", "addition"} : new String[] {"ingredient"};
			for (int i = 0; i < parts.length; i++) {
				if (!json.has(parts[i])) {
					continue;
				}
				String cell = cellOf(json.get(parts[i]));
				if (cell == null) {
					editable = false;
					cell = firstOf(json.get(parts[i]));
				}
				cells.set(i, cell);
			}
			for (String key : new String[] {"cookingtime", "cooking_time"}) {
				if (json.has(key) && json.get(key).isJsonPrimitive()) {
					time = json.get(key).getAsInt();
				}
			}
		} else if (shapeless) {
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

		// Pre-prontas aparecem como receitas do mod (mas nao sao apagaveis: editar uma delas cria uma receita que a substitui).
		boolean preset = RecipeApplier.isPreset(holder);
		String namespace = holder.id().identifier().getNamespace();
		String source = preset ? "mod" : "minecraft".equals(namespace) ? "vanilla" : "other";
		int[] range = Presets.range(origin);
		CustomRecipe recipe = new CustomRecipe("", CustomRecipe.makeId(origin.replace(':', '_')), shapeless, cells, result, count,
				"", "", station, time, "", range == null ? 1 : range[0], range == null ? 1 : range[1]);
		JsonObject o = recipe.toJson();
		o.addProperty("source", source);
		o.addProperty("editable", editable && recipe.hasIngredient());
		o.addProperty("origin", origin);
		o.addProperty("preset", preset);
		o.addProperty("disabled", RecipeApplier.disabledPresets().contains(origin));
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
