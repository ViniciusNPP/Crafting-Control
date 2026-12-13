package com.craftingscontrol.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.craftingscontrol.recipe.CustomRecipe;
import com.craftingscontrol.recipe.RecipeStore;

/**
 * Le o texto do comando:
 * <pre>/craftingscontrol set [shaped|shapeless] a, b, c, d, e, f, g, h, i create item [quantidade] [nome]</pre>
 * onde cada um de a..i e um item, uma tag (#...) ou {@code null}, linha por linha.
 */
public final class SetCommandParser {
	private static final Pattern CREATE = Pattern.compile("\\s+create\\s+", Pattern.CASE_INSENSITIVE);

	/** Erro de sintaxe com uma chave de traducao e um argumento. */
	public static final class SyntaxError extends Exception {
		private final String key;
		private final String arg;

		public SyntaxError(String key, String arg) {
			super(key + " " + arg);
			this.key = key;
			this.arg = arg;
		}

		public String key() {
			return key;
		}

		public String arg() {
			return arg;
		}
	}

	private SetCommandParser() {
	}

	public static CustomRecipe parse(String input) throws SyntaxError {
		String s = input.trim();
		boolean shapeless = false;
		String lower = s.toLowerCase(Locale.ROOT);
		if (lower.startsWith("shapeless ")) {
			shapeless = true;
			s = s.substring("shapeless ".length()).trim();
		} else if (lower.startsWith("shaped ")) {
			s = s.substring("shaped ".length()).trim();
		}

		// usa o ULTIMO " create " para separar a grade do resultado
		Matcher m = CREATE.matcher(s);
		int start = -1;
		int end = -1;
		while (m.find()) {
			start = m.start();
			end = m.end();
		}
		if (start < 0) {
			throw new SyntaxError("craftings_control.command.error.missing_create", "");
		}
		String gridPart = s.substring(0, start);
		String resultPart = s.substring(end).trim();

		String[] raw = gridPart.split(",", -1);
		if (raw.length > CustomRecipe.SIZE || (!shapeless && raw.length != CustomRecipe.SIZE)) {
			throw new SyntaxError("craftings_control.command.error.grid_size", String.valueOf(raw.length));
		}
		List<String> cells = new ArrayList<>();
		for (String r : raw) {
			cells.add(normalizeCell(r));
		}
		while (cells.size() < CustomRecipe.SIZE) {
			cells.add("");
		}

		String[] tokens = resultPart.split("\\s+", 3);
		if (tokens.length == 0 || tokens[0].isEmpty()) {
			throw new SyntaxError("craftings_control.command.error.missing_result", "");
		}
		String result = normalizeCell(tokens[0]);
		if (result.isEmpty() || CustomRecipe.isTag(result)) {
			throw new SyntaxError("craftings_control.command.error.bad_result", tokens[0]);
		}
		int count = 1;
		if (tokens.length >= 2) {
			try {
				count = Integer.parseInt(tokens[1]);
			} catch (NumberFormatException e) {
				throw new SyntaxError("craftings_control.command.error.bad_count", tokens[1]);
			}
			if (count < 1 || count > 99) {
				throw new SyntaxError("craftings_control.command.error.bad_count", tokens[1]);
			}
		}
		String name = tokens.length >= 3 ? tokens[2].trim() : "";
		if (name.isEmpty()) {
			name = uniqueName(result.substring(result.indexOf(':') + 1));
		}
		return new CustomRecipe(name, "", shapeless, cells, result, count);
	}

	private static String normalizeCell(String raw) {
		String t = raw.trim().toLowerCase(Locale.ROOT);
		if (t.isEmpty() || t.equals("null") || t.equals("air") || t.equals("minecraft:air") || t.equals("-")) {
			return "";
		}
		boolean tag = t.startsWith("#");
		if (tag) {
			t = t.substring(1);
		}
		if (!t.contains(":")) {
			t = "minecraft:" + t;
		}
		return tag ? "#" + t : t;
	}

	private static String uniqueName(String base) {
		String name = base;
		int n = 2;
		while (RecipeStore.find(name) != null || RecipeStore.find(CustomRecipe.makeId(name)) != null) {
			name = base + " " + n++;
		}
		return name;
	}
}
