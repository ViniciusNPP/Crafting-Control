package com.craftingscontrol.recipe;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import com.craftingscontrol.CraftingsControl;

/**
 * Converte uma {@link CustomRecipe} numa receita de verdade do jogo, usando o mesmo codec
 * (JSON) que o jogo usa para ler receitas de datapacks. Assim ela se comporta exatamente
 * como uma receita vanilla (inclusive com tags).
 */
public final class RecipeBuilder {
	private RecipeBuilder() {
	}

	/** Resultado: ou um {@code holder}, ou uma mensagem de {@code error}. */
	public record Built(@Nullable RecipeHolder<?> holder, @Nullable String error) {
		public boolean ok() {
			return holder != null;
		}
	}

	public static ResourceKey<Recipe<?>> key(CustomRecipe r) {
		return ResourceKey.create(Registries.RECIPE, CraftingsControl.id(r.id()));
	}

	/**
	 * Receitas que dao o mesmo item entram no livro de receitas num so campo (como o vidro): o "group" do jogo
	 * agrupa o que tem o mesmo texto. Sem grupo proprio, usa o id do item resultado.
	 */
	public static void ensureGroup(JsonObject json) {
		String type = json.has("type") ? json.get("type").getAsString() : "";
		if (type.contains("smithing") || (json.has("group") && !json.get("group").getAsString().isEmpty())) {
			return;
		}
		JsonElement result = json.get("result");
		if (result != null && result.isJsonObject() && result.getAsJsonObject().has("id")) {
			json.addProperty("group", result.getAsJsonObject().get("id").getAsString());
		}
	}

	/** Mensagem de erro se a receita nao serve (faltam ingredientes, item ou tag desconhecidos), senao {@code null}. */
	public static @Nullable String validate(HolderLookup.Provider registries, CustomRecipe r) {
		if (!r.hasIngredient()) {
			return "faltam ingredientes";
		}
		boolean grind = r.station() == Station.GRINDSTONE;
		if (grind && r.grindMode() == CustomRecipe.GRIND_DISENCHANT && !r.cells().get(1).equals("minecraft:book")) {
			return "o item de baixo precisa ser um livro";
		}
		Identifier resultId = Identifier.tryParse(r.result());
		Optional<Item> resultItem = resultId == null ? Optional.empty() : BuiltInRegistries.ITEM.getOptional(resultId);
		// reparar e desencantar nao tem resultado escolhido: ele sai do que esta nos quadrados
		if ((!grind || r.grindMode() == CustomRecipe.GRIND_CRAFT) && (resultItem.isEmpty() || r.result().equals("minecraft:air"))) {
			return "item de resultado desconhecido: " + r.result();
		}
		for (String cell : r.cells()) {
			String error = checkIngredient(registries, cell);
			if (error != null) {
				return error;
			}
		}
		return null;
	}

	public static Built build(HolderLookup.Provider registries, CustomRecipe r) {
		String invalid = validate(registries, r);
		if (invalid != null) {
			return new Built(null, invalid);
		}

		JsonObject json = new JsonObject();
		json.addProperty("category", "misc");
		JsonObject result = new JsonObject();
		result.addProperty("id", r.result());
		result.addProperty("count", r.count());
		JsonObject components = resultComponents(r);
		if (!components.isEmpty()) {
			result.add("components", components);
		}
		json.add("result", result);

		switch (r.station()) {
			case CRAFTING -> craftingJson(json, r);
			case SMITHING -> {
				json.remove("category");
				json.addProperty("type", r.station().jsonType());
				String[] parts = {"template", "base", "addition"};
				for (int i = 0; i < parts.length; i++) {
					if (!r.cells().get(i).isEmpty()) {
						json.addProperty(parts[i], r.cells().get(i));
					}
				}
			}
			default -> {
				json.addProperty("type", r.station().jsonType());
				json.addProperty("ingredient", r.cells().get(0));
				json.addProperty("experience", 0.1);
				// as duas grafias, por seguranca: o codec ignora a que nao conhece
				json.addProperty("cookingtime", r.cookTime());
				json.addProperty("cooking_time", r.cookTime());
			}
		}

		ensureGroup(json);
		RegistryOps<JsonElement> ops = registries.createSerializationContext(JsonOps.INSTANCE);
		DataResult<Recipe<?>> parsed = Recipe.CODEC.parse(ops, json);
		Optional<Recipe<?>> recipe = parsed.result();
		if (recipe.isEmpty()) {
			String message = parsed.error().map(e -> e.message()).orElse("receita invalida");
			return new Built(null, message);
		}
		return new Built(new RecipeHolder<>(key(r), recipe.get()), null);
	}

