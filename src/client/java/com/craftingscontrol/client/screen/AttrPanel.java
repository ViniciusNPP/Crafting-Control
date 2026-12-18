package com.craftingscontrol.client.screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantment;

import com.craftingscontrol.fletching.FletchingRecipes;
import com.craftingscontrol.recipe.Attrs;
import com.craftingscontrol.recipe.CustomRecipe;

/**
 * Painel de efeitos e encantamentos de um item da receita (aberto com ALT ou CTRL + clique).
 *
 * <p>Fundo preto com borda cinza; no topo os botoes de pocao (efeitos) e livro encantado (encantamentos), depois a busca e
 * a lista com barra de rolagem propria. Efeitos: escolha unica; encantamentos: varios, no maximo um nivel por encantamento.
 */
final class AttrPanel {
	enum Mode {
		EFFECT, ENCHANT
	}

	record Entry(String token, String label, ItemStack icon, boolean special) {
	}

	private static final int ROW = 18;
	private static final int VISIBLE = 7;
	private static final int TRACK = 8;
	private static final int W = 156;
	private static final int BORDER = 0xFFA0A0A0;
	private static @Nullable List<Entry> effectCache;
	private static @Nullable List<Entry> enchantCache;

	/** Refaz as listas (troca de idioma, mundo novo); chamada ao abrir o editor. */
	static synchronized void reset() {
		effectCache = null;
		enchantCache = null;
	}

	private final int x;
	private final int y;
	private final int h;
	private final boolean canEffect;
	private final boolean canEnchant;
	private final boolean allowAuto;
	private final Consumer<String> onEffect;
	private final Consumer<List<String>> onEnchants;
	private Mode mode;
	private String effect;
	private final List<String> enchants;
	private String query = "";
	private int scroll;
	private boolean dragging;

	AttrPanel(int anchorX, int anchorY, int screenW, int screenH, Mode mode, boolean canEffect, boolean canEnchant, boolean allowAuto,
			String effect, List<String> enchants, Consumer<String> onEffect, Consumer<List<String>> onEnchants) {
		this.h = 3 + 18 + 3 + 14 + 3 + VISIBLE * ROW + 3;
		this.x = Math.max(2, Math.min(anchorX, screenW - W - 2));
		this.y = Math.max(2, Math.min(anchorY, screenH - h - 2));
		this.mode = mode == Mode.EFFECT && !canEffect ? Mode.ENCHANT
				: mode == Mode.ENCHANT && !canEnchant && canEffect ? Mode.EFFECT : mode;
		this.canEffect = canEffect;
		this.canEnchant = canEnchant;
		this.allowAuto = allowAuto;
		this.effect = effect;
		this.enchants = new ArrayList<>(enchants);
		this.onEffect = onEffect;
		this.onEnchants = onEnchants;
	}

	// ------------------------------------------------------------------ listas

	private static synchronized List<Entry> effectEntries() {
		if (effectCache == null) {
			List<Entry> list = new ArrayList<>();
			for (Attrs.FxEntry e : Attrs.effects()) {
				ItemStack icon = new ItemStack(Items.POTION);
				icon.set(DataComponents.POTION_CONTENTS, new PotionContents(e.potion()));
				list.add(new Entry(e.token(), e.name().getString(), icon, false));
			}
			effectCache = List.copyOf(list);
		}
		return effectCache;
	}

	/** Primeira pocao com efeito escolhido entre os ingredientes ("" se nao ha): a flecha automatica copia esse efeito. */
	static String autoMode(List<String> cells, String[] modes) {
		for (int i = 0; i < Math.min(cells.size(), modes.length); i++) {
			String mode = modes[i];
			if (CustomRecipe.isPotionCell(cells.get(i)) && !mode.isEmpty() && !mode.equals(CustomRecipe.POTION_AUTO)
					&& !mode.equals(CustomRecipe.POTION_NONE)) {
				return mode;
			}
		}
		return "";
	}

	static String autoMode(String[] cells, String[] modes) {
		return autoMode(List.of(cells), modes);
	}

