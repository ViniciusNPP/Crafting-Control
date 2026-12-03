package com.craftingscontrol.client.screen;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import com.craftingscontrol.client.ClientState;

/** Tela de configuracao do mod (aberta pelo Mod Menu): nova receita, lista de receitas. */
public class HubScreen extends Screen {
	private final @Nullable Screen parent;

	public HubScreen(@Nullable Screen parent) {
		super(Component.translatable("craftings_control.hub.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int w = 200;
		int x = (this.width - w) / 2;
		int y = this.height / 2 - 30;
		addRenderableWidget(Button.builder(Component.translatable("craftings_control.hub.new"),
				b -> this.minecraft.gui.setScreen(new RecipeEditorScreen(this, null))).pos(x, y).size(w, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("craftings_control.hub.list"),
				b -> this.minecraft.gui.setScreen(new RecipeListScreen(this))).pos(x, y + 24).size(w, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).pos(x, y + 58).size(w, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractRenderState(g, mouseX, mouseY, delta);
		g.centeredText(this.font, this.title, this.width / 2, this.height / 2 - 70, 0xFFFFFFFF);
		g.centeredText(this.font, Component.translatable("craftings_control.hub.info"), this.width / 2, this.height / 2 - 56, 0xFFAAAAAA);
		if (!ClientState.inWorld()) {
			g.centeredText(this.font, Component.translatable("craftings_control.hub.offline"), this.width / 2, this.height / 2 - 44, 0xFFFFFF55);
		}
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(parent);
	}
}
