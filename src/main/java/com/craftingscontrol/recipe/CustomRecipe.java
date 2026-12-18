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
		String unlock, String replaces, Station station, int time, String extra, int minCount, int maxCount) {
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
		time = station.cooking() || station == Station.GRINDSTONE ? Math.max(0, time) : 0;
		shapeless = shapeless && station == Station.CRAFTING;
		// pocoes escolhidas (so na mesa de flecheiro); ver potionAt
		extra = extra != null ? extra.trim() : "";
		// quantidade minima/maxima de crafts de uma vez (so onde ha escala: mesa, smithing, amolar em modo craft e flecheiro)
		boolean scales = station == Station.CRAFTING || station == Station.SMITHING || station == Station.FLETCHING
				|| station == Station.GRINDSTONE && (time & 3) == GRIND_CRAFT;
		minCount = scales ? Math.max(1, Math.min(64, minCount)) : 1;
		maxCount = scales ? Math.max(minCount, Math.min(64, maxCount)) : 1;
	}

	/** Com pocao escolhida; sem escala de quantidade (1 a 1). */
	public CustomRecipe(String name, String id, boolean shapeless, List<String> cells, String result, int count,
			String unlock, String replaces, Station station, int time, String extra) {
		this(name, id, shapeless, cells, result, count, unlock, replaces, station, time, extra, 1, 1);
	}

	public static final String TIPPED_ARROW = "minecraft:tipped_arrow";
	/** Valores especiais do campo de pocao: sem efeito e "igual ao outro lado" (padrao). */
	public static final String POTION_NONE = "none";
	public static final String POTION_AUTO = "auto";

	/** Pocao do quadrado com o padrao aplicado: ausente = automatica. */
	public String potionModeAt(int slot) {
		String p = potionAt(slot);
		return p.isEmpty() ? POTION_AUTO : p;
	}

	/** Mesmas pocoes escolhidas (ausente e "auto" contam como iguais) nos dois lados? */
	public boolean samePotions(CustomRecipe other) {
		for (int i = 0; i <= RESULT_SLOT; i++) {
			if (!potionModeAt(i).equals(other.potionModeAt(i)) || !enchantsAt(i).equals(other.enchantsAt(i))) {
				return false;
			}
		}
		return true;
	}

	/** Posicao do resultado em {@link #potionAt}. */
	public static final int RESULT_SLOT = 9;

	/** Item (ou tag de pocoes) que carrega uma pocao escolhida: pocao, splash, lingering ou #c:potions. */
	public static boolean isPotionCell(String cell) {
		return cell.equals("minecraft:potion") || cell.equals("minecraft:splash_potion") || cell.equals("minecraft:lingering_potion")
				|| cell.equals("#c:potions");
	}

	/** Pocao (id) escolhida para o quadrado {@code slot} (0-8 ingredientes, 9 resultado); "" se nao houver. */
	public String potionAt(int slot) {
		if (extra.isEmpty()) {
			return "";
		}
		if (!extra.contains("=")) {
			return slot == RESULT_SLOT ? extra : ""; // formato antigo: so a pocao do resultado
		}
		for (String token : extra.split(";")) {
			int eq = token.indexOf('=');
			if (eq > 0 && token.substring(0, eq).trim().equals(String.valueOf(slot))) {
				return token.substring(eq + 1).trim();
			}
		}
		return "";
	}

	/** Encantamentos (tokens de {@link Attrs}) pedidos ou dados pelo quadrado {@code slot}; guardados como {@code e<slot>=a,b}. */
	public List<String> enchantsAt(int slot) {
		for (String token : extra.split(";")) {
			int eq = token.indexOf('=');
			if (eq > 0 && token.substring(0, eq).trim().equals("e" + slot)) {
				return Attrs.split(token.substring(eq + 1));
			}
		}
		return List.of();
	}

	/** Monta o campo {@code extra} a partir de uma pocao por quadrado (10 posicoes; vazio = nenhuma). */
	public static String encodePotions(String[] potions) {
		return encodeAttrs(potions, null);
	}

	/** Pocoes e encantamentos por quadrado (10 posicoes; enchants pode ser {@code null}; vazio = nenhum). */
	public static String encodeAttrs(String[] potions, String @org.jspecify.annotations.Nullable [] enchants) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < potions.length; i++) {
			if (potions[i] != null && !potions[i].isEmpty()) {
				sb.append(sb.length() > 0 ? ";" : "").append(i).append('=').append(potions[i]);
			}
			if (enchants != null && i < enchants.length && enchants[i] != null && !enchants[i].isEmpty()) {
				sb.append(sb.length() > 0 ? ";" : "").append('e').append(i).append('=').append(enchants[i]);
			}
		}
		return sb.toString();
	}

	/** O quadrado tem algum efeito ou encantamento escolhido? */
	public boolean hasAttrs(int slot) {
		return !potionAt(slot).isEmpty() || !enchantsAt(slot).isEmpty();
	}

	public CustomRecipe(String name, String id, boolean shapeless, List<String> cells, String result, int count,
			String unlock, String replaces, Station station, int time) {
		this(name, id, shapeless, cells, result, count, unlock, replaces, station, time, "", 1, 1);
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

	// ---- opcoes da pedra de amolar (guardadas no campo "time"; 0 = receita livre que gasta os dois itens)
	public static final int GRIND_CRAFT = 0;
	public static final int GRIND_REPAIR = 1;
	public static final int GRIND_DISENCHANT = 2;
	public static final int PASS_ALL = 0;
	public static final int PASS_TOP = 1;
	public static final int PASS_DOWN = 2;

	public static int grindOptions(int mode, int pass, boolean consumeTop, boolean consumeBottom) {
		return (mode & 3) | ((pass & 3) << 2) | (consumeTop ? 0 : 16) | (consumeBottom ? 0 : 32);
	}

	public int grindMode() {
		return time & 3;
	}

	/** Quais encantamentos o desencantar passa para o livro: todos, o do topo ou o de baixo da lista. */
	public int grindPass() {
		return (time >> 2) & 3;
	}

	public boolean consumesTop() {
		return (time & 16) == 0;
	}

	public boolean consumesBottom() {
		return (time & 32) == 0;
	}

	/** Receita da pedra de amolar com o minimo para existir, conforme o modo. */
	public static boolean grindReady(int mode, List<String> cells) {
		return switch (mode) {
			case GRIND_REPAIR -> !cells.get(0).isEmpty() && !cells.get(1).isEmpty();
			case GRIND_DISENCHANT -> true;
			default -> !cells.get(0).isEmpty() || !cells.get(1).isEmpty();
		};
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
		if (station == Station.GRINDSTONE) {
			return grindReady(grindMode(), cells);
		}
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

	/** Ingredientes iguais (mesmo item, efeito e encantamentos) agrupados: item, um quadrado de exemplo e quantidade. */
	public record IngredientGroup(String id, int slot, int count) {
	}

	public List<IngredientGroup> ingredientGroups() {
		Map<String, int[]> counts = new LinkedHashMap<>();
		Map<String, String> ids = new LinkedHashMap<>();
		for (int i = 0; i < cells.size(); i++) {
			String cell = cells.get(i);
			if (cell.isEmpty()) {
				continue;
			}
			String key = cell + "|" + potionModeAt(i) + "|" + String.join(",", enchantsAt(i));
			int slot = i;
			counts.computeIfAbsent(key, k -> new int[] {slot, 0})[1]++;
			ids.put(key, cell);
		}
		List<IngredientGroup> out = new ArrayList<>();
		counts.forEach((k, v) -> out.add(new IngredientGroup(ids.get(k), v[0], v[1])));
		return out;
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
		o.addProperty("extra", extra);
		o.addProperty("min", minCount);
		o.addProperty("max", maxCount);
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
		String extra = o.has("extra") && !o.get("extra").isJsonNull() ? o.get("extra").getAsString() : "";
		int min = o.has("min") && !o.get("min").isJsonNull() ? o.get("min").getAsInt() : 1;
		int max = o.has("max") && !o.get("max").isJsonNull() ? o.get("max").getAsInt() : 1;
		return new CustomRecipe(name, id, shapeless, cells, result, count, unlock, replaces, station, time, extra, min, max);
	}
}
