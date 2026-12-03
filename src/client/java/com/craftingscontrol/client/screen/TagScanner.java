package com.craftingscontrol.client.screen;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import com.craftingscontrol.CraftingsControl;

/**
 * Le as tags de itens ({@code data/<ns>/tags/item/**.json}) direto dos arquivos do Minecraft e dos mods.
 *
 * <p>Serve para quando nao ha mundo carregado (ex.: tela do Mod Menu no menu inicial), porque as tags
 * "de verdade" so existem dentro de um mundo. Tags de datapacks do mundo aparecem quando um mundo esta aberto.
 */
final class TagScanner {
	private static Map<String, List<String>> cache;

	private TagScanner() {
	}

	/** tag ("ns:path") -> ids dos itens que ela engloba (ja resolvendo tags dentro de tags). */
	static synchronized Map<String, List<String>> scan() {
		if (cache == null) {
			try {
				cache = doScan();
			} catch (RuntimeException e) {
				CraftingsControl.LOGGER.warn("Nao foi possivel ler as tags de itens", e);
				cache = Map.of();
			}
		}
		return cache;
	}

	private static Map<String, List<String>> doScan() {
		// tag -> entradas cruas ("ns:item" ou "#ns:tag")
		Map<String, List<String>> raw = new LinkedHashMap<>();
		for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
			for (Path root : mod.getRootPaths()) {
				Path data = root.resolve("data");
				if (!Files.isDirectory(data)) {
					continue;
				}
				try (DirectoryStream<Path> namespaces = Files.newDirectoryStream(data)) {
					for (Path nsDir : namespaces) {
						readNamespace(nsDir, raw);
					}
				} catch (IOException | RuntimeException e) {
					// um mod com estrutura estranha nao pode quebrar a busca
				}
			}
		}

		Map<String, List<String>> resolved = new LinkedHashMap<>();
		for (String tag : raw.keySet()) {
			Set<String> items = new LinkedHashSet<>();
			resolve(tag, raw, items, new HashSet<>());
			if (!items.isEmpty()) {
				resolved.put(tag, new ArrayList<>(items));
			}
		}
		return resolved;
	}

	private static void readNamespace(Path nsDir, Map<String, List<String>> raw) throws IOException {
		Path fileName = nsDir.getFileName();
		if (fileName == null) {
			return;
		}
		String namespace = fileName.toString().replace("/", "");
		Path tagDir = nsDir.resolve("tags").resolve("item");
		if (!Files.isDirectory(tagDir)) {
			return;
		}
		try (Stream<Path> files = Files.walk(tagDir)) {
			for (Path file : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".json"))::iterator) {
				String relative = tagDir.relativize(file).toString().replace('\\', '/');
				String path = relative.substring(0, relative.length() - ".json".length());
				String tagId = namespace + ":" + path;
				try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
					JsonElement root = JsonParser.parseReader(reader);
					if (!root.isJsonObject() || !root.getAsJsonObject().has("values")) {
						continue;
					}
					List<String> list = raw.computeIfAbsent(tagId, k -> new ArrayList<>());
					for (JsonElement value : root.getAsJsonObject().getAsJsonArray("values")) {
						if (value.isJsonPrimitive()) {
							list.add(value.getAsString());
						} else if (value.isJsonObject()) {
							JsonObject o = value.getAsJsonObject();
							if (o.has("id")) {
								list.add(o.get("id").getAsString());
							}
						}
					}
				} catch (IOException | RuntimeException e) {
					// arquivo invalido: ignora
				}
			}
		}
	}

	private static void resolve(String tag, Map<String, List<String>> raw, Set<String> out, Set<String> visiting) {
		if (!visiting.add(tag)) {
			return;
		}
		List<String> entries = raw.get(tag);
		if (entries != null) {
			for (String entry : entries) {
				if (entry.startsWith("#")) {
					resolve(entry.substring(1), raw, out, visiting);
				} else {
					Identifier id = Identifier.tryParse(entry);
					if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
						out.add(id.toString());
					}
				}
			}
		}
		visiting.remove(tag);
	}
}
