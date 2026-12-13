package com.craftingscontrol.client.screen;

import java.util.function.Consumer;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import com.craftingscontrol.recipe.Station;

/**
 * Botao com o icone do bloco escolhido e uma seta; ao clicar, abre para baixo a lista com os icones dos
 * outros blocos (e, se {@code withAll}, a opcao "All"). Valor: o id de um {@link Station} ou {@link #ALL}.
 */
final class StationPicker {
	static final String ALL = "all";
	static final int W = 36;
	static final int H = 18;
	private static final int ROW = 20;

	private final ItemIndex index;
	private final boolean withAll;
	private final Consumer<String> onChange;
	private final int x;
	private final int y;
	private String value;
	private boolean open;

	StationPicker(ItemIndex index, int x, int y, boolean withAll, String value, Consumer<String> onChange) {
		this.index = index;
		this.x = x;
		this.y = y;
		this.withAll = withAll;
		this.value = value;
		this.onChange = onChange;
	}

	boolean isOpen() {
		return open;
	}

	private int rows() {
		return Station.values().length + (withAll ? 1 : 0);
	}

	private boolean overButton(double mx, double my) {
		return Ui.in(mx, my, x, y, W, H);
	}

	private boolean overList(double mx, double my) {
		return open && Ui.in(mx, my, x, y + H, W, rows() * ROW + 2);
	}

	/** @return {@code true} se o clique foi consumido (abrir/fechar ou escolher). */
	boolean click(double mx, double my) {
		if (overButton(mx, my)) {
			open = !open;
			return true;
		}
		if (overList(mx, my)) {
			int row = (int) ((my - (y + H) - 1) / ROW);
			Station[] all = Station.values();
			String chosen = row >= 0 && row < all.length ? all[row].id() : row == all.length && withAll ? ALL : null;
			if (chosen != null) {
				open = false;
				if (!chosen.equals(value)) {
					value = chosen;
					onChange.accept(chosen);
				}
			}
			return true;
		}
		if (open) {
			open = false;
			return true; // clicar fora so fecha
		}
		return false;
	}

	void render(GuiGraphicsExtractor g, Font font, int mx, int my) {
		boolean hover = overButton(mx, my);
		g.fill(x, y, x + W, y + H, 0xFF000000);
		g.fill(x + 1, y + 1, x + W - 1, y + H - 1, hover || open ? 0xFF7A7CAF : 0xFF5A5A5A);
		if (value.equals(ALL)) {
			g.text(font, Component.translatable("craftings_control.list.filter.all").getString(), x + 3, y + 5, Ui.WHITE, false);
		} else {
			g.fakeItem(index.iconFor(Station.fromId(value).icon()), x + 3, y + 1);
		}
		// seta: para baixo (fechado) ou para cima (aberto)
		int ax = x + W - 12;
		int ay = y + 7;
		for (int i = 0; i < 4; i++) {
			int w = open ? 2 + i * 2 : 8 - i * 2;
			g.fill(ax + 4 - w / 2, ay + i, ax + 4 + (w + 1) / 2, ay + i + 1, Ui.WHITE);
		}
		if (hover && !open) {
			g.setTooltipForNextFrame(font, tooltip(value), mx, my);
		}
		if (!open) {
			return;
		}
		int top = y + H;
		g.fill(x, top, x + W, top + rows() * ROW + 2, 0xFF000000);
		Station[] all = Station.values();
		for (int i = 0; i < rows(); i++) {
			int ry = top + 1 + i * ROW;
			String id = i < all.length ? all[i].id() : ALL;
			boolean over = Ui.in(mx, my, x + 1, ry, W - 2, ROW);
			g.fill(x + 1, ry, x + W - 1, ry + ROW, over ? 0xFF7A7CAF : id.equals(value) ? 0xFF6A6A6A : 0xFF3A3A3A);
			if (i < all.length) {
				g.fakeItem(index.iconFor(all[i].icon()), x + (W - 16) / 2, ry + 2);
			} else {
				Component all2 = Component.translatable("craftings_control.list.filter.all");
				g.text(font, all2.getString(), x + (W - font.width(all2.getString())) / 2, ry + 6, Ui.WHITE, false);
			}
			if (over) {
				g.setTooltipForNextFrame(font, tooltip(id), mx, my);
			}
		}
	}

	private Component tooltip(String id) {
		return id.equals(ALL) ? Component.translatable("craftings_control.list.filter.all")
				: Component.translatable("craftings_control.station." + id);
	}
}
