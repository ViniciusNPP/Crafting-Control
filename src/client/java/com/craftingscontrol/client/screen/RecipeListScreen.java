package com.craftingscontrol.client.screen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import com.craftingscontrol.client.ClientState;
import com.craftingscontrol.fletching.FletchingRecipes;
import com.craftingscontrol.recipe.Attrs;
import com.craftingscontrol.recipe.CustomRecipe;
import com.craftingscontrol.recipe.Station;

/**
 * Lista das receitas criadas: icone do resultado (com a quantidade), ingredientes (3x item),
 * nome e lixeira. Clicar numa receita abre o editor; a lixeira apaga.
 */
public class RecipeListScreen extends Screen {
	private boolean ctrlDown;
	private static final int ROW_H = 28;
	private static final int LIST_W = 340;

	private final @Nullable Screen parent;
	private @Nullable ItemIndex index;
	private double scroll;
	private int sel = -1;

	private int listX, listY, listH;

	private enum Filter { ALL, VANILLA, MOD, OTHERS }

	private record Row(ClientState.Entry entry, String name) {
		CustomRecipe recipe() {
			return entry.recipe();
		}

		boolean isMod() {
			return entry.source().equals("mod");
		}

		/** Receita do jogador (a unica que pode ser apagada); as pre-prontas tambem sao "mod", mas nao sao dele. */
		boolean isStored() {
			return isMod() && !entry.preset();
		}
	}

	private static Filter filter = Filter.ALL;
	/** Bloco mostrado: id de uma {@link Station} ou {@link StationPicker#ALL}. A mesa de trabalho e o padrao. */
	private static String stationFilter = Station.CRAFTING.id();
	private @Nullable StationPicker picker;
	private @Nullable String rowsStation;
	private final Button[] filterButtons = new Button[4];
	private List<Row> rows = List.of();
	private @Nullable List<ClientState.Entry> rowsSource;
	private @Nullable Filter rowsFilter;
	private @Nullable String rowsQuery;

	private EditBox searchBox;
	private String searchText = "";
	private boolean draggingScroll;
	private static final int BAR_W = 6;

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
		ClientState.refreshAll();
		rowsSource = null;

		listX = (this.width - LIST_W) / 2;
		listY = 72;
		listH = this.height - listY - 34;

		// Filtros entre o titulo e o container, no canto esquerdo do container
		Filter[] filters = Filter.values();
		String[] keys = {"all", "vanilla", "mod", "others"};
		int fw = 58;
		for (int i = 0; i < filters.length; i++) {
			final Filter f = filters[i];
			filterButtons[i] = Button.builder(Component.translatable("craftings_control.list.filter." + keys[i]), b -> {
				filter = f;
				scroll = 0;
				sel = -1;
				updateFilterButtons();
			}).pos(listX + StationPicker.W + 4 + i * (fw + 2), listY - 46).size(fw, 18).build();
			addRenderableWidget(filterButtons[i]);
		}
		updateFilterButtons();

		picker = new StationPicker(index, listX, listY - 46, true, stationFilter, id -> {
			stationFilter = id;
			scroll = 0;
			sel = -1;
		});

		searchBox = new EditBox(this.font, listX, listY - 24, LIST_W, 20, Component.translatable("craftings_control.list.search"));
		searchBox.setMaxLength(48);
		searchBox.setHint(Component.translatable("craftings_control.list.search.hint"));
		searchBox.setValue(searchText);
		searchBox.setResponder(t -> {
			searchText = t;
			scroll = 0;
			sel = -1;
		});
		addRenderableWidget(searchBox);