	/** Efeito do resultado: o escolhido, ou (flecha com efeito "automatica" da fletching table) o da pocao do craft. */
	static String resultMode(CustomRecipe r) {
		String mode = r.potionModeAt(CustomRecipe.RESULT_SLOT);
		if (r.station() == com.craftingscontrol.recipe.Station.FLETCHING && mode.equals(CustomRecipe.POTION_AUTO)
				&& r.result().equals(CustomRecipe.TIPPED_ARROW)) {
			String[] modes = new String[CustomRecipe.SIZE];
			for (int i = 0; i < modes.length; i++) {
				modes[i] = r.potionModeAt(i);
			}
			String auto = autoMode(r.cells(), modes);
			return auto.isEmpty() ? mode : auto;
		}
		return mode;
	}

	/** Nome do item com a pocao escolhida: "Potion of Strength II", "Arrow of Strength"... */
	static String itemName(ItemIndex index, String id, String mode) {
		String label = index.labelFor(id);
		if (mode.isEmpty() || mode.equals(CustomRecipe.POTION_AUTO) || !Attrs.takesEffect(id)) {
			return label;
		}
		if (mode.equals(CustomRecipe.POTION_NONE)) {
			return label + " (" + Component.translatable("craftings_control.potion.none").getString() + ")";
		}
		Holder<Potion> potion = Attrs.potionFor(mode);
		if (potion == null) {
			return label;
		}
		String potionPath = BuiltInRegistries.POTION.getKey(potion.value()).getPath();
		String itemPath = CustomRecipe.isTag(id) ? "potion" : id.substring(id.indexOf(':') + 1);
		String key = "item.minecraft." + itemPath + ".effect." + potionPath;
		String name = Component.translatable(key).getString();
		Attrs.FxEntry fx = Attrs.fxEntry(mode);
		if (name.equals(key)) {
			return label + " (" + (fx != null ? fx.name().getString() : potionPath.replace('_', ' ')) + ")";
		}
		if (fx != null) {
			if (fx.general()) {
				name += " (general)";
			} else if (fx.amp() > 0) {
				name += " " + Component.translatable("potion.potency." + fx.amp()).getString();
			}
		}
		return name;
	}

	/** Icone do item com a pocao e os encantamentos escolhidos (o brilho aparece). */
	static ItemStack stackWith(ItemIndex index, String id, String mode, List<String> enchants, HolderLookup.@Nullable Provider registries) {
		ItemStack stack = !CustomRecipe.isTag(id) && Attrs.takesEffect(id) ? FletchingRecipes.stackOf(id, mode, 1) : null;
		if (stack == null) {
			stack = index.iconFor(id).copy();
		}
		if (!enchants.isEmpty() && !CustomRecipe.isTag(id)) {
			Attrs.applyEnchants(enchants, stack, registries);
		}
		return stack;
	}

	/** "Sharpness V" ou "Sharpness (general)". */
	static String enchantText(String token) {
		String id = Attrs.enchantOfToken(token);
		int colon = id.indexOf(':');
		String base = Component.translatable("enchantment." + id.substring(0, colon) + "." + id.substring(colon + 1)).getString();
		int level = Attrs.levelOfToken(token);
		if (level < 0) {
			return base + " (general)";
		}
		return base + " " + (level <= 10 ? Component.translatable("enchantment.level." + level).getString() : String.valueOf(level));
	}

	private static synchronized List<Entry> enchantEntries() {
		if (enchantCache == null) {
			List<Entry> list = new ArrayList<>();
			if (Minecraft.getInstance().level != null) {
				List<Holder.Reference<Enchantment>> all = new ArrayList<>();
				Minecraft.getInstance().level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements().forEach(all::add);
				List<List<Entry>> groups = new ArrayList<>();
				for (Holder.Reference<Enchantment> h : all) {
					String id = Attrs.enchantId(h);
					List<Entry> group = new ArrayList<>();
					group.add(new Entry(Attrs.enchantToken(id, -1), enchantText(Attrs.enchantToken(id, -1)), new ItemStack(Items.ENCHANTED_BOOK), false));
					int max = Math.max(1, h.value().getMaxLevel());
					for (int level = 1; level <= max; level++) {
						String token = Attrs.enchantToken(id, level);
						group.add(new Entry(token, enchantText(token), new ItemStack(Items.ENCHANTED_BOOK), false));
					}
					groups.add(group);
				}
				groups.sort(Comparator.comparing(g -> g.get(0).label()));
				groups.forEach(list::addAll);
			}
			enchantCache = List.copyOf(list);
		}
		return enchantCache;
	}

