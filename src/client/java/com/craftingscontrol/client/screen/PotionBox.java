package com.craftingscontrol.client.screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;

import com.craftingscontrol.recipe.CustomRecipe;

/**
 * Campo expansor de pocoes (icone + nome sem "minecraft:" e com "_" trocado por espaco) para a flecha com efeito.
 * A lista abre para baixo, com no maximo {@link #VISIBLE} linhas e rolagem pela roda do mouse.
 */
final class PotionBox {
	private static final int ROW = 18;
	private static final int VISIBLE = 7;
	private static final int BORDER = 0xFFA0A0A0;
	/** Pocoes sem efeito: nao servem para flecha com efeito. */
	private static final List<String> NO_EFFECT = List.of("water", "mundane", "thick", "awkward");

	record Entry(String id, String label, ItemStack icon) {
	}

	private static List<Entry> entries;

	/** Refaz a lista (troca de idioma); chamada ao abrir o editor. */
	static synchronized void reset() {
		entries = null;
	}

	static synchronized List<Entry> entries() {
		if (entries == null) {
			List<Entry> list = new ArrayList<>();
			BuiltInRegistries.POTION.listElements().forEach(holder -> {
				String path = BuiltInRegistries.POTION.getKey(holder.value()).getPath();
				if (NO_EFFECT.contains(path)) {
					return;
				}
				ItemStack icon = new ItemStack(Items.POTION);
				icon.set(DataComponents.POTION_CONTENTS, new PotionContents((Holder<Potion>) holder));
				list.add(new Entry(BuiltInRegistries.POTION.getKey(holder.value()).toString(), path.replace('_', ' '), icon));
			});
			list.sort(Comparator.comparing(Entry::label));
			// opcoes especiais no topo
			list.add(0, new Entry(CustomRecipe.POTION_NONE, Component.translatable("craftings_control.potion.none").getString(), new ItemStack(Items.BARRIER)));
			list.add(0, new Entry(CustomRecipe.POTION_AUTO, Component.translatable("craftings_control.potion.auto").getString(), new ItemStack(Items.COMPARATOR)));
			entries = List.copyOf(list);
		}
		return entries;
	}

	private final int x;
	private final int y;
	private final int w;
	private final int h;
	private final int listW;
	private final int screenH;
	private final Consumer<String> onChange;
	private String value;
	private boolean open;
	private int scroll;
	private boolean dragging;

	private static final int TRACK = 8; // largura da faixa da barra de rolagem (separada das opcoes)

	PotionBox(int x, int y, int w, int h, int screenH, String value, Consumer<String> onChange) {
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
		this.listW = Math.max(w, 112);
		this.screenH = screenH;
		this.value = value;
		this.onChange = onChange;
	}

	boolean isOpen() {
		return open;
	}

	private int rows() {
		return Math.min(VISIBLE, entries().size());
	}

	private int listH() {
		return rows() * ROW + 2;
	}

	/** Abre para baixo; se nao couber na tela, para cima. */
	private int top() {
		return y + h + listH() > screenH && y - listH() >= 0 ? y - listH() : y + h;
	}

	private boolean scrollable() {
		return entries().size() > rows();
	}

	private boolean overBox(double mx, double my) {
		return Ui.in(mx, my, x, y, w, h);
	}

	private boolean overList(double mx, double my) {
		return open && Ui.in(mx, my, x, top(), listW, listH());
	}

	private boolean overTrack(double mx, double my) {
		return open && scrollable() && Ui.in(mx, my, x + listW - TRACK - 1, top(), TRACK + 1, listH());
	}

	boolean over(double mx, double my) {
		return overBox(mx, my);
	}

	private void scrollToMouse(double my) {
		int max = entries().size() - rows();
		double frac = (my - top() - 1 - barH() / 2.0) / (double) (rows() * ROW - barH());
		scroll = Math.max(0, Math.min(max, (int) Math.round(frac * max)));
	}

	private int barH() {
		return Math.max(10, rows() * ROW * rows() / entries().size());
	}

