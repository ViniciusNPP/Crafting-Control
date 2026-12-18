package com.craftingscontrol.client.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Pequenas pecas de desenho no estilo da interface vanilla (cinza, bordas em relevo). */
final class Ui {
	static final int TEXT_DARK = 0xFF404040;
	static final int WHITE = 0xFFFFFFFF;
	static final int YELLOW = 0xFFFFFF55;
	static final int GREEN = 0xFF55FF55;
	static final int AQUA = 0xFF55FFFF;
	static final int RED = 0xFFFF5555;
	static final int GRAY = 0xFFAAAAAA;

	private Ui() {
	}

	static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int t, int color) {
		g.fill(x, y, x + w, y + t, color);
		g.fill(x, y + h - t, x + w, y + h, color);
		g.fill(x, y + t, x + t, y + h - t, color);
		g.fill(x + w - t, y + t, x + w, y + h - t, color);
	}

	/** Painel cinza da mesa de trabalho. */
	static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		g.fill(x, y, x + w, y + h, 0xFF000000);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFC6C6C6);
		g.fill(x + 1, y + 1, x + w - 2, y + 3, 0xFFFFFFFF);
		g.fill(x + 1, y + 1, x + 3, y + h - 2, 0xFFFFFFFF);
		g.fill(x + 2, y + h - 3, x + w - 1, y + h - 1, 0xFF555555);
		g.fill(x + w - 3, y + 2, x + w - 1, y + h - 1, 0xFF555555);
	}

	/** Slot afundado (18 para o grid, 26 para o resultado). */
	static void slot(GuiGraphicsExtractor g, int x, int y, int size) {
		g.fill(x, y, x + size, y + size, 0xFF8B8B8B);
		g.fill(x, y, x + size - 1, y + 1, 0xFF373737);
		g.fill(x, y, x + 1, y + size - 1, 0xFF373737);
		g.fill(x + 1, y + size - 1, x + size, y + size, 0xFFFFFFFF);
		g.fill(x + size - 1, y + 1, x + size, y + size, 0xFFFFFFFF);
	}

	/** Seta da mesa de trabalho (22x15). */
	static void arrow(GuiGraphicsExtractor g, int x, int y) {
		int body = 0xFF8B8B8B;
		int shadow = 0xFF373737;
		g.fill(x, y + 4, x + 14, y + 11, body);
		g.fill(x, y + 11, x + 14, y + 12, shadow);
		for (int i = 0; i < 8; i++) {
			g.fill(x + 14 + i, y + i, x + 15 + i, y + 15 - i, body);
		}
	}

	/** Botao pequeno desenhado a mao (usado dentro de paineis e no dialogo). */
	static void miniButton(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, Component label, boolean hover, boolean active) {
		g.fill(x, y, x + w, y + h, 0xFF000000);
		int fill = !active ? 0xFF3A3A3A : hover ? 0xFF7A7CAF : 0xFF6F6F6F;
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
		g.fill(x + 1, y + 1, x + w - 1, y + 2, active ? 0xFFA9A9A9 : 0xFF555555);
		g.fill(x + 1, y + 1, x + 2, y + h - 1, active ? 0xFFA9A9A9 : 0xFF555555);
		g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, 0xFF3C3C3C);
		String text = fit(font, label.getString(), w - 4);
		int color = active ? WHITE : 0xFF8A8A8A;
		g.text(font, text, x + (w - font.width(text)) / 2, y + (h - 8) / 2, color, true);
	}

	/** Corta o texto com reticencias para caber em {@code maxWidth}. */
	private static String pendingTip = "";
	private static int pendingX, pendingY;

	/** Tooltip: uma linha usa a do jogo; varias linhas (separadas por \n) ficam guardadas e saem em {@link #flushTip}, por cima de tudo. */
	static void tip(GuiGraphicsExtractor g, Font font, String text, int mx, int my, int sw, int sh) {
		if (text.indexOf('\n') < 0) {
			g.setTooltipForNextFrame(font, Component.literal(text), mx, my);
			return;
		}
		pendingTip = text;
		pendingX = mx;
		pendingY = my;
	}

	/** Desenha o tooltip de varias linhas guardado; chamar no fim do desenho da tela. */
	static void flushTip(GuiGraphicsExtractor g, Font font, int sw, int sh) {
		if (pendingTip.isEmpty()) {
			return;
		}
		String[] lines = pendingTip.split("\n");
		pendingTip = "";
		int w = 0;
		for (String line : lines) {
			w = Math.max(w, font.width(line));
		}
		int h = lines.length * 10 + 2;
		int x = pendingX + 12;
		int y = Math.max(4, Math.min(pendingY - 12, sh - h - 4));
		if (x + w + 4 > sw) {
			x = Math.max(4, pendingX - w - 16);
		}
		g.nextStratum();
		g.fill(x - 3, y - 3, x + w + 3, y + h + 1, 0xF0100010);
		outline(g, x - 3, y - 3, w + 6, h + 4, 1, 0xFF2A0F5E);
		for (int i = 0; i < lines.length; i++) {
			g.text(font, lines[i], x, y + i * 10 + (i > 0 ? 2 : 0), i == 0 ? 0xFFFFFFFF : 0xFFAAAAAA, true);
		}
	}

	static String fit(Font font, String s, int maxWidth) {
		if (font.width(s) <= maxWidth) {
			return s;
		}
		String ellipsis = "..";
		int cut = s.length();
		while (cut > 0 && font.width(s.substring(0, cut) + ellipsis) > maxWidth) {
			cut--;
		}
		return s.substring(0, cut) + ellipsis;
	}

	private static final String[] EYE_OPEN = {
			"......####......",
			"....##....##....",
			"..##........##..",
			".#....####....#.",
			"#....######....#",
			"#....######....#",
			"#....######....#",
			".#....####....#.",
			"..##........##..",
			"....##....##....",
			"......####......"};
	private static final String[] EYE_CLOSED = {
			"#..............#",
			".##..........##.",
			"...##......##...",
			".....######.....",
			".#....#..#....#."};

	/** Icone de olho (16x11): aberto = receita ligada (contorno + pupila solida), fechado = desligada. */
	static void eye(GuiGraphicsExtractor g, int x, int y, boolean open, boolean hover) {
		int c = hover ? YELLOW : 0xFFD0D0D0;
		String[] rows = open ? EYE_OPEN : EYE_CLOSED;
		int top = open ? 0 : 3;
		for (int r = 0; r < rows.length; r++) {
			for (int col = 0; col < 16; col++) {
				if (rows[r].charAt(col) == '#') {
					g.fill(x + col, y + top + r, x + col + 1, y + top + r + 1, c);
				}
			}
		}
	}

	/** Caixa seletora 12x12 no estilo dos campos do jogo (fundo preto, borda cinza); {@code locked} = fixa, nao muda. */
	static void checkbox(GuiGraphicsExtractor g, int x, int y, boolean checked, boolean locked, boolean hover) {
		g.fill(x, y, x + 12, y + 12, hover && !locked ? 0xFFFFFFFF : 0xFFA0A0A0);
		g.fill(x + 1, y + 1, x + 11, y + 11, 0xFF000000);
		if (checked) {
			int c = locked ? 0xFF707070 : 0xFFFFFFFF;
			int[][] marks = {{2, 6}, {3, 7}, {4, 8}, {5, 7}, {6, 6}, {7, 5}, {8, 4}};
			for (int[] m : marks) {
				g.fill(x + m[0], y + m[1], x + m[0] + 2, y + m[1] + 2, c);
			}
		}
	}

	/** Icone de lixeira (12x14). */
	static void trash(GuiGraphicsExtractor g, int x, int y, boolean hover) {
		int c = hover ? RED : 0xFFD0D0D0;
		g.fill(x + 4, y, x + 8, y + 1, c);
		g.fill(x, y + 1, x + 12, y + 3, c);
		g.fill(x + 1, y + 4, x + 11, y + 14, c);
		g.fill(x + 3, y + 6, x + 4, y + 12, 0xFF202020);
		g.fill(x + 5, y + 6, x + 6, y + 12, 0xFF202020);
		g.fill(x + 7, y + 6, x + 8, y + 12, 0xFF202020);
	}
}
