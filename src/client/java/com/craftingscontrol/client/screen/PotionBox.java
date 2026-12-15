package com.craftingscontrol.client.screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;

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
			entries = List.copyOf(list);
		}
		return entries;
	}

	private final int x;
	private final int y;
	private final int w;
	private final int h;
	private final int listW;
	private final Consumer<String> onChange;
	private String value;
	private boolean open;
	private int scroll;

	PotionBox(int x, int y, int w, int h, String value, Consumer<String> onChange) {
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
		this.listW = Math.max(w, 112);
		this.value = value;
		this.onChange = onChange;
	}

	boolean isOpen() {
		return open;
	}

	private int rows() {
		return Math.min(VISIBLE, entries().size());
	}

	private boolean overBox(double mx, double my) {
		return Ui.in(mx, my, x, y, w, h);
	}

	private boolean overList(double mx, double my) {
		return open && Ui.in(mx, my, x, y + h, listW, rows() * ROW + 2);
	}

	boolean over(double mx, double my) {
		return overBox(mx, my);
	}

	/** Rolagem da lista aberta; {@code true} se consumiu. */
	boolean scrolled(double mx, double my, double amount) {
		if (!overList(mx, my)) {
			return false;
		}
		scroll = Math.max(0, Math.min(entries().size() - rows(), scroll - (int) Math.signum(amount)));
		return true;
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
		if (overList(mx, my)) {
			int row = (int) ((my - (y + h) - 1) / ROW) + scroll;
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
		int top = y + h;
		List<Entry> list = entries();
		g.fill(x, top, x + listW, top + rows() * ROW + 2, BORDER);
		g.fill(x + 1, top, x + listW - 1, top + rows() * ROW + 1, 0xFF000000);
		for (int i = 0; i < rows(); i++) {
			Entry e = list.get(scroll + i);
			int ry = top + 1 + i * ROW;
			boolean over = Ui.in(mx, my, x + 1, ry, listW - 2, ROW);
			if (over || e.id().equals(value)) {
				g.fill(x + 1, ry, x + listW - 1, ry + ROW, over ? 0xFF404040 : 0xFF202020);
			}
			g.fakeItem(e.icon(), x + 2, ry + 1);
			g.text(font, Ui.fit(font, e.label(), listW - 28), x + 22, ry + 5, 0xFFFFFFFF, false);
		}
		if (list.size() > rows()) { // barra de rolagem fina
			int barH = Math.max(8, (rows() * ROW) * rows() / list.size());
			int barY = top + 1 + (rows() * ROW - barH) * scroll / (list.size() - rows());
			g.fill(x + listW - 3, barY, x + listW - 1, barY + barH, 0xFF808080);
		}
	}
}