	/** Rolagem da lista aberta; {@code true} se consumiu. */
	boolean scrolled(double mx, double my, double amount) {
		if (!overList(mx, my)) {
			return false;
		}
		scroll = Math.max(0, Math.min(entries().size() - rows(), scroll - (int) Math.signum(amount)));
		return true;
	}

	/** Arrastar a barra de rolagem. */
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

	boolean click(double mx, double my) {
		if (overBox(mx, my)) {
			open = !open;
			if (open) {
				int sel = 0;
				List<Entry> list = entries();
				for (int i = 0; i < list.size(); i++) {
					if (list.get(i).id().equals(value)) {
						sel = i;
					}
				}
				scroll = Math.max(0, Math.min(list.size() - rows(), sel - rows() / 2));
			}
			return true;
		}
		if (overTrack(mx, my)) {
			dragging = true;
			scrollToMouse(my);
			return true;
		}
		if (overList(mx, my)) {
			int row = (int) ((my - top() - 1) / ROW) + scroll;
			if (row >= 0 && row < entries().size()) {
				open = false;
				value = entries().get(row).id();
				onChange.accept(value);
			}
			return true;
		}
		if (open) {
			open = false;
			return true;
		}
		return false;
	}

	private Entry selected() {
		for (Entry e : entries()) {
			if (e.id().equals(value)) {
				return e;
			}
		}
		return entries().get(0);
	}

	void renderBox(GuiGraphicsExtractor g, Font font, int mx, int my) {
		boolean hover = overBox(mx, my) || open;
		g.fill(x, y, x + w, y + h, hover ? 0xFFFFFFFF : BORDER);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF000000);
		Entry e = selected();
		g.fakeItem(e.icon(), x + 1, y + (h - 16) / 2);
		g.text(font, Ui.fit(font, e.label(), w - 32), x + 19, y + (h - 8) / 2, 0xFFFFFFFF, false);
		int ax = x + w - 11;
		int ay = y + (h - 4) / 2;
		for (int i = 0; i < 4; i++) {
			int width = open ? 2 + i * 2 : 8 - i * 2;
			g.fill(ax + 4 - width / 2, ay + i, ax + 4 + (width + 1) / 2, ay + i + 1, 0xFFFFFFFF);
		}
	}

	void renderList(GuiGraphicsExtractor g, Font font, int mx, int my) {
		if (!open) {
			return;
		}
		int top = top();
		List<Entry> list = entries();
		int rowW = listW - (scrollable() ? TRACK : 0);
		g.fill(x, top, x + listW, top + listH(), BORDER);
		g.fill(x + 1, top + 1, x + listW - 1, top + listH() - 1, 0xFF000000);
		for (int i = 0; i < rows(); i++) {
			Entry e = list.get(scroll + i);
			int ry = top + 1 + i * ROW;
			boolean over = Ui.in(mx, my, x + 1, ry, rowW - 2, ROW) && !overTrack(mx, my);
			if (over || e.id().equals(value)) {
				g.fill(x + 1, ry, x + rowW - 1, ry + ROW, over ? 0xFF404040 : 0xFF202020);
			}
			g.fakeItem(e.icon(), x + 2, ry + 1);
			g.text(font, Ui.fit(font, e.label(), rowW - 28), x + 22, ry + 5, 0xFFFFFFFF, false);
		}
		if (scrollable()) { // faixa propria, separada das opcoes
			int tx = x + listW - TRACK - 1;
			g.fill(tx, top + 1, tx + TRACK, top + listH() - 1, 0xFF303030);
			g.fill(tx, top + 1, tx + 1, top + listH() - 1, BORDER);
			int barH = barH();
			int barY = top + 1 + (rows() * ROW - barH) * scroll / (list.size() - rows());
			boolean hot = dragging || overTrack(mx, my);
			g.fill(tx + 2, barY, tx + TRACK - 1, barY + barH, hot ? 0xFFC0C0C0 : 0xFF808080);
		}
	}
}
