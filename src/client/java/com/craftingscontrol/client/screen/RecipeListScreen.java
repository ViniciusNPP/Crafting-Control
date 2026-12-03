package com.craftingscontrol.client.screen;

import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import com.craftingscontrol.client.ClientState;
import com.craftingscontrol.recipe.CustomRecipe;

/**
 * Lista das receitas criadas: icone do resultado (com a quantidade), ingredientes (3x item),
 * nome e lixeira. Clicar numa receita abre o editor; a lixeira apaga.
 */
public class RecipeListScreen extends Screen {
	private static final int ROW_H = 28;
	private static final int LIST_W = 340;

	private final @Nullable Screen parent;
	private @Nullable ItemIndex index;
	private double scroll;
	private int sel = -1;

	private int listX, listY, listH;

	public RecipeListScreen(@Nullable Screen parent) {
		super(Component.translatable("craftings_control.list.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		if (index == null) {
			index = ItemIndex.build(this.minecraft);
		}
		ClientState.refresh();

		listX = (this.width - LIST_W) / 2;
		listY = 28;
		listH = this.height - listY - 34;

		int bw = 150;
		int by = this.height - 28;
		addRenderableWidget(Button.builder(Component.translatable("craftings_control.list.new"),
				b -> this.minecraft.gui.setScreen(new RecipeEditorScreen(this, null)))
				.pos(this.width / 2 - bw - 2, by).size(bw, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> onClose())
				.pos(this.width / 2 + 2, by).size(bw, 20).build());
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(parent);
	}

	private List<CustomRecipe> recipes() {
		return ClientState.recipes();
	}

	private double maxScroll() {
		return Math.max(0, recipes().size() * ROW_H - listH);
	}

	private int rowAt(double mx, double my) {
		if (!Ui.in(mx, my, listX, listY, LIST_W, listH)) {
			return -1;
		}
		int idx = (int) ((my - listY + scroll) / ROW_H);
		return idx >= 0 && idx < recipes().size() ? idx : -1;
	}

	private boolean overTrash(double mx, double my, int row) {
		int y = listY + row * ROW_H - (int) scroll;
		return Ui.in(mx, my, listX + LIST_W - 24, y + 4, 20, 20);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractRenderState(g, mouseX, mouseY, delta);
		g.centeredText(this.font, this.title, this.width / 2, 12, 0xFFFFFFFF);

		g.fill(listX, listY, listX + LIST_W, listY + listH, 0xA0000000);
		Ui.outline(g, listX, listY, LIST_W, listH, 1, 0xFF555555);

		List<CustomRecipe> list = recipes();
		if (ClientState.inWorld() && !ClientState.serverHasMod()) {
			g.centeredText(this.font, Component.translatable("craftings_control.reason.server_without_mod"),
					this.width / 2, listY + listH / 2 - 4, 0xFFFF5555);
			return;
		}
		if (list.isEmpty()) {
			g.centeredText(this.font, Component.translatable("craftings_control.list.empty"),
					this.width / 2, listY + listH / 2 - 4, 0xFFAAAAAA);
			return;
		}

		int hoverRow = rowAt(mouseX, mouseY);
		@Nullable Component tooltip = null;

		g.enableScissor(listX + 1, listY + 1, listX + LIST_W - 1, listY + listH - 1);
		for (int i = 0; i < list.size(); i++) {
			int y = listY + i * ROW_H - (int) scroll;
			if (y + ROW_H < listY || y > listY + listH) {
				continue;
			}
			CustomRecipe r = list.get(i);
			if (i == hoverRow) {
				g.fill(listX + 1, y, listX + LIST_W - 1, y + ROW_H, 0x30FFFFFF);
			}
			if (i == sel) {
				Ui.outline(g, listX + 1, y, LIST_W - 2, ROW_H, 1, Ui.YELLOW);
			}

			// resultado com a quantidade no canto inferior direito
			ItemStack resultIcon = index.iconFor(r.result());
			Ui.slot(g, listX + 3, y + 3, 22); // quadrado mais claro que o fundo para destacar o resultado
			g.fakeItem(resultIcon, listX + 6, y + 6);
			g.itemDecorations(this.font, resultIcon, listX + 6, y + 6, r.count() > 1 ? String.valueOf(r.count()) : null);
			if (Ui.in(mouseX, mouseY, listX + 6, y + 6, 16, 16) && i == hoverRow) {
				tooltip = Component.literal(r.count() + "x " + index.labelFor(r.result()));
			}

			// ingredientes: "3x" + icone
			int nameW = 96;
			int ingStart = listX + 32;
			int ingEnd = listX + LIST_W - 28 - nameW - 6;
			int x = ingStart;
			for (Map.Entry<String, Integer> ing : r.ingredientCounts().entrySet()) {
				String prefix = ing.getValue() > 1 ? ing.getValue() + "x" : "";
				int w = (prefix.isEmpty() ? 0 : this.font.width(prefix) + 1) + 17;
				if (x + w > ingEnd) {
					g.text(this.font, "..", x, y + 10, Ui.GRAY, false);
					break;
				}
				if (!prefix.isEmpty()) {
					g.text(this.font, prefix, x, y + 10, Ui.WHITE, true);
				}
				int ix = x + (prefix.isEmpty() ? 0 : this.font.width(prefix) + 1);
				g.fakeItem(index.iconFor(ing.getKey()), ix, y + 6);
				if (CustomRecipe.isTag(ing.getKey())) {
					g.text(this.font, "#", ix + 10, y + 14, Ui.AQUA, true);
				}
				if (i == hoverRow && Ui.in(mouseX, mouseY, ix, y + 6, 16, 16)) {
					tooltip = Component.literal(index.labelFor(ing.getKey()));
				}
				x += w;
			}

			// nome + lixeira
			String name = Ui.fit(this.font, r.name(), nameW);
			g.text(this.font, name, listX + LIST_W - 28 - nameW, y + 10, Ui.WHITE, false);
			boolean trashHover = i == hoverRow && overTrash(mouseX, mouseY, i);
			Ui.trash(g, listX + LIST_W - 22, y + 7, trashHover && ClientState.canSave());
			if (trashHover) {
				tooltip = ClientState.canSave() ? Component.translatable("craftings_control.button.delete") : ClientState.cannotSaveReason();
			}
		}
		g.disableScissor();

		double max = maxScroll();
		if (max > 0) {
			int trackX = listX + LIST_W - 4;
			int thumbH = Math.max(12, (int) ((double) listH * listH / (list.size() * ROW_H)));
			int thumbY = listY + (int) ((listH - thumbH) * (scroll / max));
			g.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, 0xFFAAAAAA);
		}

		if (tooltip != null) {
			g.setTooltipForNextFrame(this.font, tooltip, mouseX, mouseY);
		}
	}