	private List<Entry> visible() {
		List<Entry> out = new ArrayList<>();
		if (mode == Mode.EFFECT) {
			if (allowAuto) {
				out.add(new Entry(CustomRecipe.POTION_AUTO, Component.translatable("craftings_control.potion.auto").getString(), new ItemStack(Items.COMPARATOR), true));
			}
			out.add(new Entry(CustomRecipe.POTION_NONE, Component.translatable("craftings_control.potion.none").getString(), new ItemStack(Items.BARRIER), true));
		} else {
			out.add(new Entry(CustomRecipe.POTION_NONE, Component.translatable("craftings_control.potion.none").getString(), new ItemStack(Items.BARRIER), true));
		}
		String q = query.toLowerCase(Locale.ROOT);
		for (Entry e : mode == Mode.EFFECT ? effectEntries() : enchantEntries()) {
			if (q.isEmpty() || e.label().toLowerCase(Locale.ROOT).contains(q)) {
				out.add(e);
			}
		}
		return out;
	}

	private int rows(int size) {
		return Math.min(VISIBLE, size);
	}

	private int listY() {
		return y + 3 + 18 + 3 + 14 + 3;
	}

	private boolean selected(Entry e) {
		if (mode == Mode.EFFECT) {
			return e.token().equals(effect.isEmpty() ? (allowAuto ? CustomRecipe.POTION_AUTO : "") : effect);
		}
		return !e.special() && enchants.contains(e.token());
	}

	// ------------------------------------------------------------------ entrada

	boolean over(double mx, double my) {
		return Ui.in(mx, my, x, y, W, h);
	}

	/** Texto digitado vai para a busca. */
	void type(String text) {
		query += text;
		scroll = 0;
	}

	void backspace() {
		if (!query.isEmpty()) {
			query = query.substring(0, query.length() - 1);
			scroll = 0;
		}
	}

	private int maxScroll() {
		return Math.max(0, visible().size() - VISIBLE);
	}

	private int barH(int size) {
		return Math.max(10, VISIBLE * ROW * VISIBLE / Math.max(size, VISIBLE));
	}

	private void scrollToMouse(double my) {
		int size = visible().size();
		int max = maxScroll();
		if (max == 0) {
			return;
		}
		double frac = (my - listY() - barH(size) / 2.0) / (double) (rows(size) * ROW - barH(size));
		scroll = Math.max(0, Math.min(max, (int) Math.round(frac * max)));
	}

