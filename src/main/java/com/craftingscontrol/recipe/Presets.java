package com.craftingscontrol.recipe;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

import net.fabricmc.loader.api.FabricLoader;

import com.craftingscontrol.CraftingsControl;

/**
 * Receitas pre-prontas que vem com o mod. Sao geradas em tempo de execucao olhando os itens
 * registrados (vanilla e de outros mods), entao funcionam tambem para blocos de mods que sigam os
 * nomes padrao (ex.: {@code popular_slab} -> {@code popular_planks}).
 *
 * <p>Cada regra pode ser desligada em {@code config/craftings_control/presets.json}.
 */
public final class Presets {
	public record Gen(RecipeHolder<?> holder, String unlock) {
	}

	public record Result(List<Gen> recipes, Set<String> replaced) {
	}

	/** Regras desligadas por padrao: o machado seria consumido na bancada (receitas nao devolvem ferramenta). */
	private static final Set<String> DEFAULT_OFF = Set.of("strip_log", "strip_wood");

	private static final String[] COLORS = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
			"light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"};

	/** Prefixo do caminho das receitas pre-prontas ({@code craftings_control:preset/<regra>/<nome>}). */
	public static final String PATH_PREFIX = "preset/";

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private Presets() {
	}

	// ------------------------------------------------------------------ config

	private static Path configFile() {
		return FabricLoader.getInstance().getConfigDir().resolve("craftings_control").resolve("presets.json");
	}

	private static Set<String> loadDisabled() {
		Path file = configFile();
		Set<String> off = new HashSet<>();
		if (Files.isRegularFile(file)) {
			try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				JsonElement root = JsonParser.parseReader(reader);
				if (root.isJsonObject()) {
					JsonObject o = root.getAsJsonObject();
					if (o.has("enabled") && !o.get("enabled").getAsBoolean()) {
						off.add("*");
					}
					if (o.has("disabled")) {
						for (JsonElement e : o.getAsJsonArray("disabled")) {
							off.add(e.getAsString());
						}
					}
				}
			} catch (IOException | RuntimeException e) {
				CraftingsControl.LOGGER.warn("Nao foi possivel ler {}", file, e);
			}
			return off;
		}
		off.addAll(DEFAULT_OFF);
		try {
			Files.createDirectories(file.getParent());
			JsonObject o = new JsonObject();
			o.addProperty("_info", "enabled=false desliga todas as receitas pre-prontas. Coloque o nome de uma regra em 'disabled' para desliga-la.");
			o.addProperty("enabled", true);
			JsonArray arr = new JsonArray();
			DEFAULT_OFF.stream().sorted().forEach(arr::add);
			o.add("disabled", arr);
			JsonArray rules = new JsonArray();
			for (String r : RULES) {
				rules.add(r);
			}
			o.add("_rules", rules);
			try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
				GSON.toJson(o, w);
			}
		} catch (IOException e) {
			CraftingsControl.LOGGER.warn("Nao foi possivel criar {}", file, e);
		}
		return off;
	}

	private static final List<String> RULES = List.of("recolor", "slab_to_block", "stairs_6", "stair_to_block",
			"pane_to_glass", "clay", "quartz", "bricks", "wool_string", "piston", "carpet_white", "carpet_wool",
			"wall_to_block", "strip_log", "strip_wood", "dropper_dispenser", "dispenser_dropper", "melon", "blue_ice",
			"packed_ice", "sticks_planks", "door_planks", "button_planks", "buttons_4", "trapdoor_planks",
			"sign_planks", "hanging_sign");

	// ------------------------------------------------------------------ geracao

	public static Result generate(RegistryAccess registries, List<RecipeHolder<?>> pristine, Set<String> userReplaced) {
		Ctx c = new Ctx(registries, pristine, userReplaced, loadDisabled());
		if (c.off.contains("*")) {
			return new Result(List.of(), Set.of());
		}
		try {
			c.run();
		} catch (RuntimeException e) {
			CraftingsControl.LOGGER.error("Falha ao gerar receitas pre-prontas", e);
		}
		CraftingsControl.LOGGER.info("Receitas pre-prontas ativas: {}", c.gens.size());
		return new Result(c.gens, c.replaced);
	}

	private static final class Ctx {
		final RegistryAccess registries;
		final RegistryOps<JsonElement> ops;
		final List<RecipeHolder<?>> pristine;
		final Set<String> userReplaced;
		final Set<String> off;
		final Set<String> items = new TreeSet<>();
		final List<Gen> gens = new ArrayList<>();
		final Set<String> replaced = new HashSet<>();
		final Set<String> usedIds = new HashSet<>();

		Ctx(RegistryAccess registries, List<RecipeHolder<?>> pristine, Set<String> userReplaced, Set<String> off) {
			this.registries = registries;
			this.ops = registries.createSerializationContext(JsonOps.INSTANCE);
			this.pristine = pristine;
			this.userReplaced = userReplaced;
			this.off = off;
			for (Identifier id : BuiltInRegistries.ITEM.keySet()) {
				items.add(id.toString());
			}
			items.remove("minecraft:air");
		}

		boolean on(String rule) {
			return !off.contains(rule);
		}

		boolean has(String id) {
			return items.contains(id);
		}

		// ---- montagem do JSON

		static JsonElement ing(Object o) {
			if (o instanceof List<?> list) {
				JsonArray arr = new JsonArray();
				for (Object x : list) {
					arr.add(String.valueOf(x));
				}
				return arr;
			}
			return new com.google.gson.JsonPrimitive(String.valueOf(o));
		}

		static JsonObject base(String type, String result, int count) {
			JsonObject j = new JsonObject();
			j.addProperty("type", type);
			j.addProperty("category", "misc");
			JsonObject r = new JsonObject();
			r.addProperty("id", result);
			r.addProperty("count", count);
			j.add("result", r);
			return j;
		}

		static JsonObject shapeless(String result, int count, Object... ingredients) {
			JsonObject j = base("minecraft:crafting_shapeless", result, count);
			JsonArray arr = new JsonArray();
			for (Object o : ingredients) {
				arr.add(ing(o));
			}
			j.add("ingredients", arr);
			return j;
		}

		static JsonObject shaped(String result, int count, List<String> pattern, Map<String, Object> key) {
			JsonObject j = base("minecraft:crafting_shaped", result, count);
			JsonArray p = new JsonArray();
			pattern.forEach(p::add);
			j.add("pattern", p);
			JsonObject k = new JsonObject();
			key.forEach((s, o) -> k.add(s, ing(o)));
			j.add("key", k);
			return j;
		}

		void add(String rule, String name, JsonObject json, String unlock) {
			String path = PATH_PREFIX + rule + "/" + name.replaceAll("[^a-z0-9_./-]", "_");
			if (!usedIds.add(path)) {
				return;
			}
			try {
				Optional<Recipe<?>> recipe = Recipe.CODEC.parse(ops, json).result();
				if (recipe.isEmpty()) {
					CraftingsControl.LOGGER.debug("Preset {} invalido: {}", path, json);
					return;
				}
				ResourceKey<Recipe<?>> key = ResourceKey.create(Registries.RECIPE, CraftingsControl.id(path));
				gens.add(new Gen(new RecipeHolder<>(key, recipe.get()), unlock));
			} catch (RuntimeException e) {
				CraftingsControl.LOGGER.debug("Preset {} falhou", path, e);
			}
		}

		// ---- regras

		void run() {
			recolor();
			family("slab_to_block", "_slab", null, List.of("planks", "base", "s", "block", "bricks"), 2, 1);
			family("stair_to_block", "_stairs", null, List.of("planks", "base", "s", "block", "bricks"), 1, 1);
			family("wall_to_block", "_wall", null, List.of("base", "s", "block", "bricks"), 1, 1);
			family("pane_to_glass", "_pane", null, List.of("base"), 8, 3);
			family("door_planks", "_door", null, List.of("planks", "ingot", "base"), 1, 6);
			family("trapdoor_planks", "_trapdoor", null, List.of("planks", "ingot", "base"), 1, 3);
			family("button_planks", "_button", null, List.of("planks", "base"), 1, 1);
			family("sign_planks", "_sign", "_hanging_sign", List.of("planks"), 1, 2);
			family("hanging_sign", "_hanging_sign", null, List.of("stripped"), 1, 1);
			overrides("stairs_6", "_stairs", 4, 6);
			overrides("buttons_4", "_button", 1, 4);
			stripping();
			simple();
			wool();
		}

		void simple() {
			one("clay", "minecraft:clay", "minecraft:clay_ball", 4);
			one("quartz", "minecraft:quartz_block", "minecraft:quartz", 4);
			one("bricks", "minecraft:bricks", "minecraft:brick", 4);
			one("piston", "minecraft:sticky_piston", "minecraft:piston", 1);
			one("dispenser_dropper", "minecraft:dispenser", "minecraft:dropper", 1);
			one("melon", "minecraft:melon", "minecraft:melon_slice", 9);
			one("blue_ice", "minecraft:blue_ice", "minecraft:packed_ice", 9);
			one("packed_ice", "minecraft:packed_ice", "minecraft:ice", 9);
			if (on("dropper_dispenser") && has("minecraft:dropper") && has("minecraft:bow") && has("minecraft:dispenser")) {
				add("dropper_dispenser", "dispenser", shapeless("minecraft:dispenser", 1, "minecraft:dropper", "minecraft:bow"), "minecraft:dropper");
			}
			if (on("sticks_planks") && has("minecraft:stick") && has("minecraft:oak_planks")) {
				add("sticks_planks", "oak_planks", shaped("minecraft:oak_planks", 1, List.of("S", "S"), Map.of("S", "minecraft:stick")), "minecraft:stick");
			}
		}

		void one(String rule, String in, String out, int count) {
			if (on(rule) && has(in) && has(out)) {
				add(rule, out.replace(':', '_') + "_from_" + in.replace(':', '_'), shapeless(out, count, in), in);
			}
		}

		void wool() {
			for (String color : COLORS) {
				String wool = "minecraft:" + color + "_wool";
				String carpet = "minecraft:" + color + "_carpet";
				if (on("wool_string") && has(wool) && has("minecraft:string")) {
					add("wool_string", color, shapeless("minecraft:string", 4, wool), wool);
				}
				if (on("carpet_wool") && has(wool) && has(carpet)) {
					add("carpet_wool", color, shaped(wool, 2, List.of("CCC"), Map.of("C", carpet)), carpet);
				}
			}
			if (on("carpet_white") && has("minecraft:white_carpet")) {
				List<String> others = new ArrayList<>();
				for (String color : COLORS) {
					if (!color.equals("white") && has("minecraft:" + color + "_carpet")) {
						others.add("minecraft:" + color + "_carpet");
					}
				}
				if (!others.isEmpty()) {
					add("carpet_white", "white", shapeless("minecraft:white_carpet", 1, others), String.join(",", others));
				}
			}
		}

		/** Recolorir: item colorido + tinta -> item na cor da tinta. */
		void recolor() {
			if (!on("recolor")) {
				return;
			}
			String[] families = {"concrete", "concrete_powder", "terracotta", "stained_glass", "stained_glass_pane", "candle", "banner"};
			for (String family : families) {
				for (String target : COLORS) {
					String result = "minecraft:" + target + "_" + family;
					String dye = "minecraft:" + target + "_dye";
					if (!has(result) || !has(dye)) {
						continue;
					}
					List<String> others = new ArrayList<>();
					for (String c : COLORS) {
						String id = "minecraft:" + c + "_" + family;
						if (!c.equals(target) && has(id)) {
							others.add(id);
						}
					}
					if (!others.isEmpty()) {
						add("recolor", family + "/" + target, shapeless(result, 1, others, dye), String.join(",", others));
					}
				}
			}
		}

		void stripping() {
			for (String id : items) {
				int colon = id.indexOf(':');
				String ns = id.substring(0, colon);
				String path = id.substring(colon + 1);
				if (path.startsWith("stripped_") || !has(ns + ":stripped_" + path)) {
					continue;
				}
				boolean wood = path.endsWith("_wood") || path.endsWith("_hyphae");
				boolean log = path.endsWith("_log") || path.endsWith("_stem") || path.endsWith("_block");
				String rule = wood ? "strip_wood" : log ? "strip_log" : null;
				if (rule != null && on(rule)) {
					add(rule, ns + "_" + path, shapeless(ns + ":stripped_" + path, 1, "#minecraft:axes", id), id);
				}
			}
		}

		/** Item "forma" -> bloco base, para qualquer namespace (vanilla ou mod). */
		void family(String rule, String suffix, String exclude, List<String> kinds, int copies, int out) {
			if (!on(rule)) {
				return;
			}
			for (String id : items) {
				int colon = id.indexOf(':');
				String ns = id.substring(0, colon);
				String path = id.substring(colon + 1);
				if (!path.endsWith(suffix) || (exclude != null && path.endsWith(exclude))) {
					continue;
				}
				String base = path.substring(0, path.length() - suffix.length());
				if (base.isEmpty()) {
					continue;
				}
				String target = null;
				search:
				for (String kind : kinds) {
					for (String cand : candidates(kind, base)) {
						if (has(ns + ":" + cand)) {
							target = ns + ":" + cand;
							break search;
						}
					}
				}
				if (target == null || target.equals(id)) {
					continue;
				}
				Object[] ingredients = new Object[copies];
				java.util.Arrays.fill(ingredients, id);
				add(rule, ns + "_" + path, shapeless(target, out, ingredients), id);
			}
		}

		static List<String> candidates(String kind, String base) {
			return switch (kind) {
				case "planks" -> List.of(base + "_planks");
				case "ingot" -> List.of(base + "_ingot");
				case "base" -> List.of(base);
				case "s" -> List.of(base + "s");
				case "block" -> List.of(base + "_block");
				case "bricks" -> List.of(base + "_bricks");
				case "stripped" -> List.of("stripped_" + base + "_log", "stripped_" + base + "_stem",
						"stripped_" + base + "_block", "stripped_" + base + "_wood");
				default -> List.of();
			};
		}

		/** Copia receitas existentes mudando a quantidade do resultado (ex.: escadas 4 -> 6). */
		void overrides(String rule, String suffix, int from, int to) {
			if (!on(rule)) {
				return;
			}
			for (RecipeHolder<?> holder : pristine) {
				String origin = holder.id().identifier().toString();
				if (userReplaced.contains(origin) || replaced.contains(origin)) {
					continue;
				}
				try {
					Optional<JsonElement> encoded = Recipe.CODEC.encodeStart(ops, holder.value()).result();
					if (encoded.isEmpty() || !encoded.get().isJsonObject()) {
						continue;
					}
					JsonObject json = encoded.get().getAsJsonObject();
					String type = json.has("type") ? json.get("type").getAsString() : "";
					if (!type.equals("minecraft:crafting_shaped") && !type.equals("minecraft:crafting_shapeless")) {
						continue;
					}
					if (!json.has("result") || !json.get("result").isJsonObject()) {
						continue;
					}
					JsonObject result = json.getAsJsonObject("result");
					if (!result.has("id") || !result.get("id").getAsString().endsWith(suffix)) {
						continue;
					}
					int count = result.has("count") ? result.get("count").getAsInt() : 1;
					if (count != from) {
						continue;
					}
					result.addProperty("count", to);
					int before = gens.size();
					add(rule, origin, json, firstIngredient(json));
					if (gens.size() > before) {
						replaced.add(origin);
					}
				} catch (RuntimeException e) {
					CraftingsControl.LOGGER.debug("Override {} falhou", origin, e);
				}
			}
		}

		static String firstIngredient(JsonObject json) {
			JsonElement first = null;
			if (json.has("ingredients") && json.get("ingredients").isJsonArray() && !json.getAsJsonArray("ingredients").isEmpty()) {
				first = json.getAsJsonArray("ingredients").get(0);
			} else if (json.has("key") && json.get("key").isJsonObject()) {
				first = json.getAsJsonObject("key").entrySet().stream().findFirst().map(Map.Entry::getValue).orElse(null);
			}
			if (first == null) {
				return "";
			}
			if (first.isJsonPrimitive()) {
				return first.getAsString();
			}
			if (first.isJsonArray()) {
				List<String> parts = new ArrayList<>();
				first.getAsJsonArray().forEach(e -> parts.add(e.getAsString()));
				return String.join(",", parts);
			}
			return "";
		}
	}
}