	private void open(int row) {
		this.minecraft.gui.setScreen(new RecipeEditorScreen(this, recipes().get(row)));
	}

	private void delete(int row) {
		if (ClientState.canSave()) {
			ClientState.delete(recipes().get(row).id());
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}
		int row = rowAt(event.x(), event.y());
		if (row >= 0 && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			sel = row;
			if (overTrash(event.x(), event.y(), row)) {
				delete(row);
			} else {
				open(row);
			}
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		scroll = Math.max(0, Math.min(maxScroll(), scroll - scrollY * ROW_H));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		int n = recipes().size();
		if (n > 0) {
			if (key == GLFW.GLFW_KEY_DOWN) {
				sel = Math.min(n - 1, sel + 1);
				ensureVisible();
				return true;
			} else if (key == GLFW.GLFW_KEY_UP) {
				sel = Math.max(0, sel - 1);
				ensureVisible();
				return true;
			} else if (sel >= 0 && sel < n) {
				if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
					open(sel);
					return true;
				} else if (key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
					delete(sel);
					return true;
				}
			}
		}
		return super.keyPressed(event);
	}

	private void ensureVisible() {
		double top = (double) sel * ROW_H;
		if (top < scroll) {
			scroll = top;
		} else if (top + ROW_H > scroll + listH) {
			scroll = top + ROW_H - listH;
		}
		scroll = Math.max(0, Math.min(maxScroll(), scroll));
	}
}