		int bw = 150;
		int by = this.height - 28;
		addRenderableWidget(Button.builder(Component.translatable("craftings_control.list.new"),
				b -> this.minecraft.gui.setScreen(new RecipeEditorScreen(this, null, false,
						stationFilter.equals(StationPicker.ALL) ? Station.CRAFTING : Station.fromId(stationFilter))))
				.pos(this.width / 2 - bw - 2, by).size(bw, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> onClose())
				.pos(this.width / 2 + 2, by).size(bw, 20).build());
	}

	@Override
	public boolean isPauseScreen() {
		return true; // pausa o jogo (mundo singleplayer) enquanto a lista esta aberta
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(parent);
	}

	private void updateFilterButtons() {
		Filter[] filters = Filter.values();
		for (int i = 0; i < filters.length; i++) {
			filterButtons[i].active = filters[i] != filter;
		}
	}

	/** Linhas visiveis para o filtro atual. Nomes de receitas de fora do mod = nome do item; repetidos ganham " (n)". */
	private List<Row> recipes() {
		List<ClientState.Entry> source = ClientState.all();
		if (source != rowsSource || rowsFilter != filter || !searchText.equals(rowsQuery) || !stationFilter.equals(rowsStation)) {
			Map<String, Integer> seen = new HashMap<>();
			List<Row> all = new ArrayList<>();
			for (ClientState.Entry e : source) {
				String name = e.recipe().name();
				if (!e.source().equals("mod") || e.preset()) {
					String base = index.labelFor(e.recipe().result());
					int n = seen.merge(base, 1, Integer::sum) - 1;
					name = n == 0 ? base : base + " (" + n + ")";
				}
				all.add(new Row(e, name));
			}
			List<Row> out = new ArrayList<>();
			String q = searchText.trim().toLowerCase(java.util.Locale.ROOT);
			for (Row r : all) {
				if (!stationFilter.equals(StationPicker.ALL) && !r.recipe().station().id().equals(stationFilter)) {
					continue;
				}
				if (!q.isEmpty() && !r.name().toLowerCase(java.util.Locale.ROOT).contains(q)) {
					continue;
				}
				String src = r.entry().source();
				boolean ok = switch (filter) {
					case ALL -> true;
					case VANILLA -> src.equals("vanilla");
					case MOD -> src.equals("mod");
					case OTHERS -> src.equals("other");
				};
				if (ok) {
					out.add(r);
				}
			}
			rows = out;
			rowsSource = source;
			rowsFilter = filter;
			rowsQuery = searchText;
			rowsStation = stationFilter;
		}
		return rows;
	}

	private double maxScroll() {
		return Math.max(0, recipes().size() * ROW_H - listH);
	}

	private int rowAt(double mx, double my) {
		int w = maxScroll() > 0 ? LIST_W - BAR_W - 2 : LIST_W; // a barra de rolagem fica fora da area clicavel das linhas
		if (!Ui.in(mx, my, listX, listY, w, listH)) {
			return -1;
		}
		int idx = (int) ((my - listY + scroll) / ROW_H);
		return idx >= 0 && idx < recipes().size() ? idx : -1;
	}

	private boolean overTrash(double mx, double my, int row) {
		int y = listY + row * ROW_H - (int) scroll;
		return Ui.in(mx, my, listX + LIST_W - 24, y + 4, 14, 20);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		boolean pickerOpen = picker != null && picker.isOpen();
		int realX = mouseX, realY = mouseY;
		if (pickerOpen) {
			mouseX = -10000; // a lista aberta fica por cima: o resto da tela nao reage ao mouse
			mouseY = -10000;
		}
		super.extractRenderState(g, mouseX, mouseY, delta);
		g.centeredText(this.font, this.title, this.width / 2, 12, 0xFFFFFFFF);

		g.fill(listX, listY, listX + LIST_W, listY + listH, 0xA0000000);
		Ui.outline(g, listX, listY, LIST_W, listH, 1, 0xFF555555);

		List<Row> list = recipes();
		if (ClientState.inWorld() && !ClientState.serverHasMod()) {
			g.centeredText(this.font, Component.translatable("craftings_control.reason.server_without_mod"),
					this.width / 2, listY + listH / 2 - 4, 0xFFFF5555);
			renderPicker(g, realX, realY);
			return;
		}
		if (list.isEmpty()) {
			g.centeredText(this.font, Component.translatable("craftings_control.list.empty"),
					this.width / 2, listY + listH / 2 - 4, 0xFFAAAAAA);
			renderPicker(g, realX, realY);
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
			Row row = list.get(i);
			CustomRecipe r = row.recipe();
			if (!row.entry().editable()) {
				g.fill(listX + 1, y, listX + LIST_W - 1, y + ROW_H, 0x80B03030); // vermelho: nao editavel
			}
			if (i == hoverRow) {
				g.fill(listX + 1, y, listX + LIST_W - 1, y + ROW_H, 0x30FFFFFF);
			}
			if (i == sel) {
				Ui.outline(g, listX + 1, y, LIST_W - 2, ROW_H, 1, Ui.YELLOW);
			}

			// resultado com a quantidade no canto inferior direito
			ItemStack withPotion = Attrs.takesEffect(r.result()) && !CustomRecipe.isTag(r.result())
					? FletchingRecipes.stackOf(r.result(), r.potionAt(CustomRecipe.RESULT_SLOT), 1) : null;
			ItemStack resultIcon = withPotion != null ? withPotion : index.iconFor(r.result()).copy();
			List<String> enchants = r.enchantsAt(CustomRecipe.RESULT_SLOT);
			if (!enchants.isEmpty() && this.minecraft != null && this.minecraft.level != null) {
				Attrs.applyEnchants(enchants, resultIcon, this.minecraft.level.registryAccess());
			}
			Ui.slot(g, listX + 3, y + 3, 22); // quadrado mais claro que o fundo para destacar o resultado
			g.fakeItem(resultIcon, listX + 6, y + 6);
			g.itemDecorations(this.font, resultIcon, listX + 6, y + 6, r.count() > 1 ? String.valueOf(r.count()) : null);
			if (Ui.in(mouseX, mouseY, listX + 6, y + 6, 16, 16) && i == hoverRow) {
				tooltip = Component.literal(resultTip(r, enchants));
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
			String name = Ui.fit(this.font, row.name(), nameW);
			g.text(this.font, name, listX + LIST_W - 28 - nameW, y + 10, Ui.WHITE, false);
			boolean disabled = row.entry().disabled();
			if (disabled) {
				g.fill(listX + 1, y, listX + LIST_W - 1, y + ROW_H, 0xA0000000); // escurece: receita desligada
			}
			boolean actionHover = i == hoverRow && overTrash(mouseX, mouseY, i);
			if (row.isStored()) {
				Ui.trash(g, listX + LIST_W - 22, y + 7, actionHover && ClientState.canSave());
				if (actionHover) {
					tooltip = ClientState.canSave() ? Component.translatable("craftings_control.button.delete") : ClientState.cannotSaveReason();
				}
			} else if (row.entry().preset()) {
				Ui.eye(g, listX + LIST_W - 25, y + 8, !disabled, actionHover && ClientState.canSave());
				if (actionHover) {
					tooltip = ClientState.canSave()
							? Component.translatable(disabled ? "craftings_control.list.enable" : "craftings_control.list.disable")
							: ClientState.cannotSaveReason();
				}
			}
			if (tooltip == null && i == hoverRow && !row.entry().editable()) {
				tooltip = Component.translatable("craftings_control.list.not_editable");
			}
		}
		g.disableScissor();

		double max = maxScroll();
		if (max > 0) {
			int trackX = listX + LIST_W - BAR_W - 1;
			g.fill(trackX, listY + 1, trackX + BAR_W, listY + listH - 1, 0xFF202020);
			int thumbH = Math.max(12, (int) ((double) listH * listH / (list.size() * ROW_H)));
			int thumbY = listY + (int) ((listH - thumbH) * (scroll / max));
			g.fill(trackX + 1, thumbY, trackX + BAR_W - 1, thumbY + thumbH, draggingScroll ? 0xFFFFFFFF : 0xFFAAAAAA);
		}

		if (tooltip != null && !pickerOpen) {
			g.setTooltipForNextFrame(this.font, tooltip, mouseX, mouseY);
		}
		renderPicker(g, realX, realY);
	}

	/** O seletor de bloco e desenhado mesmo com a lista vazia, para sempre dar para trocar de bloco. */
	private void renderPicker(GuiGraphicsExtractor g, int mx, int my) {
		if (picker != null) {
			picker.render(g, this.font, mx, my);
		}
	}

	private void open(int idx) {
		Row row = recipes().get(idx);
		if (!row.entry().editable()) {
			return;
		}
		if (row.isStored()) {
			this.minecraft.gui.setScreen(new RecipeEditorScreen(this, row.recipe(), true));
		} else {
			// Receita do jogo, de outro mod ou pre-pronta: abre como modelo; ao salvar vira uma receita do mod que a substitui.
			CustomRecipe r = row.recipe();
			CustomRecipe template = new CustomRecipe(row.name(), CustomRecipe.makeId(row.name()), r.shapeless(), r.cells(),
					r.result(), r.count(), "", row.entry().origin(), r.station(), r.time(), r.extra(), r.minCount(), r.maxCount());
			this.minecraft.gui.setScreen(new RecipeEditorScreen(this, template, false));
		}
	}

	private void delete(int idx) {
		Row row = recipes().get(idx);
		if (row.isStored() && ClientState.canSave()) {
			ClientState.delete(row.recipe().id());
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (picker != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && picker.click(event.x(), event.y())) {
			return true;
		}
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}
		if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && maxScroll() > 0
				&& Ui.in(event.x(), event.y(), listX + LIST_W - BAR_W - 1, listY, BAR_W + 1, listH)) {
			draggingScroll = true;
			scrollToMouse(event.y());
			return true;
		}
		int row = rowAt(event.x(), event.y());
		if (row >= 0 && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			sel = row;
			Row clicked = recipes().get(row);
			if (clicked.isStored() && overTrash(event.x(), event.y(), row)) {
				delete(row);
			} else if (clicked.entry().preset() && overTrash(event.x(), event.y(), row)) {
				if (ClientState.canSave()) {
					ClientState.setPresetEnabled(clicked.entry().origin(), clicked.entry().disabled());
				}
			} else {
				open(row);
			}
			return true;
		}
		return false;
	}

	private void scrollToMouse(double my) {
		int thumbH = Math.max(12, (int) ((double) listH * listH / (recipes().size() * ROW_H)));
		double t = (my - listY - thumbH / 2.0) / Math.max(1, listH - thumbH);
		scroll = Math.max(0, Math.min(maxScroll(), t * maxScroll()));
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (draggingScroll) {
			scrollToMouse(event.y());
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		draggingScroll = false;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		scroll = Math.max(0, Math.min(maxScroll(), scroll - scrollY * ROW_H));
		return true;
	}

	/** "3x Nome (efeito)" e, com encantamentos, uma seta: v fechado, ^ (segurando Ctrl) com a lista. */
	private String resultTip(CustomRecipe r, List<String> enchants) {
		StringBuilder sb = new StringBuilder(r.count() + "x " + index.labelFor(r.result()));
		String potion = r.potionAt(CustomRecipe.RESULT_SLOT);
		if (Attrs.takesEffect(r.result()) && Attrs.isFx(potion)) {
			Attrs.FxEntry e = Attrs.fxEntry(potion);
			sb.append(" (").append(e != null ? e.name().getString() : potion).append(')');
		} else if (Attrs.takesEffect(r.result()) && !potion.isEmpty() && !potion.equals(CustomRecipe.POTION_AUTO)
				&& !potion.equals(CustomRecipe.POTION_NONE)) {
			sb.append(" (").append(potion.substring(potion.indexOf(':') + 1).replace('_', ' ')).append(')');
		}
		if (!enchants.isEmpty()) {
			sb.append(ctrlDown ? " \u2191" : " \u2193");
			if (ctrlDown) {
				for (String t : enchants) {
					sb.append("\n\u2022 ").append(AttrPanel.enchantText(t));
				}
			}
		}
		return sb.toString();
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		if (event.key() == GLFW.GLFW_KEY_LEFT_CONTROL || event.key() == GLFW.GLFW_KEY_RIGHT_CONTROL) {
			ctrlDown = false;
		}
		return super.keyReleased(event);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (key == GLFW.GLFW_KEY_LEFT_CONTROL || key == GLFW.GLFW_KEY_RIGHT_CONTROL) {
			ctrlDown = true;
		}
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
				} else if (key == GLFW.GLFW_KEY_DELETE && !searchBox.isFocused()) {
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
