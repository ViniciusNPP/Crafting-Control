package com.craftingscontrol.client.screen;

import java.util.List;
import java.util.function.IntConsumer;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Campo expansor no estilo dos campos do jogo (fundo preto, borda cinza): mostra a opcao escolhida e, ao clicar,
 * abre para baixo a lista das opcoes. O corpo e a lista sao desenhados em chamadas separadas para a lista
 * ficar por cima do resto da tela.
 */
final class OptionBox {
	private static final int ROW = 14;
	private static final int BORDER = 0xFFA0A0A0;

	private final int x;
	private final int y;
	private final int w;
	private final int h;
	private final List<Component> labels;
	private final IntConsumer onChange;
	private final @Nullable List<Component> tips;
	private int value;
	private boolean open;

	OptionBox(int x, int y, int w, int h, List<Component> labels, int value, IntConsumer onChange) {
		this(x, y, w, h, labels, null, value, onChange);
	}

	/** {@code tips}: um tooltip por opcao (do selecionado com o campo fechado; da linha sob o mouse com ele aberto). */
	OptionBox(int x, int y, int w, int h, List<Component> labels, @Nullable List<Component> tips, int value, IntConsumer onChange) {
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
		this.labels = labels;
		this.value = value;
		this.onChange = onChange;
		this.tips = tips;
	}

	/** Tooltip da opcao selecionada, se o mouse esta no campo fechado. */
	@Nullable Component tipAt(double mx, double my) {
		return tips != null && !open && overBox(mx, my) ? tips.get(value) : null;
	}

	boolean isOpen() {
		return open;
	}

	private boolean overBox(double mx, double my) {
		return Ui.in(mx, my, x, y, w, h);
	}

	private boolean overList(double mx, double my) {
		return open && Ui.in(mx, my, x, y + h, w, labels.size() * ROW + 2);
	}

	/** @return {@code true} se o clique foi consumido (abrir/fechar ou escolher). */
	boolean click(double mx, double my) {
		if (overBox(mx, my)) {
			open = !open;
			return true;
		}
		if (overList(mx, my)) {
			int row = (int) ((my - (y + h) - 1) / ROW);
			if (row >= 0 && row < labels.size()) {
				open = false;
				if (row != value) {
					value = row;
					onChange.accept(row);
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

	boolean over(double mx, double my) {
		return overBox(mx, my);
	}

	void renderBox(GuiGraphicsExtractor g, Font font, int mx, int my) {
		boolean hover = overBox(mx, my) || open;
		g.fill(x, y, x + w, y + h, hover ? 0xFFFFFFFF : BORDER);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF000000);
		g.text(font, Ui.fit(font, labels.get(value).getString(), w - 17), x + 4, y + (h - 8) / 2, 0xFFFFFFFF, false);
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
		g.fill(x, top, x + w, top + labels.size() * ROW + 2, BORDER);
		g.fill(x + 1, top, x + w - 1, top + labels.size() * ROW + 1, 0xFF000000);
		for (int i = 0; i < labels.size(); i++) {
			int ry = top + 1 + i * ROW;
			boolean over = Ui.in(mx, my, x + 1, ry, w - 2, ROW);
			if (over || i == value) {
				g.fill(x + 1, ry, x + w - 1, ry + ROW, over ? 0xFF404040 : 0xFF202020);
			}
			g.text(font, Ui.fit(font, labels.get(i).getString(), w - 8), x + 4, ry + 3, 0xFFFFFFFF, false);
			if (over && tips != null) {
				g.setTooltipForNextFrame(font, tips.get(i), mx, my);
			}
		}
	}
}