	boolean scrolled(double mx, double my, double amount) {
		if (!over(mx, my)) {
			return false;
		}
		scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(amount)));
		return true;
	}

	boolean drag(double my) {
		if (!dragging) {
			return false;
		}
		scrollToMouse(my);
		return true;
	}

	void release() {
		dragging = false;
	}

	/** Clique no painel; {@code false} se foi fora (o editor fecha o painel). */
	boolean click(double mx, double my) {
		if (!over(mx, my)) {
			return false;
		}
		int by = y + 3;
		if (Ui.in(mx, my, x + 3, by, 18, 18)) {
			if (canEffect) {
				mode = Mode.EFFECT;
				scroll = 0;
			}
			return true;
		}
		if (Ui.in(mx, my, x + 24, by, 18, 18)) {
			if (canEnchant) {
				mode = Mode.ENCHANT;
				scroll = 0;
			}
			return true;
		}
		List<Entry> list = visible();
		int size = list.size();
		boolean scrollable = size > VISIBLE;
		if (scrollable && Ui.in(mx, my, x + W - TRACK - 2, listY(), TRACK + 1, rows(size) * ROW)) {
			dragging = true;
			scrollToMouse(my);
			return true;
		}
		if (Ui.in(mx, my, x + 1, listY(), W - 2 - (scrollable ? TRACK + 1 : 0), rows(size) * ROW)) {
			int row = (int) ((my - listY()) / ROW) + scroll;
			if (row >= 0 && row < size) {
				choose(list.get(row));
			}
		}
		return true;
	}

	private void choose(Entry e) {
		if (mode == Mode.EFFECT) {
			effect = e.token().equals(CustomRecipe.POTION_AUTO) ? "" : e.token();
			onEffect.accept(e.token());
			return;
		}
		if (e.special()) {
			enchants.clear();
		} else {
			String id = Attrs.enchantOfToken(e.token());
			boolean had = enchants.contains(e.token());
			enchants.removeIf(t -> Attrs.enchantOfToken(t).equals(id));
			if (!had) {
				enchants.add(e.token());
			}
		}
		onEnchants.accept(List.copyOf(enchants));
	}

	/** Dica do botao sob o mouse, ou {@code null}. */
	@Nullable Component tooltip(double mx, double my) {
		if (Ui.in(mx, my, x + 3, y + 3, 18, 18)) {
			return Component.translatable(canEffect ? "craftings_control.attr.effects" : "craftings_control.attr.noeffects");
		}
		if (Ui.in(mx, my, x + 24, y + 3, 18, 18)) {
			return Component.translatable(canEnchant ? "craftings_control.attr.enchants" : "craftings_control.attr.noenchants");
		}
		return null;
	}

	// ------------------------------------------------------------------ desenho

	void render(GuiGraphicsExtractor g, Font font, int mx, int my) {
		g.fill(x, y, x + W, y + h, BORDER);
		g.fill(x + 1, y + 1, x + W - 1, y + h - 1, 0xFF000000);
		// botoes de modo
		button(g, x + 3, y + 3, new ItemStack(Items.POTION), mode == Mode.EFFECT, canEffect, mx, my);
		button(g, x + 24, y + 3, new ItemStack(Items.ENCHANTED_BOOK), mode == Mode.ENCHANT, canEnchant, mx, my);
		// busca
		int sy = y + 3 + 18 + 3;
		g.fill(x + 3, sy, x + W - 3, sy + 14, BORDER);
		g.fill(x + 4, sy + 1, x + W - 4, sy + 13, 0xFF000000);
		boolean blink = (System.currentTimeMillis() / 500) % 2 == 0;
		String shown = query.isEmpty() ? "" : Ui.fit(font, query, W - 20);
		g.text(font, shown + (blink ? "_" : ""), x + 6, sy + 3, 0xFFFFFFFF, false);
		if (query.isEmpty()) {
			g.text(font, Component.translatable("craftings_control.attr.search").getString(), x + 12, sy + 3, 0xFF707070, false);
		}
		// lista
		List<Entry> list = visible();
		int size = list.size();
		scroll = Math.max(0, Math.min(maxScroll(), scroll));
		boolean scrollable = size > VISIBLE;
		int rowW = W - 2 - (scrollable ? TRACK + 1 : 0);
		for (int i = 0; i < rows(size); i++) {
			Entry e = list.get(scroll + i);
			int ry = listY() + i * ROW;
			boolean over = Ui.in(mx, my, x + 1, ry, rowW, ROW) && !dragging;
			boolean on = selected(e);
			if (over || on) {
				g.fill(x + 1, ry, x + 1 + rowW, ry + ROW, over ? 0xFF404040 : 0xFF202020);
			}
			g.fakeItem(e.icon(), x + 3, ry + 1);
			g.text(font, Ui.fit(font, e.label(), rowW - 26), x + 23, ry + 5, on ? 0xFFFFFF55 : 0xFFFFFFFF, false);
		}
		if (scrollable) { // faixa propria, separada das opcoes
			int tx = x + W - TRACK - 2;
			int top = listY();
			int total = rows(size) * ROW;
			g.fill(tx, top, tx + TRACK + 1, top + total, 0xFF303030);
			g.fill(tx, top, tx + 1, top + total, BORDER);
			int barH = barH(size);
			int barY = top + (total - barH) * scroll / maxScroll();
			boolean hot = dragging || Ui.in(mx, my, tx, top, TRACK + 1, total);
			g.fill(tx + 2, barY, tx + TRACK, barY + barH, hot ? 0xFFC0C0C0 : 0xFF808080);
		}
	}

	private void button(GuiGraphicsExtractor g, int bx, int by, ItemStack icon, boolean active, boolean enabled, int mx, int my) {
		boolean hover = enabled && Ui.in(mx, my, bx, by, 18, 18);
		g.fill(bx, by, bx + 18, by + 18, active ? 0xFFFFFF55 : hover ? 0xFFFFFFFF : BORDER);
		g.fill(bx + 1, by + 1, bx + 17, by + 17, 0xFF000000);
		g.fakeItem(icon, bx + 1, by + 1);
		if (!enabled) {
			g.fill(bx + 1, by + 1, bx + 17, by + 17, 0xB0000000);
		}
	}
}
