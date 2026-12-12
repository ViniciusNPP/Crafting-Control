package com.craftingscontrol.client.screen;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import com.craftingscontrol.client.ClientState;

/**
 * Tela de configuracao do mod (aberta pelo Mod Menu).
 * Layout: titulo no cabecalho, botoes lado a lado no topo de um container preto translucido,
 * botao "Concluido" no rodape.
 */
public class HubScreen extends Screen {
	private static final int HEADER_H = 32;
	private static final int FOOTER_H = 33;

	private final @Nullable Screen parent;

	public HubScreen(@Nullable Screen parent) {
		super(Component.translatable("craftings_control.hub.title"));
		this.parent = parent;
	}

	private int boxW() {
		return this.width - 16;
	}

	private int boxX() {
		return (this.width - boxW()) / 2;
	}

	private int boxY() {
		return HEADER_H + 8;
	}

	private int boxH() {
		return this.height - HEADER_H - FOOTER_H - 16;
	}

	@Override
	protected void init() {
		int bw = 150;
		int gap = 4;
		int by = boxY() + 8;
		int bx = this.width / 2 - bw - gap / 2;
		boolean inWorld = ClientState.inWorld();

		Button newButton = Button.builder(Component.translatable("craftings_control.hub.new"),
				b -> this.minecraft.gui.setScreen(new RecipeEditorScreen(this, null)))
				.pos(bx, by).size(bw, 20).build();
		Button listButton = Button.builder(Component.translatable("craftings_control.hub.list"),
				b -> this.minecraft.gui.setScreen(new RecipeListScreen(this)))
				.pos(bx + bw + gap, by).size(bw, 20).build();
		if (!inWorld) {
			// Itens so tem componentes (icones/nomes) depois que um mundo e carregado.
			newButton.active = false;
			listButton.active = false;
			Tooltip tip = Tooltip.create(Component.translatable("craftings_control.hub.need_world"));
			newButton.setTooltip(tip);
			listButton.setTooltip(tip);
		}
		addRenderableWidget(newButton);
		addRenderableWidget(listButton);

		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.pos(this.width / 2 - 100, this.height - FOOTER_H + 7).size(200, 20).build());
	}

	/** Fundo desenhado antes dos botoes: cabecalho, rodape e o container translucido. */
	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractBackground(g, mouseX, mouseY, delta);

		// cabecalho
		g.fill(0, 0, this.width, HEADER_H, 0xA0000000);
		g.fill(0, HEADER_H - 1, this.width, HEADER_H, 0xFF6B6B6B);
		g.fill(0, HEADER_H, this.width, HEADER_H + 1, 0xFF000000);
		g.centeredText(this.font, this.title, this.width / 2, 12, 0xFFFFFFFF);

		// rodape
		int footerTop = this.height - FOOTER_H;
		g.fill(0, footerTop, this.width, this.height, 0xA0000000);
		g.fill(0, footerTop, this.width, footerTop + 1, 0xFF6B6B6B);

		// container preto meio transparente
		g.fill(boxX(), boxY(), boxX() + boxW(), boxY() + boxH(), 0xA0000000);
		Ui.outline(g, boxX(), boxY(), boxW(), boxH(), 1, 0xFF555555);
	}

	@Override
	public boolean isPauseScreen() {
		return true; // pausa o jogo (mundo singleplayer) enquanto configura
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(parent);
	}
}
