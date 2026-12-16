package com.craftingscontrol.recipe;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
import org.jspecify.annotations.Nullable;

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
	/** {@code enabled=false}: o jogador desligou esta receita (continua listada, mas nao vale no jogo). */
	private static final String CLEANING_NAME = "all";

	/** Min./Max. de crafts de uma pre-pronta que escala (so a de limpar flechas); {@code null} se nao escala. */
	public static int @Nullable [] range(String recipeId) {
		return recipeId.equals(CraftingsControl.id(PATH_PREFIX + "arrow_cleaning/" + CLEANING_NAME).toString()) ? new int[] {1, 16} : null;
	}

	public record Gen(RecipeHolder<?> holder, String unlock, boolean enabled) {
	}

	public record Result(List<Gen> recipes, Set<String> replaced) {
	}

	/** Versao do presets.json. A 2 liga as receitas de stripped (o machado agora so perde durabilidade). */
	private static final int CONFIG_VERSION = 2;
	private static final Set<String> STRIP_RULES = Set.of("strip_log", "strip_wood");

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

	/** Regras desligadas ({@code "*"} = todas) e ids de receitas pre-prontas desligadas uma a uma. */
	private record Config(Set<String> rules, Set<String> recipes) {
	}

	private static final List<String> RULES = List.of("arrow_cleaning", "recolor", "slab_to_block", "stairs_6", "stair_to_block",
			"pane_to_glass", "clay", "quartz", "bricks", "wool_string", "piston", "carpet_white", "carpet_wool",
			"wall_to_block", "strip_log", "strip_wood", "dropper_dispenser", "dispenser_dropper", "melon", "blue_ice",
			"packed_ice", "sticks_planks", "door_planks", "button_planks", "buttons_4", "trapdoor_planks",
			"sign_planks", "hanging_sign", "split_cooking", "melt_ingots", "raw_blocks", "horse_armor", "nautilus_armor",
			"logs_chest", "logs_sticks", "tag_ingredients", "split_ingredients", GrindstoneRecipes.DISENCHANT_RULE, com.craftingscontrol.fletching.FletchingRecipes.RULE);

	/** Material do item -> lingote que ele rende ao ser derretido (ferramentas e armaduras). */
	private static final String[][] MELT_MATERIALS = {{"iron", "minecraft:iron_ingot", ""},
			{"golden", "minecraft:gold_ingot", ""}, {"copper", "minecraft:copper_ingot", ""}, {"diamond", "minecraft:diamond", ""},
			{"netherite", "minecraft:netherite_scrap", "1"}};
	/** Parte -> quantidade de lingotes devolvidos ao derreter. */
	private static final Map<String, Integer> MELT_PARTS = new LinkedHashMap<>();

	static {
		for (String tool : new String[] {"axe", "pickaxe", "shovel", "sword", "hoe", "spear"}) {
			MELT_PARTS.put(tool, 1);
		}
		MELT_PARTS.put("boots", 2);
		MELT_PARTS.put("helmet", 2);
		MELT_PARTS.put("leggings", 3);
		MELT_PARTS.put("horse_armor", 3);
		MELT_PARTS.put("nautilus_armor", 3);
		MELT_PARTS.put("chestplate", 4);
	}

	private record Melt(String ingot, int count) {
	}

	/** Estado de uma regra para outras classes (ex.: receita embutida da grindstone). */
	public static boolean isRecipeEnabled(String rule, String recipeId) {
		Config config = loadConfig();
		return !config.rules().contains("*") && !config.rules().contains(rule) && !config.recipes().contains(recipeId);
	}

	private static synchronized Config loadConfig() {
		Path file = configFile();
		Set<String> rules = new HashSet<>();
		Set<String> recipes = new HashSet<>();
		boolean stale = true; // arquivo novo ou de versao antiga: regrava
		if (Files.isRegularFile(file)) {
			try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				if (JsonParser.parseReader(reader) instanceof JsonObject o) {
					if (o.has("enabled") && !o.get("enabled").getAsBoolean()) {
						rules.add("*");
					}
					readStrings(o, "disabled", rules);
					readStrings(o, "disabled_recipes", recipes);
					stale = (o.has("version") ? o.get("version").getAsInt() : 1) < CONFIG_VERSION;
					if (stale) {
						rules.removeAll(STRIP_RULES);
					}
				}
			} catch (IOException | RuntimeException e) {
				CraftingsControl.LOGGER.warn("Nao foi possivel ler {}", file, e);
				return new Config(rules, recipes);
			}
		}
		Config config = new Config(rules, recipes);
		if (stale) {
			writeConfig(config);
		}
		return config;
	}

	private static void readStrings(JsonObject o, String key, Set<String> into) {
		if (o.has(key) && o.get(key).isJsonArray()) {
			o.getAsJsonArray(key).forEach(e -> into.add(e.getAsString()));
		}
	}

	private static void writeConfig(Config config) {
		Path file = configFile();
		try {
			Files.createDirectories(file.getParent());
			JsonObject o = new JsonObject();
			o.addProperty("_info", "enabled=false desliga todas as receitas pre-prontas. Coloque o nome de uma regra em 'disabled' para desliga-la; 'disabled_recipes' guarda as receitas desligadas na lista do jogo.");
			o.addProperty("version", CONFIG_VERSION);
			o.addProperty("enabled", !config.rules().contains("*"));
			o.add("disabled", sortedArray(config.rules().stream().filter(r -> !r.equals("*"))));
			o.add("disabled_recipes", sortedArray(config.recipes().stream()));
			JsonArray rules = new JsonArray();
			RULES.forEach(rules::add);
			o.add("_rules", rules);
			try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
				GSON.toJson(o, w);
			}
		} catch (IOException e) {
			CraftingsControl.LOGGER.warn("Nao foi possivel salvar {}", file, e);
		}
	}

	private static JsonArray sortedArray(java.util.stream.Stream<String> values) {
		JsonArray arr = new JsonArray();
		values.sorted().forEach(arr::add);
		return arr;
	}

	/** Liga ou desliga uma receita pre-pronta pelo id completo ({@code craftings_control:preset/...}). */
	public static synchronized void setRecipeEnabled(String recipeId, boolean enabled) {
		Config config = loadConfig();
		if (enabled ? config.recipes().remove(recipeId) : config.recipes().add(recipeId)) {
			writeConfig(config);
		}
	}

	// ------------------------------------------------------------------ geracao

	public static Result generate(RegistryAccess registries, List<RecipeHolder<?>> pristine, Set<String> userReplaced) {
		Ctx c = new Ctx(registries, pristine, userReplaced, loadConfig());
		if (c.config.rules().contains("*")) {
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
		final Config config;
		final Set<String> items = new TreeSet<>();
		final List<Gen> gens = new ArrayList<>();
		final Set<String> replaced = new HashSet<>();
		final Set<String> usedIds = new HashSet<>();

		Ctx(RegistryAccess registries, List<RecipeHolder<?>> pristine, Set<String> userReplaced, Config config) {
			this.registries = registries;
			this.ops = registries.createSerializationContext(JsonOps.INSTANCE);
			this.pristine = pristine;
			this.userReplaced = userReplaced;
			this.config = config;
			for (Identifier id : BuiltInRegistries.ITEM.keySet()) {
				items.add(id.toString());
			}
			items.remove("minecraft:air");
		}

		boolean on(String rule) {
			return !config.rules().contains(rule);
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
				RecipeBuilder.ensureGroup(json);
				Optional<Recipe<?>> recipe = Recipe.CODEC.parse(ops, json).result();
				if (recipe.isEmpty()) {
					CraftingsControl.LOGGER.debug("Preset {} invalido: {}", path, json);
					return;
				}
				ResourceKey<Recipe<?>> key = ResourceKey.create(Registries.RECIPE, CraftingsControl.id(path));
				gens.add(new Gen(new RecipeHolder<>(key, recipe.get()), unlock, !config.recipes().contains(key.identifier().toString())));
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
			splitCooking();
			tagAndSplit();
			rawBlocks();
			mountArmor();
			logs();
			stripping();
			simple();
			wool();
			arrowCleaning();
		}

		void arrowCleaning() {
			if (!on("arrow_cleaning") || !has("minecraft:water_bucket") || !has("minecraft:tipped_arrow")
					|| !has("minecraft:spectral_arrow") || !has("minecraft:arrow")) {
				return;
			}
			// uma receita so: balde de agua + flechas; o Min./Max. (1 a 16) faz o resto (ver range)
			add("arrow_cleaning", CLEANING_NAME, shapeless("minecraft:arrow", 1, "minecraft:water_bucket", "#minecraft:arrows"), "minecraft:tipped_arrow");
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
				add("carpet_white", "white", shapeless("minecraft:white_carpet", 1, "#minecraft:wool_carpets"), "#minecraft:wool_carpets");
			}
		}

		/** Recolorir: qualquer item da familia (pela tag) + tinta -> item na cor da tinta. */
		void recolor() {
			if (!on("recolor")) {
				return;
			}
			// familia -> tag com todas as cores
			Map<String, String> families = new LinkedHashMap<>();
			families.put("concrete", "#minecraft:concrete");
			families.put("concrete_powder", "#minecraft:concrete_powders");
			families.put("terracotta", "#minecraft:terracotta");
			families.put("stained_glass", "#c:glass_blocks/cheap"); // vidro comum e colorido, sem o fosco (tinted)
			families.put("stained_glass_pane", "#c:glass_panes");
			families.put("candle", "#minecraft:candles");
			families.put("banner", "#minecraft:banners");
			families.put("harness", "#minecraft:harnesses");
			Map<String, List<String>> vanillaDye = vanillaDyeRecipes();
			families.forEach((family, tag) -> {
				for (String target : COLORS) {
					String result = "minecraft:" + target + "_" + family;
					String dye = "minecraft:" + target + "_dye";
					if (has(result) && has(dye)) {
						int before = gens.size();
						add("recolor", family + "/" + target, shapeless(result, 1, tag, dye), tag);
						if (gens.size() > before && gens.get(gens.size() - 1).enabled()) {
							// a receita antiga do jogo (lista de itens + tinta) faz o mesmo; esconde para nao ficar duplicada
							replaced.addAll(vanillaDye.getOrDefault(result, List.of()));
						}
					}
				}
			});
		}

		/** Receitas do jogo "um item + uma tinta" (sem formato), por id do resultado. */
		Map<String, List<String>> vanillaDyeRecipes() {
			Map<String, List<String>> out = new LinkedHashMap<>();
			for (RecipeHolder<?> holder : pristine) {
				try {
					Optional<JsonElement> encoded = Recipe.CODEC.encodeStart(ops, holder.value()).result();
					if (encoded.isEmpty() || !encoded.get().isJsonObject()) {
						continue;
					}
					JsonObject json = encoded.get().getAsJsonObject();
					if (!json.has("type") || !json.get("type").getAsString().equals("minecraft:crafting_shapeless")
							|| !json.has("ingredients") || json.getAsJsonArray("ingredients").size() != 2
							|| !json.has("result") || !json.get("result").isJsonObject()) {
						continue;
					}
					boolean dye = false;
					for (JsonElement e : json.getAsJsonArray("ingredients")) {
						if (e.isJsonPrimitive() && e.getAsString().startsWith("minecraft:") && e.getAsString().endsWith("_dye")) {
							dye = true;
						}
					}
					if (dye) {
						out.computeIfAbsent(json.getAsJsonObject("result").get("id").getAsString(), k -> new ArrayList<>())
								.add(holder.id().identifier().toString());
					}
				} catch (RuntimeException e) {
					// receita que nao codifica: ignora
				}
			}
			return out;
		}

		/** Tags usadas no lugar de listas de itens (so estas; as demais listas viram uma receita por item). */
		static final List<String> TAG_CANDIDATES = List.of("minecraft:wool", "minecraft:wool_carpets", "minecraft:beds",
				"minecraft:coals", "minecraft:copper", "minecraft:sands", "minecraft:harnesses", "minecraft:terracotta",
				"minecraft:candles", "minecraft:banners", "minecraft:concrete_powders", "minecraft:planks", "minecraft:logs");

		Map<String, Set<String>> loadItemTags() {
			Map<String, Set<String>> out = new LinkedHashMap<>();
			var lookup = registries.lookupOrThrow(Registries.ITEM);
			for (String name : TAG_CANDIDATES) {
				Identifier id = Identifier.tryParse(name);
				if (id == null) {
					continue;
				}
				lookup.get(net.minecraft.tags.TagKey.create(Registries.ITEM, id)).ifPresent(set -> {
					Set<String> members = new HashSet<>();
					set.forEach(h -> members.add(BuiltInRegistries.ITEM.getKey(h.value()).toString()));
					if (!members.isEmpty()) {
						out.put("#" + name, members);
					}
				});
			}
			return out;
		}

		/** A menor tag que contem todas as alternativas (e nao e muito maior que elas), ou {@code null}. */
		static @Nullable String tagFor(JsonArray alternatives, Map<String, Set<String>> tags) {
			Set<String> wanted = new HashSet<>();
			for (JsonElement e : alternatives) {
				if (!e.isJsonPrimitive() || e.getAsString().startsWith("#")) {
					return null;
				}
				wanted.add(e.getAsString());
			}
			String best = null;
			int bestSize = Integer.MAX_VALUE;
			for (Map.Entry<String, Set<String>> tag : tags.entrySet()) {
				Set<String> members = tag.getValue();
				if (wanted.size() >= 2 && members.containsAll(wanted) && wanted.size() * 2 >= members.size() && members.size() < bestSize) {
					best = tag.getKey();
					bestSize = members.size();
				}
			}
			return best;
		}

		/** Troca listas de itens por tags no JSON (receitas com formato ou sem); {@code true} se mudou algo. */
		static boolean tagify(JsonObject json, Map<String, Set<String>> tags) {
			boolean changed = false;
			if (json.has("key") && json.get("key").isJsonObject()) {
				JsonObject key = json.getAsJsonObject("key");
				for (String k : new ArrayList<>(key.keySet())) {
					if (key.get(k).isJsonArray()) {
						String tag = tagFor(key.getAsJsonArray(k), tags);
						if (tag != null) {
							key.addProperty(k, tag);
							changed = true;
						}
					}
				}
			}
			if (json.has("ingredients") && json.get("ingredients").isJsonArray()) {
				JsonArray list = json.getAsJsonArray("ingredients");
				for (int i = 0; i < list.size(); i++) {
					if (list.get(i).isJsonArray()) {
						String tag = tagFor(list.get(i).getAsJsonArray(), tags);
						if (tag != null) {
							list.set(i, new com.google.gson.JsonPrimitive(tag));
							changed = true;
						}
					}
				}
			}
			return changed;
		}

		static int countAlternatives(JsonObject json) {
			int n = 0;
			if (json.has("key") && json.get("key").isJsonObject()) {
				for (var e : json.getAsJsonObject("key").entrySet()) {
					n += e.getValue().isJsonArray() ? 1 : 0;
				}
			}
			if (json.has("ingredients") && json.get("ingredients").isJsonArray()) {
				for (JsonElement e : json.getAsJsonArray("ingredients")) {
					n += e.isJsonArray() ? 1 : 0;
				}
			}
			return n;
		}

		/**
		 * Receitas de mesa do jogo com lista de itens num ingrediente (nao editaveis): se a lista e uma tag conhecida
		 * (la, carpetes, camas, carvao, cobre, areia...), usa a tag; senao, uma receita por item da lista.
		 */
		void tagAndSplit() {
			boolean tag = on("tag_ingredients");
			boolean split = on("split_ingredients");
			if (!tag && !split) {
				return;
			}
			Map<String, Set<String>> tags = tag ? loadItemTags() : Map.of();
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
					if (countAlternatives(json) == 0 || (json.has("result") && json.get("result").isJsonObject()
							&& json.getAsJsonObject("result").has("components"))) {
						continue; // nada a trocar, ou resultado com componentes (o editor nao guarda isso)
					}
					JsonObject copy = json.deepCopy();
					boolean changed = tag && tagify(copy, tags);
					int left = countAlternatives(copy);
					String rule;
					if (left == 0 && changed) {
						rule = "tag_ingredients";
					} else if (left == 1 && split) {
						rule = "split_ingredients";
					} else {
						continue;
					}
					addVariants(rule, origin, copy);
				} catch (RuntimeException e) {
					CraftingsControl.LOGGER.debug("Troca de lista em {} falhou", origin, e);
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
					// Ingrediente com varias opcoes (ex.: escadas que aceitam blocos diferentes): uma receita por opcao,
					// para cada uma poder ser editada (o editor guarda um item ou tag por quadrado).
					addVariants(rule, origin, json);
				} catch (RuntimeException e) {
					CraftingsControl.LOGGER.debug("Override {} falhou", origin, e);
				}
			}
		}

		/** Adiciona uma receita por alternativa de {@code json}; se alguma ficou ligada, a original some. */
		void addVariants(String rule, String origin, JsonObject json) {
			boolean anyEnabled = false;
			for (Map.Entry<String, JsonObject> variant : splitAlternatives(origin, json).entrySet()) {
				int before = gens.size();
				add(rule, variant.getKey(), variant.getValue(), firstIngredient(variant.getValue()));
				anyEnabled |= gens.size() > before && gens.get(gens.size() - 1).enabled();
			}
			if (anyEnabled) {
				replaced.add(origin);
			}
		}

		/**
		 * Receitas de fornalha/blast/smoker/fogueira cujo ingrediente aceita varios itens (ex.: ferramentas que
		 * viram pepita): uma receita por item, para cada uma poder ser editada. Ferramentas e armaduras de
		 * ferro, ouro e cobre rendem lingotes em vez de pepitas (regra "melt_ingots").
		 */
		void splitCooking() {
			boolean melt = on("melt_ingots");
			if (!on("split_cooking") && !melt) {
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
					Station station = Station.fromType(type);
					if (station == null || !station.cooking() || !json.has("ingredient")) {
						continue;
					}
					JsonElement ingredient = json.get("ingredient");
					boolean array = ingredient.isJsonArray();
					List<JsonElement> alternatives = new ArrayList<>();
					if (array) {
						ingredient.getAsJsonArray().forEach(alternatives::add);
					} else if (ingredient.isJsonPrimitive()) {
						alternatives.add(ingredient);
					}
					boolean any = false;
					for (JsonElement alt : alternatives) {
						String altId = alt.getAsString();
						JsonObject copy = json.deepCopy();
						copy.add("ingredient", alt);
						String rule = "split_cooking";
						Melt m = melt ? meltOf(altId) : null;
						if (m != null) {
							JsonObject result = new JsonObject();
							result.addProperty("id", m.ingot());
							result.addProperty("count", m.count());
							copy.add("result", result);
							rule = "melt_ingots";
							meltCovered.add(type + "|" + altId);
						} else if (!array) {
							continue;
						}
						int before = gens.size();
						add(rule, origin + "/" + altId, copy, altId);
						any |= gens.size() > before && gens.get(gens.size() - 1).enabled();
					}
					if (any) {
						replaced.add(origin);
					}
				} catch (RuntimeException e) {
					CraftingsControl.LOGGER.debug("Divisao de {} falhou", origin, e);
				}
			}
			if (melt) {
				meltExtras();
			}
		}

		final Set<String> meltCovered = new HashSet<>();

		/** Lingote e quantidade que o item rende ao ser derretido, ou {@code null} se nao for ferramenta/armadura da tabela. */
		@Nullable Melt meltOf(String itemId) {
			for (String[] material : MELT_MATERIALS) {
				for (Map.Entry<String, Integer> part : MELT_PARTS.entrySet()) {
					if (itemId.equals("minecraft:" + material[0] + "_" + part.getKey()) && has(material[1])) {
						return new Melt(material[1], material[2].isEmpty() ? part.getValue() : Integer.parseInt(material[2]));
					}
				}
			}
			return null;
		}

		/** Itens da tabela que o jogo nao derrete (ex.: armadura de nautilus): cria a receita do zero. */
		void meltExtras() {
			for (String type : new String[] {"minecraft:smelting", "minecraft:blasting"}) {
				for (String[] material : MELT_MATERIALS) {
					for (Map.Entry<String, Integer> part : MELT_PARTS.entrySet()) {
						String item = "minecraft:" + material[0] + "_" + part.getKey();
						String ingot = material[1];
						if (!has(item) || !has(ingot) || meltCovered.contains(type + "|" + item)) {
							continue;
						}
						add("melt_ingots", type.substring(type.indexOf(':') + 1) + "/" + item.replace(':', '_'),
								cooking(type, item, ingot, material[2].isEmpty() ? part.getValue() : Integer.parseInt(material[2]), 0.1, type.endsWith("smelting") ? 200 : 100), item);
					}
				}
			}
		}

		static JsonObject cooking(String type, String in, String out, int count, double xp, int ticks) {
			JsonObject j = new JsonObject();
			j.addProperty("type", type);
			j.addProperty("category", "misc");
			j.addProperty("ingredient", in);
			JsonObject r = new JsonObject();
			r.addProperty("id", out);
			r.addProperty("count", count);
			j.add("result", r);
			j.addProperty("experience", xp);
			j.addProperty("cookingtime", ticks);
			j.addProperty("cooking_time", ticks);
			return j;
		}

		/** Bloco de minerio bruto -> 9 lingotes, levando 9x mais tempo que o minerio bruto. */
		void rawBlocks() {
			if (!on("raw_blocks")) {
				return;
			}
			String[][] ores = {{"iron", "0.7"}, {"copper", "0.7"}, {"gold", "1.0"}};
			for (String[] ore : ores) {
				String block = "minecraft:raw_" + ore[0] + "_block";
				String ingot = "minecraft:" + ore[0] + "_ingot";
				if (!has(block) || !has(ingot)) {
					continue;
				}
				double xp = Double.parseDouble(ore[1]) * 9;
				add("raw_blocks", "smelting/" + ore[0], cooking("minecraft:smelting", block, ingot, 9, xp, 200 * 9), block);
				add("raw_blocks", "blasting/" + ore[0], cooking("minecraft:blasting", block, ingot, 9, xp, 100 * 9), block);
			}
		}

		/** Armaduras de cavalo e de nautilus feitas com lingotes (o jogo so as da como saque). */
		void mountArmor() {
			Set<String> crafted = null;
			for (String[] material : MELT_MATERIALS) {
				String ingot = material[1];
				if (!material[2].isEmpty()) {
					continue; // netherite: a armadura ja existe (ferraria)
				}
				for (String kind : new String[] {"horse_armor", "nautilus_armor"}) {
					String rule = kind;
					String item = "minecraft:" + material[0] + "_" + kind;
					if (!on(rule) || !has(item) || !has(ingot)) {
						continue;
					}
					if (crafted == null) {
						crafted = craftedItems();
					}
					if (crafted.contains(item)) {
						continue; // o jogo (ou outro mod) ja tem receita para ele
					}
					List<String> pattern = kind.equals("horse_armor") ? List.of("I I", "III", "I I") : List.of("  I", "III", "III");
					add(rule, material[0], shaped(item, 1, pattern, Map.of("I", ingot)), ingot);
				}
			}
		}

		/** Ids dos itens que alguma receita de mesa do jogo ja produz. */
		Set<String> craftedItems() {
			Set<String> out = new HashSet<>();
			for (RecipeHolder<?> holder : pristine) {
				try {
					Optional<JsonElement> encoded = Recipe.CODEC.encodeStart(ops, holder.value()).result();
					if (encoded.isPresent() && encoded.get().isJsonObject() && encoded.get().getAsJsonObject().has("result")
							&& encoded.get().getAsJsonObject().get("result").isJsonObject()
							&& encoded.get().getAsJsonObject().getAsJsonObject("result").has("id")) {
						out.add(encoded.get().getAsJsonObject().getAsJsonObject("result").get("id").getAsString());
					}
				} catch (RuntimeException e) {
					// receita que nao codifica: ignora
				}
			}
			return out;
		}

		/** Toras: 8 em anel rendem 4 baus; 2 em coluna rendem 16 gravetos. */
		void logs() {
			if (on("logs_chest") && has("minecraft:chest")) {
				add("logs_chest", "chest", shaped("minecraft:chest", 4, List.of("LLL", "L L", "LLL"), Map.of("L", "#minecraft:logs")),
						"#minecraft:logs");
			}
			if (on("logs_sticks") && has("minecraft:stick")) {
				add("logs_sticks", "stick", shaped("minecraft:stick", 16, List.of("L", "L"), Map.of("L", "#minecraft:logs")),
						"#minecraft:logs");
			}
		}

		/**
		 * Se a receita tem exatamente um ingrediente com alternativas, devolve uma copia por alternativa
		 * (nome -> JSON); senao, so a propria receita.
		 */
		static Map<String, JsonObject> splitAlternatives(String name, JsonObject json) {
			Map<String, JsonObject> out = new LinkedHashMap<>();
			JsonArray alternatives = null;
			int slots = 0;
			if (json.has("ingredient") && json.get("ingredient").isJsonArray()) {
				alternatives = json.getAsJsonArray("ingredient");
				slots = 1;
			} else if (json.has("key") && json.get("key").isJsonObject()) {
				for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("key").entrySet()) {
					if (e.getValue().isJsonArray()) {
						alternatives = e.getValue().getAsJsonArray();
						slots++;
					}
				}
			} else if (json.has("ingredients") && json.get("ingredients").isJsonArray()) {
				for (JsonElement e : json.getAsJsonArray("ingredients")) {
					if (e.isJsonArray()) {
						alternatives = e.getAsJsonArray();
						slots++;
					}
				}
			}
			if (slots != 1 || alternatives.size() > 64) {
				out.put(name, json);
				return out;
			}
			for (JsonElement alt : alternatives) {
				JsonObject copy = json.deepCopy();
				if (copy.has("ingredient")) {
					copy.add("ingredient", alt);
				} else if (copy.has("key")) {
					JsonObject key = copy.getAsJsonObject("key");
					for (String symbol : new ArrayList<>(key.keySet())) {
						if (key.get(symbol).isJsonArray()) {
							key.add(symbol, alt);
						}
					}
				} else {
					JsonArray ingredients = copy.getAsJsonArray("ingredients");
					for (int i = 0; i < ingredients.size(); i++) {
						if (ingredients.get(i).isJsonArray()) {
							ingredients.set(i, alt);
						}
					}
				}
				out.put(name + "/" + alt.getAsString(), copy);
			}
			return out;
		}

		static String firstIngredient(JsonObject json) {
			JsonElement first = null;
			if (json.has("ingredient")) {
				first = json.get("ingredient");
			} else if (json.has("ingredients") && json.get("ingredients").isJsonArray() && !json.getAsJsonArray("ingredients").isEmpty()) {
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