	/** Efeito e encantamentos escolhidos para o resultado, como componentes do item. */
	private static JsonObject resultComponents(CustomRecipe r) {
		JsonObject comps = new JsonObject();
		String mode = r.potionAt(CustomRecipe.RESULT_SLOT);
		if (Attrs.takesEffect(r.result()) && !mode.isEmpty() && !mode.equals(CustomRecipe.POTION_AUTO)
				&& !mode.equals(CustomRecipe.POTION_NONE)) {
			net.minecraft.core.Holder<net.minecraft.world.item.alchemy.Potion> potion = Attrs.potionFor(mode);
			if (potion != null) {
				JsonObject contents = new JsonObject();
				contents.addProperty("potion", BuiltInRegistries.POTION.getKey(potion.value()).toString());
				comps.add("minecraft:potion_contents", contents);
			}
		}
		JsonObject levels = new JsonObject();
		for (String t : r.enchantsAt(CustomRecipe.RESULT_SLOT)) {
			levels.addProperty(Attrs.enchantOfToken(t), Math.max(1, Attrs.levelOfToken(t)));
		}
		if (!levels.isEmpty()) {
			comps.add(r.result().equals("minecraft:enchanted_book") ? "minecraft:stored_enchantments" : "minecraft:enchantments", levels);
		}
		return comps;
	}

	private static void craftingJson(JsonObject json, CustomRecipe r) {
		if (r.shapeless()) {
			json.addProperty("type", "minecraft:crafting_shapeless");
			JsonArray ingredients = new JsonArray();
			for (String cell : r.cells()) {
				if (!cell.isEmpty()) {
					ingredients.add(cell);
				}
			}
			json.add("ingredients", ingredients);
			return;
		}
		json.addProperty("type", "minecraft:crafting_shaped");
		int minRow = 3, maxRow = -1, minCol = 3, maxCol = -1;
		for (int i = 0; i < CustomRecipe.SIZE; i++) {
			if (!r.cells().get(i).isEmpty()) {
				int row = i / 3, col = i % 3;
				minRow = Math.min(minRow, row);
				maxRow = Math.max(maxRow, row);
				minCol = Math.min(minCol, col);
				maxCol = Math.max(maxCol, col);
			}
		}
		Map<String, Character> keys = new LinkedHashMap<>();
		JsonArray pattern = new JsonArray();
		for (int row = minRow; row <= maxRow; row++) {
			StringBuilder line = new StringBuilder();
			for (int col = minCol; col <= maxCol; col++) {
				String cell = r.cells().get(row * 3 + col);
				if (cell.isEmpty()) {
					line.append(' ');
				} else {
					final char next = (char) ('A' + keys.size());
					line.append(keys.computeIfAbsent(cell, k -> next));
				}
			}
			pattern.add(line.toString());
		}
		JsonObject keyJson = new JsonObject();
		keys.forEach((ingredient, symbol) -> keyJson.addProperty(String.valueOf(symbol), ingredient));
		json.add("pattern", pattern);
		json.add("key", keyJson);
	}

	private static @Nullable String checkIngredient(HolderLookup.Provider registries, String cell) {
		if (cell.isEmpty()) {
			return null;
		}
		if (CustomRecipe.isTag(cell)) {
			Identifier tagId = Identifier.tryParse(cell.substring(1));
			if (tagId == null) {
				return "tag invalida: " + cell;
			}
			TagKey<Item> tag = TagKey.create(Registries.ITEM, tagId);
			if (registries.lookupOrThrow(Registries.ITEM).get(tag).isEmpty()) {
				return "tag desconhecida: " + cell;
			}
			return null;
		}
		Identifier id = Identifier.tryParse(cell);
		if (id == null || BuiltInRegistries.ITEM.getOptional(id).isEmpty() || cell.equals("minecraft:air")) {
			return "item desconhecido: " + cell;
		}
		return null;
	}
}
