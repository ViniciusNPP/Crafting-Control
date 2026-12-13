package com.craftingscontrol.recipe;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Uma receita criada pelo jogador.
 *
 * <p>Cada celula do grid e uma string: {@code ""} (vazio), {@code "minecraft:stone"} (item)
 * ou {@code "#minecraft:planks"} (tag de itens). O resultado e sempre um item.
 */
public record CustomRecipe(String name, String id, boolean shapeless, List<String> cells, String result, int count,
		String unlock, String replaces, Station station, int time) {
	public static final int SIZE = 9;

	public CustomRecipe {
		List<String> normalized = new ArrayList<>(SIZE);
		for (int i = 0; i < SIZE; i++) {
			String cell = cells != null && i < cells.size() && cells.get(i) != null ? cells.get(i).trim() : "";
			normalized.add(cell);
		}
		cells = List.copyOf(normalized);
		name = name == null ? "" : name.trim();
		result = result == null ? "" : result.trim();
		count = Math.max(1, count);
		unlock = unlock == null ? "" : unlock.trim();
		replaces = replaces == null ? "" : replaces.trim();
		id = id == null || id.isBlank() ? makeId(name) : id;
		station = station == null ? Station.CRAFTING : station;
		time = station.cooking() ? Math.max(0, time) : 0;
		shapeless = shapeless && station == Station.CRAFTING;
	}

	/** Receita da mesa de trabalho com item principal e receita substituida. */
	public CustomRecipe(String name, String id, boolean shapeless, List<String> cells, String result, int count,
			String unlock, String replaces) {
		this(name, id, shapeless, cells, result, count, unlock, replaces, Station.CRAFTING, 0);
	}

	/** Construtor de conveniencia (sem item principal e sem substituir receita existente). */
	public CustomRecipe(String name, String id, boolean shapeless, List<String> cells, String result, int count) {
		this(name, id, shapeless, cells, result, count, "", "");
	}

	/** Tempo de cozimento efetivo em ticks (o padrao do bloco quando nao foi definido). */
	public int cookTime() {
		return time > 0 ? time : station.defaultTime();
	}

	/** Item (ou tag) que desbloqueia a receita no livro: o escolhido ou, se nao houver, o primeiro ingrediente. */
	public String unlockKey() {
		if (!unlock.isEmpty()) {
			return unlock;
		}
		String preferred = cells.get(station.preferredUnlockCell());
		if (!preferred.isEmpty()) {
			return preferred;
		}
		for (String cell : cells) {
			if (!cell.isEmpty()) {
				return cell;
			}
		}
		return "";
	}

	public static boolean isTag(String cell) {
		return cell.startsWith("#");
	}

	/** Transforma um nome livre em um id valido (a-z, 0-9, _, -, .). */
	public static String makeId(String name) {
		String s = Normalizer.normalize(name == null ? "" : name, Normalizer.Form.NFD)
				.replaceAll("\\p{M}+", "")
				.toLowerCase(Locale.ROOT)
				.replaceAll("[^a-z0-9_.-]+", "_")
				.replaceAll("^_+|_+$", "");
		if (s.isEmpty()) {
			s = "receita";
		}
		return s.length() > 64 ? s.substring(0, 64) : s;
	}

	public boolean hasIngredient() {
		return station.hasRequiredInput(cells);
	}

	/** Ingredientes usados, na ordem em que aparecem, com a quantidade de cada um. */
	public Map<String, Integer> ingredientCounts() {
		Map<String, Integer> map = new LinkedHashMap<>();
		for (String cell : cells) {
			if (!cell.isEmpty()) {
				map.merge(cell, 1, Integer::sum);
			}
		}
		return map;
	}

	public JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("name", name);
		o.addProperty("id", id);
		o.addProperty("shapeless", shapeless);
		JsonArray arr = new JsonArray();
		for (String cell : cells) {
			arr.add(cell);
		}
		o.add("cells", arr);
		o.addProperty("result", result);
		o.addProperty("count", count);
		o.addProperty("unlock", unlock);
		o.addProperty("replaces", replaces);
		o.addProperty("station", station.id());
		o.addProperty("time", time);
		return o;
	}

	public static CustomRecipe fromJson(JsonObject o) {
		List<String> cells = new ArrayList<>();
		if (o.has("cells") && o.get("cells").isJsonArray()) {
			for (JsonElement e : o.getAsJsonArray("cells")) {
				cells.add(e.isJsonNull() ? "" : e.getAsString());
			}
		}
		String name = o.has("name") ? o.get("name").getAsString() : "";
		String id = o.has("id") ? o.get("id").getAsString() : "";
		boolean shapeless = o.has("shapeless") && o.get("shapeless").getAsBoolean();
		String result = o.has("result") ? o.get("result").getAsString() : "";
		int count = o.has("count") ? o.get("count").getAsInt() : 1;
		String unlock = o.has("unlock") && !o.get("unlock").isJsonNull() ? o.get("unlock").getAsString() : "";
		String replaces = o.has("replaces") && !o.get("replaces").isJsonNull() ? o.get("replaces").getAsString() : "";
		Station station = Station.fromId(o.has("station") && !o.get("station").isJsonNull() ? o.get("station").getAsString() : null);
		int time = o.has("time") && !o.get("time").isJsonNull() ? o.get("time").getAsInt() : 0;
		return new CustomRecipe(name, id, shapeless, cells, result, count, unlock, replaces, station, time);
	}
}
