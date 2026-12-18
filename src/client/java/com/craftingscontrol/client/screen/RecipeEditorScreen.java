package com.craftingscontrol.client.screen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import net.minecraft.util.Util;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.craftingscontrol.client.ClientState;
import com.craftingscontrol.fletching.FletchingRecipes;
import com.craftingscontrol.recipe.Attrs;
import com.craftingscontrol.recipe.CustomRecipe;
import com.craftingscontrol.recipe.Station;

/**
 * Editor visual de receitas: grade 3x3 -> seta -> resultado, botoes Limpar/Salvar/Voltar,
 * campo de busca com alternancia lista/tabela e a lista de resultados.
 *
 * <p>Teclado: Tab alterna entre busca / resultados / grade; setas navegam; Enter seleciona/insere;
 * Delete ou Backspace remove. Mouse: esquerdo seleciona/insere, direito remove.
 */
public class RecipeEditorScreen extends Screen {
	private static final int COLS = 8;
	private static final int CELL_W = 40;
	private static final int CELL_H = 30;
	private static final int LIST_ROW_H = 20;
	private static final int SCROLL_W = 6;
	/** Largura da fileira de botoes (igual a do painel da mesa de trabalho). */
	private static final int BUTTONS_W = 188;

	/** Lembra a ultima visualizacao escolhida (tabela por padrao). */
	private static boolean tableView = true;

	private enum Zone { SEARCH, RESULTS, GRID }

	private final @Nullable Screen parent;
	private final @Nullable CustomRecipe editing;
	/** {@code true} se {@code editing} ja esta salva no mod (habilita "Delete"); {@code false} para receitas do jogo. */
	private final boolean stored;
	private final Station station;

	// Estado da receita
	private final String[] cells = new String[CustomRecipe.SIZE];
	private String resultId = "";
	private int resultCount = 0;
	private boolean shapeless;
	/** Tempo de cozimento digitado (em segundos), conservado quando a tela e redesenhada. */
	private String timeText;

	// Busca
	private @Nullable ItemIndex index;
	private List<SearchEntry> filtered = List.of();
	private String searchText = "";
	private @Nullable SearchEntry held;

	// Navegacao
	private Zone zone = Zone.SEARCH;
	private int resultSel = -1;
	private int gridSel = 0; // 0..8 = grade, 9 = resultado
	private double scroll;
	private boolean draggingScroll;

	// Arrastar com o botao pressionado: 0 = nada, 1 = esquerdo (adiciona/remove), 2 = direito (remove)
	private int dragMode;
	// Segurar no quadrado de resultado: +1 aumenta, -1 diminui, 0 nada
	private int holdResult;
	private long holdStart;
	private long nextRepeat;

	// Widgets
	private EditBox searchBox;
	private Button clearButton;
	private Button saveButton;
	private @Nullable Button deleteButton;
	private Button backButton;
	private @Nullable EditBox timeBox;
	// Quantidade minima e maxima de crafts de uma vez (campos manuais: so aparecem onde a receita escala)
	private String minText = "1";
	private String maxText = "1";
	private @Nullable EditBox minBox;
	private @Nullable EditBox maxBox;
	private @Nullable StationPicker picker;

	// Pedra de amolar: modo (CustomRecipe.GRIND_*), o que o desencantar passa (PASS_*) e quais itens sao gastos
	private int grindMode = CustomRecipe.GRIND_REPAIR;
	private int grindPass = CustomRecipe.PASS_ALL;
	private boolean consumeTop = true;
	private boolean consumeBottom = true;
	// Mesa de flecheiro: pocao da flecha com efeito
	private final String[] potions = new String[CustomRecipe.SIZE + 1];
	/** Campos: 0-2 = ingredientes, 3 = resultado. */
	private final String[] enchants = new String[CustomRecipe.SIZE + 1];
	private @Nullable AttrPanel panel;
	private boolean altDown;
	private boolean ctrlDown;
	private boolean cDown;
	/** Item pego com Ctrl + C + clique: leva o efeito e os encantamentos do quadrado de origem. */
	private boolean heldCopy;
	private String heldPotion = "";
	private String heldEnchants = "";
	/** Campos de efeito de ingrediente com que o layout foi montado. */
	private @Nullable OptionBox modeBox;
	private @Nullable OptionBox passBox;
	private static final int[] MODE_ORDER = {CustomRecipe.GRIND_REPAIR, CustomRecipe.GRIND_DISENCHANT, CustomRecipe.GRIND_CRAFT};
	private static final String[] MODE_KEYS = {"repair", "disenchant", "craft"};
	private static final String[] PASS_KEYS = {"all", "top", "down"};
	private static final TagKey<Item> DURABLE = TagKey.create(Registries.ITEM, Identifier.withDefaultNamespace("enchantable/durability"));

	// Layout
	private int panelX, panelY, buttonsY, searchY, listX, listY, listW, listH;

	// Dialogo "Nome da receita"
	private boolean dialogOpen;
	private @Nullable EditBox nameBox;
	private String dialogError = "";
	/** Item principal escolhido manualmente ("" = automatico). */
	private String unlockChoice = "";
	private boolean unlockPopup;
	/** Modo "escolher novo item principal" (so na edicao): tudo escurece, so a grade fica ativa. */
	private boolean pickingMain;
	/** Historico dos itens principais anteriores desta edicao (limpo ao salvar/sair). */
	private final List<String> mainHistory = new ArrayList<>();

	// Mensagem curta
	private String status = "";
	private long statusUntil;

	public RecipeEditorScreen(@Nullable Screen parent, @Nullable CustomRecipe editing) {
		this(parent, editing, editing != null);
	}

	public RecipeEditorScreen(@Nullable Screen parent, @Nullable CustomRecipe editing, boolean stored) {
		this(parent, editing, stored, Station.CRAFTING);
	}

	/** {@code newStation}: bloco da receita nova (ignorado ao editar: vale o da receita). */
	public RecipeEditorScreen(@Nullable Screen parent, @Nullable CustomRecipe editing, boolean stored, Station newStation) {
		super(Component.translatable(editing == null ? "craftings_control.editor.title_new" : "craftings_control.editor.title_edit"));
		this.parent = parent;
		this.editing = editing;
		this.stored = stored;
		this.station = editing != null ? editing.station() : newStation;
		this.timeText = formatSeconds(editing != null ? editing.cookTime() : station.defaultTime());
		if (editing != null) {
			unlockChoice = editing.unlock();
			minText = String.valueOf(editing.minCount());
			maxText = String.valueOf(editing.maxCount());
			for (int i = 0; i < potions.length; i++) {
				potions[i] = editing.potionAt(i);
				enchants[i] = String.join(",", editing.enchantsAt(i));
			}
		}
		Arrays.fill(cells, "");
		if (editing != null) {
			for (int i = 0; i < CustomRecipe.SIZE; i++) {
				cells[i] = editing.cells().get(i);
			}
			resultId = editing.result();
			resultCount = editing.count();
			shapeless = editing.shapeless();
			if (station == Station.GRINDSTONE) {
				grindMode = editing.grindMode();
				grindPass = editing.grindPass();
				consumeTop = editing.consumesTop();
				consumeBottom = editing.consumesBottom();
			}
		}
		forceCells();
	}

	// ---------------------------------------------------------------- pedra de amolar

	private boolean grind() {
		return station == Station.GRINDSTONE;
	}

	/** Tem campos Min./Max.: mesa de flecheiro e pedra de amolar em modo craft. */
	private boolean scaleVisible() {
		return !station.cooking() && (!grind() || grindMode == CustomRecipe.GRIND_CRAFT);
	}

	private static int parseCount(String text) {
		try {
			return Math.max(1, Math.min(64, Integer.parseInt(text.trim())));
		} catch (NumberFormatException e) {
			return 1;
		}
	}

	private int minValue() {
		return scaleVisible() ? parseCount(minText) : 1;
	}

	private int maxValue() {
		return scaleVisible() ? Math.max(minValue(), parseCount(maxText)) : 1;
	}

	/** Centralizado com a seta, na parte de baixo do painel. */
	private int scaleX() { return arrowX() + 11 - 47; }
	private int scaleY() { return panelY + panelH() - 20; }

	private void createScaleWidgets() {
		minBox = null;
		maxBox = null;
		if (station.cooking()) {
			return;
		}
		minBox = new EditBox(this.font, scaleX() + 19, scaleY(), 24, 14, Component.translatable("craftings_control.editor.min"));
		minBox.setMaxLength(2);
		minBox.setValue(minText);
		minBox.setResponder(t -> minText = t);
		maxBox = new EditBox(this.font, scaleX() + 68, scaleY(), 24, 14, Component.translatable("craftings_control.editor.max"));
		maxBox.setMaxLength(2);
		maxBox.setValue(maxText);
		maxBox.setResponder(t -> maxText = t);
	}

	/** Campo de texto com foco (tempo, minimo ou maximo), se algum. */
	private @Nullable EditBox activeBox() {
		if (timeBox != null && timeBox.isFocused()) {
			return timeBox;
		}
		if (scaleVisible()) {
			for (EditBox box : new EditBox[] {minBox, maxBox}) {
				if (box != null && box.isFocused()) {
					return box;
				}
			}
		}
		return null;
	}

	private void unfocusScale() {
		for (EditBox box : new EditBox[] {minBox, maxBox}) {
			if (box != null) {
				box.setFocused(false);
			}
		}
	}

	private void drawScale(GuiGraphicsExtractor g, int mx, int my) {
		g.text(this.font, Component.translatable("craftings_control.editor.min").getString(), scaleX(), scaleY() + 3, Ui.TEXT_DARK, false);
		g.text(this.font, Component.translatable("craftings_control.editor.max").getString(), scaleX() + 49, scaleY() + 3, Ui.TEXT_DARK, false);
		minBox.extractRenderState(g, mx, my, 0f);
		maxBox.extractRenderState(g, mx, my, 0f);
		if (Ui.in(mx, my, scaleX(), scaleY(), 94, 14)) {
			g.setTooltipForNextFrame(this.font, Component.translatable("craftings_control.editor.scale.tip"), mx, my);
		}
	}

	private boolean fletch() {
		return station == Station.FLETCHING;
	}

	/** Pocao ja escolhida para o quadrado (poison por padrao). */
	private String potionOf(int slot) {
		return potions[slot] == null || potions[slot].isEmpty() ? CustomRecipe.POTION_AUTO : potions[slot];
	}

	private String slotItem(int slot) {
		return slot == CustomRecipe.RESULT_SLOT ? shownResult() : cells[slot];
	}

	/** O item do quadrado aceita um efeito de pocao (pocoes e flecha com efeito)? */
	private boolean canEffect(int slot) {
		String id = slotItem(slot);
		return !id.isEmpty() && Attrs.takesEffect(id);
	}

	/** Todo item (nao tag) aceita encantamentos; o resultado automatico da pedra de amolar nao. */
	private boolean canEnchant(int slot) {
		String id = slotItem(slot);
		return !id.isEmpty() && !CustomRecipe.isTag(id) && !(slot == CustomRecipe.RESULT_SLOT && autoResult());
	}

	private boolean potionSlot(int slot) {
		return canEffect(slot);
	}

	private List<String> enchantsOf(int slot) {
		return enchants[slot] == null ? List.of() : Attrs.split(enchants[slot]);
	}

	/** Nome do item do quadrado, com o efeito e (segurando Ctrl) os encantamentos escolhidos. */
	private String cellLabel(int slot, String id) {
		StringBuilder sb = new StringBuilder(AttrPanel.itemName(index, id, potionSlot(slot) ? effMode(slot) : CustomRecipe.POTION_AUTO));
		if (ctrlDown) {
			for (String t : enchantsOf(slot)) {
				sb.append("\n\u2022 ").append(AttrPanel.enchantText(t));
			}
		}
		return sb.toString();
	}

	/** Efeitos e encantamentos escolhidos, no formato do campo "extra" da receita. */
	private String attrExtra() {
		String[] p = new String[CustomRecipe.SIZE + 1];
		String[] e = new String[CustomRecipe.SIZE + 1];
		Arrays.fill(p, "");
		Arrays.fill(e, "");
		for (int slot = 0; slot < p.length; slot++) {
			if (slotItem(slot).isEmpty()) {
				continue;
			}
			if (canEffect(slot) && !potionOf(slot).equals(CustomRecipe.POTION_AUTO)) {
				p[slot] = potionOf(slot);
			}
			if (canEnchant(slot)) {
				e[slot] = enchants[slot] == null ? "" : enchants[slot];
			}
		}
		return CustomRecipe.encodeAttrs(p, e);
	}

	/** Altura do painel da mesa de flecheiro: quadrados, setas e a linha Min./Max. */
	private int fletchPanelH() {
		return 100;
	}

	/** Icone de um item com o efeito e os encantamentos escolhidos (quadrado 0-8 ou 9); sem nada, o icone normal. */
	/** Efeito mostrado no quadrado: a flecha com efeito "automatica" do resultado segue a pocao do craft. */
	private String effMode(int slot) {
		String mode = potionOf(slot);
		if (slot == CustomRecipe.RESULT_SLOT && fletch() && mode.equals(CustomRecipe.POTION_AUTO)
				&& shownResult().equals(CustomRecipe.TIPPED_ARROW)) {
			String[] modes = new String[CustomRecipe.SIZE];
			for (int i = 0; i < modes.length; i++) {
				modes[i] = potionOf(i);
			}
			String auto = AttrPanel.autoMode(cells, modes);
			return auto.isEmpty() ? mode : auto;
		}
		return mode;
	}

	private ItemStack iconWithPotion(String id, int slot) {
		if (CustomRecipe.isTag(id)) {
			return iconFor(id);
		}
		ItemStack stack = potionSlot(slot) ? FletchingRecipes.stackOf(id, effMode(slot), 1) : null;
		if (stack == null) {
			stack = iconFor(id).copy();
		}
		List<String> list = enchantsOf(slot);
		if (!list.isEmpty() && this.minecraft != null && this.minecraft.level != null) {
			Attrs.applyEnchants(list, stack, this.minecraft.level.registryAccess());
		}
		return stack;
	}

	/** Icone do resultado; efeito e encantamentos escolhidos aparecem nele. */
	private ItemStack resultIcon(String id) {
		return iconWithPotion(id, CustomRecipe.RESULT_SLOT);
	}

	// ---------------------------------------------------------------- atalhos de efeito e encantamento

	private void trackKey(int key, boolean down) {
		if (key == GLFW.GLFW_KEY_LEFT_ALT || key == GLFW.GLFW_KEY_RIGHT_ALT) {
			altDown = down;
		} else if (key == GLFW.GLFW_KEY_LEFT_CONTROL || key == GLFW.GLFW_KEY_RIGHT_CONTROL) {
			ctrlDown = down;
		} else if (key == GLFW.GLFW_KEY_C) {
			cDown = down;
		}
	}

	/** Quadrado de craft (0-8) ou resultado (9) sob o mouse com um item; -1 se nenhum. */
	private int attrSlotAt(double mx, double my) {
		int slot = gridSlotAt(mx, my);
		if (slot < 0 && Ui.in(mx, my, resultX(), resultY(), 26, 26)) {
			slot = CustomRecipe.RESULT_SLOT;
		}
		return slot >= 0 && !slotItem(slot).isEmpty() ? slot : -1;
	}

	private boolean panelBlocks(int mx, int my) {
		return panel != null && panel.over(mx, my);
	}

	private void openPanel(int slot, AttrPanel.Mode mode) {
		boolean effect = canEffect(slot);
		boolean enchant = canEnchant(slot);
		if (!effect && !enchant) {
			say("craftings_control.status.no_attrs");
			return;
		}
		boolean result = slot == CustomRecipe.RESULT_SLOT;
		int ax = result ? resultX() + 30 : slotX(slot) + 22;
		int ay = result ? resultY() : slotY(slot);
		panel = new AttrPanel(ax, ay, this.width, this.height, mode, effect, enchant, fletch(),
				potions[slot] == null ? "" : potions[slot], enchantsOf(slot),
				token -> potions[slot] = token.equals(CustomRecipe.POTION_AUTO) || token.equals(CustomRecipe.POTION_NONE) && !fletch() ? "" : token,
				list -> enchants[slot] = String.join(",", list));
	}

	/** Ctrl + C + clique: pega o item do quadrado com o efeito e os encantamentos dele. */
	private boolean copyFrom(int slot) {
		SearchEntry entry = index.entryFor(slotItem(slot));
		if (entry == null) {
			return false;
		}
		held = entry;
		heldCopy = true;
		heldPotion = potions[slot] == null ? "" : potions[slot];
		heldEnchants = enchants[slot] == null ? "" : enchants[slot];
		return true;
	}

	private void drawBubbles(GuiGraphicsExtractor g, int x, int y) {
		g.fill(x + 1, y + 3, x + 4, y + 6, 0xFFFF55FF);
		g.fill(x + 4, y + 1, x + 7, y + 4, 0xFF55FFFF);
		g.fill(x + 4, y + 5, x + 7, y + 8, 0xFFFFFF55);
	}

	private void drawMini(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(0.5f, 0.5f);
		g.fakeItem(stack, 0, 0);
		g.pose().popMatrix();
	}

	/** Icones de atalho (Alt: bolhas, Ctrl: livro) embaixo a direita e o que foi escolhido em cima a direita. */
	private void drawAttrBadges(GuiGraphicsExtractor g, int sx, int sy, int size, int slot) {
		if (slotItem(slot).isEmpty()) {
			return;
		}
		if (altDown && canEffect(slot)) {
			drawBubbles(g, sx + size - 9, sy + size - 9);
		}
		if (ctrlDown && canEnchant(slot)) {
			drawMini(g, new ItemStack(Items.ENCHANTED_BOOK), sx + size - 9, sy + size - 9);
		}
		int right = sx + size - 9;
		if (canEffect(slot) && !potionOf(slot).equals(CustomRecipe.POTION_AUTO) && !potionOf(slot).equals(CustomRecipe.POTION_NONE)) {
			ItemStack potion = FletchingRecipes.stackOf("minecraft:potion", potionOf(slot), 1);
			if (potion != null) {
				drawMini(g, potion, right, sy + 1);
				right -= 8;
			}
		}
		if (!enchantsOf(slot).isEmpty()) {
			drawMini(g, new ItemStack(Items.ENCHANTED_BOOK), right, sy + 1);
		}
	}

	/** Reparar e desencantar nao escolhem o resultado: ele sai do que esta nos quadrados. */
	private boolean autoResult() {
		return grind() && grindMode != CustomRecipe.GRIND_CRAFT;
	}

	private String shownResult() {
		if (grind() && grindMode == CustomRecipe.GRIND_REPAIR) {
			return cells[0];
		}
		if (grind() && grindMode == CustomRecipe.GRIND_DISENCHANT) {
			return "minecraft:enchanted_book";
		}
		return resultId;
	}

	private int shownCount() {
		return autoResult() ? 1 : resultCount;
	}

	/** Desencantar: o quadrado de baixo e sempre um livro. */
	private void forceCells() {
		if (grind() && grindMode == CustomRecipe.GRIND_DISENCHANT) {
			cells[1] = "minecraft:book";
		}
	}

	private boolean lockedCell(int i) {
		return grind() && grindMode == CustomRecipe.GRIND_DISENCHANT && i == 1;
	}

	/** Reparar so aceita em cima itens com durabilidade (tag minecraft:enchantable/durability). */
	private boolean isDurable(String id) {
		if (CustomRecipe.isTag(id)) {
			return id.equals("#minecraft:enchantable/durability");
		}
		return iconFor(id).is(DURABLE);
	}

	private boolean topConsumed() {
		return consumeTop || (grind() && grindMode == CustomRecipe.GRIND_REPAIR); // reparar sempre leva o item de cima
	}

	private void setGrindMode(int mode) {
		if (mode == grindMode) {
			return;
		}
		if (grindMode == CustomRecipe.GRIND_DISENCHANT && cells[1].equals("minecraft:book")) {
			cells[1] = "";
		}
		grindMode = mode;
		if (mode == CustomRecipe.GRIND_REPAIR && !cells[0].isEmpty() && !isDurable(cells[0])) {
			cells[0] = "";
		}
		forceCells();
	}

	private boolean optionOpen() {
		return (modeBox != null && modeBox.isOpen()) || (passBox != null && passBox.isOpen());
	}

	private int checkX() { return panelX + 14; }
	private int checkY(int i) { return slotY(i) + 3; }

	private void createGrindWidgets() {
		modeBox = null;
		passBox = null;
		if (!grind()) {
			return;
		}
		List<Component> modes = new ArrayList<>();
		for (String key : MODE_KEYS) {
			modes.add(Component.translatable("craftings_control.grind.mode." + key));
		}
		int modeIndex = Arrays.stream(MODE_ORDER).boxed().toList().indexOf(grindMode);
		List<Component> modeTips = new ArrayList<>();
		for (String key : MODE_KEYS) {
			modeTips.add(Component.translatable("craftings_control.grind.mode." + key + ".tip"));
		}
		modeBox = new OptionBox(panelX + 134, panelY + 35, 60, 16, modes, modeTips, modeIndex, i -> setGrindMode(MODE_ORDER[i]));
		List<Component> passes = new ArrayList<>();
		for (String key : PASS_KEYS) {
			passes.add(Component.translatable("craftings_control.grind.pass." + key));
		}
		List<Component> passTips = new ArrayList<>();
		for (String key : PASS_KEYS) {
			passTips.add(Component.translatable("craftings_control.grind.pass." + key + ".tip"));
		}
		passBox = new OptionBox(panelX + 60, panelY + 56, 36, 14, passes, passTips, grindPass, i -> grindPass = i);
	}

	private void drawGrindControls(GuiGraphicsExtractor g, int mx, int my) {
		for (int i = 0; i < 2; i++) {
			boolean fixed = i == 0 && grindMode == CustomRecipe.GRIND_REPAIR;
			boolean hover = Ui.in(mx, my, checkX(), checkY(i), 12, 12);
			Ui.checkbox(g, checkX(), checkY(i), i == 0 ? topConsumed() : consumeBottom, fixed, hover);
			if (hover) {
				g.setTooltipForNextFrame(this.font, Component.translatable(fixed ? "craftings_control.grind.consume.fixed"
						: "craftings_control.grind.consume"), mx, my);
			}
		}
		if (modeBox != null) {
			modeBox.renderBox(g, this.font, mx, my);
			if (modeBox.tipAt(mx, my) != null) {
				g.setTooltipForNextFrame(this.font, modeBox.tipAt(mx, my), mx, my);
			}
		}
		if (passBox != null && grindMode == CustomRecipe.GRIND_DISENCHANT) {
			passBox.renderBox(g, this.font, mx, my);
			if (passBox.tipAt(mx, my) != null) {
				g.setTooltipForNextFrame(this.font, passBox.tipAt(mx, my), mx, my);
			}
		}
	}

	/** Clique nos controles da pedra de amolar; {@code true} se foi consumido. */
	private boolean grindClick(double mx, double my, boolean left) {
		if (!grind() || modeBox == null || passBox == null) {
			return false;
		}
		boolean passVisible = grindMode == CustomRecipe.GRIND_DISENCHANT;
		if (modeBox.isOpen()) {
			return modeBox.click(mx, my);
		}
		if (passBox.isOpen()) {
			return passBox.click(mx, my);
		}
		if (modeBox.click(mx, my) || (passVisible && passBox.click(mx, my))) {
			return true;
		}
		if (left) {
			for (int i = 0; i < 2; i++) {
				if (Ui.in(mx, my, checkX(), checkY(i), 12, 12)) {
					if (i == 0 && grindMode != CustomRecipe.GRIND_REPAIR) {
						consumeTop = !consumeTop;
					} else if (i == 1) {
						consumeBottom = !consumeBottom;
					}
					return true;
				}
			}
		}
		return false;
	}

	// ---------------------------------------------------------------- init / layout

	@Override
	protected void init() {
		if (index == null) {
			index = ItemIndex.build(this.minecraft);
		}
		ClientState.refresh();

		listW = COLS * CELL_W + SCROLL_W + 4;
		int fixed = panelH() + 4 + 20 + 4 + 20 + 2 + (editing != null ? MAIN_ROW_H : 0);
		listH = Math.max(40, Math.min(3 * CELL_H, this.height - 20 - fixed));
		int top = Math.max(16, (this.height - (fixed + listH)) / 2);

		panelX = (this.width - panelW()) / 2;
		panelY = top;
		buttonsY = panelY + panelH() + 4;
		searchY = buttonsY + 24 + (editing != null ? MAIN_ROW_H : 0);
		listX = (this.width - listW) / 2;
		listY = searchY + 22;

		// Botoes: Limpar, Salvar, [Deletar], Voltar
		int count = stored ? 4 : 3;
		int gap = 4;
		int bw = (BUTTONS_W - gap * (count - 1)) / count;
		int bx = (this.width - BUTTONS_W) / 2;
		clearButton = Button.builder(Component.translatable("craftings_control.button.clear"), b -> clearAll())
				.pos(bx, buttonsY).size(bw, 20).build();
		bx += bw + gap;
		saveButton = Button.builder(Component.translatable("craftings_control.button.save"), b -> openDialog())
				.pos(bx, buttonsY).size(bw, 20).build();
		bx += bw + gap;
		deleteButton = null;
		if (stored) {
			deleteButton = Button.builder(Component.translatable("craftings_control.button.delete"), b -> deleteEditing())
					.pos(bx, buttonsY).size(bw, 20).build();
			bx += bw + gap;
		}
		backButton = Button.builder(Component.translatable("craftings_control.button.back"), b -> onClose())
				.pos(bx, buttonsY).size(bw, 20).build();

		searchBox = new EditBox(this.font, listX, searchY, listW - 46, 20, Component.translatable("craftings_control.search"));
		searchBox.setMaxLength(64);
		searchBox.setHint(Component.translatable("craftings_control.search.hint"));
		searchBox.setValue(searchText);
		searchBox.setResponder(text -> {
			searchText = text;
			applyFilter();
		});

		addRenderableWidget(searchBox);
		addRenderableWidget(clearButton);
		addRenderableWidget(saveButton);
		if (deleteButton != null) {
			addRenderableWidget(deleteButton);
		}
		addRenderableWidget(backButton);

		createGrindWidgets();
		AttrPanel.reset();
		panel = null;
		createScaleWidgets();
		timeBox = null;
		if (station.cooking()) {
			timeBox = new EditBox(this.font, panelX + 34, panelY + 52, 40, 16, Component.translatable("craftings_control.editor.cook_time"));
			timeBox.setMaxLength(6);
			timeBox.setValue(timeText);
			timeBox.setResponder(t -> timeText = t);
			addWidget(timeBox);
		}
		picker = null;
		if (editing == null) {
			picker = new StationPicker(index, panelX + panelW() + 6, panelY, false, station.id(), id -> this.minecraft.gui.setScreen(
					new RecipeEditorScreen(parent, null, false, Station.fromId(id))));
		}

		applyFilter();
		setZone(zone);
	}

	private void applyFilter() {
		filtered = index.search(searchText);
		scroll = 0;
		resultSel = filtered.isEmpty() ? -1 : 0;
	}

	private void setZone(Zone z) {
		zone = z;
		unfocusScale();
		if (z == Zone.SEARCH) {
			setFocused(searchBox);
		} else {
			setFocused(null);
		}
	}

	private int panelW() {
		return switch (station) {
			case CRAFTING -> 188;
			case SMITHING -> 168;
			case GRINDSTONE -> 200;
			case FLETCHING -> 208;
			default -> 124;
		};
	}

	private int panelH() {
		return switch (station) {
			case CRAFTING -> 104;
			case SMITHING -> 86;
			case GRINDSTONE -> 94;
			case FLETCHING -> fletchPanelH();
			default -> 78;
		};
	}

	private int edge() { return station == Station.CRAFTING ? 14 : station == Station.SMITHING ? 12 : 16; }
	private int toggleX() { return panelX + 74; }
	private int toggleY() { return panelY + 58; }
	private int slotX(int i) {
		return panelX + switch (station) {
			case CRAFTING -> 14 + (i % 3) * 18;
			case SMITHING -> 12 + i * 22;
			case GRINDSTONE -> 36;
			case FLETCHING -> 50 - i * 18; // diagonal: topo a direita, baixo a esquerda
			default -> 16;
		};
	}
	private int slotY(int i) {
		return panelY + switch (station) {
			case CRAFTING -> 17 + (i / 3) * 18;
			case GRINDSTONE -> 22 + i * 24;
			case FLETCHING -> 16 + i * 18;
			default -> 22;
		};
	}
	private int resultX() { return panelX + (grind() ? 100 : fletch() ? 104 : panelW() - edge() - 26); }
	private int resultY() { return panelY + (station == Station.CRAFTING || fletch() ? 31 : station == Station.GRINDSTONE ? 30 : 18); }
	private int arrowX() { return panelX + (station == Station.CRAFTING ? 97 : station == Station.SMITHING ? 90 : station == Station.GRINDSTONE ? 66 : fletch() ? 78 : 47); }
	private int arrowY() { return panelY + (station == Station.CRAFTING || fletch() ? 37 : station == Station.GRINDSTONE ? 36 : 24); }
	private int tableBtnX() { return listX + listW - 20; }
	private int listBtnX() { return tableBtnX() - 22; }

	private int rowH() { return tableView ? CELL_H : LIST_ROW_H; }
	private int viewH() { return listH - 2; }

	private int contentH() {
		int n = filtered.size();
		return tableView ? ((n + COLS - 1) / COLS) * CELL_H : n * LIST_ROW_H;
	}

	private double maxScroll() {
		return Math.max(0, contentH() - viewH());
	}

	// ---------------------------------------------------------------- estado da receita

	private boolean hasGridItem() {
		for (String c : cells) {
			if (!c.isEmpty()) {
				return true;
			}
		}
		return false;
	}

	/** Tem o minimo de ingredientes para a receita existir neste bloco. */
	private boolean inputsReady() {
		if (grind()) {
			return CustomRecipe.grindReady(grindMode, Arrays.asList(cells));
		}
		return station.hasRequiredInput(Arrays.asList(cells));
	}

	private boolean hasAnything() {
		return hasGridItem() || !shownResult().isEmpty();
	}

	private ItemStack iconFor(String id) {
		return index.iconFor(id);
	}

	private void say(String key) {
		status = Component.translatable(key).getString();
		statusUntil = Util.getMillis() + 3000;
	}

	private void clearAll() {
		Arrays.fill(cells, "");
		Arrays.fill(potions, "");
		Arrays.fill(enchants, "");
		resultId = "";
		resultCount = 0;
		forceCells();
	}

	/** Com um item selecionado coloca; sem nada no mouse, remove o item do quadrado. */
	private void placeCell(int i) {
		if (lockedCell(i)) {
			return;
		}
		if (held != null && grind() && grindMode == CustomRecipe.GRIND_REPAIR && i == 0 && !isDurable(held.id())) {
			say("craftings_control.status.durable_only");
			return;
		}
		if (held == null) {
			cells[i] = "";
			potions[i] = "";
			enchants[i] = "";
			return;
		}
		boolean same = held.id().equals(cells[i]);
		cells[i] = held.id();
		if (heldCopy) {
			potions[i] = heldPotion;
			enchants[i] = heldEnchants;
		} else if (!same) {
			potions[i] = "";
			enchants[i] = "";
		}
	}

	private void removeCell(int i) {
		if (lockedCell(i)) {
			return;
		}
		cells[i] = "";
		potions[i] = "";
		enchants[i] = "";
	}

	private int maxResultCount(String id) {
		return Math.max(1, Math.min(64, iconFor(id).getMaxStackSize()));
	}

	private void incrementResult() {
		if (autoResult()) {
			return;
		}
		String target;
		if (held != null) {
			if (held.tag()) {
				say("craftings_control.status.result_items_only");
				return;
			}
			target = held.id();
		} else if (!resultId.isEmpty()) {
			target = resultId;
		} else {
			say("craftings_control.status.pick_first");
			return;
		}
		if (heldCopy && held != null) {
			potions[CustomRecipe.RESULT_SLOT] = heldPotion;
			enchants[CustomRecipe.RESULT_SLOT] = heldEnchants;
		} else if (!target.equals(resultId)) {
			potions[CustomRecipe.RESULT_SLOT] = "";
			enchants[CustomRecipe.RESULT_SLOT] = "";
		}
		if (!target.equals(resultId)) {
			resultId = target;
			resultCount = 1;
		} else {
			resultCount = Math.min(resultCount + 1, maxResultCount(resultId));
		}
	}

	private void decrementResult() {
		if (autoResult() || resultId.isEmpty()) {
			return;
		}
		resultCount--;
		if (resultCount <= 0) {
			resultId = "";
			resultCount = 0;
			potions[CustomRecipe.RESULT_SLOT] = "";
			enchants[CustomRecipe.RESULT_SLOT] = "";
		}
	}

	private void pick(int idx) {
		if (idx < 0 || idx >= filtered.size()) {
			return;
		}
		held = filtered.get(idx);
		heldCopy = false;
		heldPotion = "";
		heldEnchants = "";
		resultSel = idx;
	}

	private void deleteEditing() {
		if (editing != null && stored && ClientState.canSave()) {
			ClientState.delete(editing.id());
			onClose();
		}
	}

	private Component saveBlockedReason() {
		if (!ClientState.canSave()) {
			return ClientState.cannotSaveReason();
		}
		if (!inputsReady()) {
			return Component.translatable("craftings_control.reason.need_ingredient");
		}
		return Component.translatable("craftings_control.reason.need_result");
	}

	private boolean canPressSave() {
		return inputsReady() && !shownResult().isEmpty() && ClientState.canSave();
	}

	// ---------------------------------------------------------------- dialogo de nome

	private void openDialog() {
		if (!canPressSave()) {
			return;
		}
		nameBox = new EditBox(this.font, 0, 0, 200, 20, Component.translatable("craftings_control.dialog.title"));
		nameBox.setMaxLength(48);
		nameBox.setValue(editing != null ? editing.name() : autoName());
		nameBox.setResponder(s -> dialogError = "");
		nameBox.setFocused(true);
		dialogError = "";
		unlockPopup = false;
		if (!unlockChoice.isEmpty() && !Arrays.asList(cells).contains(unlockChoice)) {
			unlockChoice = "";
		}
		dialogOpen = true;
	}

	private void closeDialog() {
		dialogOpen = false;
		nameBox = null;
	}

	private void confirmDialog() {
		if (nameBox == null) {
			return;
		}
		String name = nameBox.getValue().trim();
		if (name.isEmpty()) {
			dialogError = Component.translatable("craftings_control.dialog.error_empty").getString();
			return;
		}
		String id = CustomRecipe.makeId(name);
		boolean exists = ClientState.recipes().stream().anyMatch(r -> r.id().equals(id));
		boolean sameAsEditing = editing != null && editing.id().equals(id);
		if (exists && !sameAsEditing) {
			dialogError = Component.translatable("craftings_control.dialog.error_exists").getString();
			return;
		}
		String unlock = shownUnlock();
		String overrides = editing != null ? editing.replaces() : "";
		forceCells();
		CustomRecipe recipe = new CustomRecipe(name, id, shapeless, List.of(cells), shownResult(), shownCount(), unlock, overrides,
				station, cookTicks(), attrExtra(), minValue(), maxValue());
		String replaces = editing != null && stored && !editing.id().equals(id) ? editing.id() : "";
		ClientState.save(recipe, replaces);
		closeDialog();
		onClose();
	}

	private static final int POP_COLS = 5;
	private static final int MAIN_ROW_H = 26;

	/** Itens/tags diferentes que estao na grade, na ordem em que aparecem. */
	private List<String> gridChoices() {
		List<String> out = new java.util.ArrayList<>();
		for (String c : cells) {
			if (!c.isEmpty() && !out.contains(c)) {
				out.add(c);
			}
		}
		return out;
	}

	private int unlockSquareX() { return dialogX() + (dialogW() - 22) / 2; }
	private int unlockSquareY() { return dialogY() + 62; }
	private int popW() { return Math.min(POP_COLS, gridChoices().size()) * 18 + 8; }
	private int popH() { return ((gridChoices().size() + POP_COLS - 1) / POP_COLS) * 18 + 8; }
	private int popX() { return dialogX() + (dialogW() - popW()) / 2; }
	private int popY() { return unlockSquareY() + 24; }

	private String shownUnlock() {
		if (!unlockChoice.isEmpty() && Arrays.asList(cells).contains(unlockChoice)) {
			return unlockChoice;
		}
		if (station != Station.CRAFTING) {
			String preferred = cells[station.preferredUnlockCell()];
			return preferred.isEmpty() ? MainItem.pick(index, List.of(cells)) : preferred;
		}
		return MainItem.pick(index, List.of(cells));
	}

	private static String formatSeconds(int ticks) {
		return ticks % 20 == 0 ? String.valueOf(ticks / 20) : String.format(java.util.Locale.ROOT, "%.1f", ticks / 20.0);
	}

	/** Tempo de cozimento em ticks a partir do campo (o padrao do bloco se estiver vazio ou invalido); 0 se nao cozinha. */
	private int cookTicks() {
		if (grind()) {
			return CustomRecipe.grindOptions(grindMode, grindPass, topConsumed(), consumeBottom);
		}
		if (!station.cooking()) {
			return 0;
		}
		try {
			int ticks = (int) Math.round(Double.parseDouble(timeText.trim()) * 20);
			return ticks > 0 ? ticks : station.defaultTime();
		} catch (NumberFormatException e) {
			return station.defaultTime();
		}
	}

	/**
	 * Nome sugerido: o do item resultado. Se ja existir uma receita com esse nome (salvas ou do jogo),
	 * ganha " (n)" com n = quantidade de receitas existentes + 1 (a segunda e "(2)").
	 */
	private String autoName() {
		String base = index.labelFor(shownResult());
		int existing = 0;
		for (ClientState.Entry e : ClientState.all()) {
			String name = e.source().equals("mod") && !e.preset() ? stripNumber(e.recipe().name()) : index.labelFor(e.recipe().result());
			if (name.equalsIgnoreCase(base)) {
				existing++;
			}
		}
		if (ClientState.all().isEmpty()) {
			existing = (int) ClientState.recipes().stream().filter(r -> stripNumber(r.name()).equalsIgnoreCase(base)).count();
		}
		String name = existing == 0 ? base : base + " (" + (existing + 1) + ")";
		for (int n = existing + 2; nameTaken(name); n++) {
			name = base + " (" + n + ")";
		}
		return name;
	}

	private boolean nameTaken(String name) {
		String id = CustomRecipe.makeId(name);
		return ClientState.recipes().stream().anyMatch(r -> r.id().equals(id));
	}

	private static String stripNumber(String name) {
		return name.replaceFirst("\\s*\\(\\d+\\)$", "");
	}

	// ---- item principal na edicao: quadrado + botao "voltar"
	private int mainSqX() { return (this.width - 22) / 2 - 12; }
	private int mainSqY() { return buttonsY + 24; }
	private int mainBackX() { return mainSqX() + 26; }

	private void mainBack() {
		if (!mainHistory.isEmpty()) {
			unlockChoice = mainHistory.remove(mainHistory.size() - 1);
		}
	}

	private void drawMainRow(GuiGraphicsExtractor g, int mx, int my) {
		int sx = mainSqX(), sy = mainSqY();
		Ui.slot(g, sx, sy, 22);
		g.fill(sx + 1, sy + 1, sx + 21, sy + 21, 0x40FFFFFF);
		String main = shownUnlock();
		if (!main.isEmpty()) {
			g.fakeItem(index.iconFor(main), sx + 3, sy + 3);
		}
		boolean active = !mainHistory.isEmpty();
		int bx = mainBackX();
		Ui.miniButton(g, this.font, bx, sy + 1, 20, 20, Component.empty(), Ui.in(mx, my, bx, sy + 1, 20, 20), active);
		// seta curva "voltar" (desenhada com pixels)
		String[] arrow = {
				"...XXXXX...",
				"..X.....X..",
				".X.......X.",
				".X.......X.",
				"XXX......X.",
				".X.........",
		};
		int color = active ? 0xFFFFFFFF : 0xFF777777;
		for (int r = 0; r < arrow.length; r++) {
			for (int c = 0; c < arrow[r].length(); c++) {
				if (arrow[r].charAt(c) == 'X') {
					g.fill(bx + 4 + c, sy + 6 + r, bx + 5 + c, sy + 7 + r, color);
				}
			}
		}
		if (Ui.in(mx, my, sx, sy, 22, 22) && !main.isEmpty()) {
			g.setTooltipForNextFrame(this.font, Component.translatable("craftings_control.editor.main_item", index.labelFor(main)), mx, my);
		} else if (Ui.in(mx, my, bx, sy + 1, 20, 20)) {
			g.setTooltipForNextFrame(this.font, Component.translatable("craftings_control.editor.main_back"), mx, my);
		}
	}

	/** Escurece tudo menos a grade 3x3 (borda amarela) enquanto se escolhe o item principal. */
	private void drawPickOverlay(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int[] active = station.slots();
		int gx = slotX(active[0]), gy = slotY(active[0]);
		int gx2 = slotX(active[active.length - 1]) + 18, gy2 = slotY(active[active.length - 1]) + 18;
		int gw = gx2 - gx, gh = gy2 - gy;
		int dark = 0xB0000000;
		g.fill(0, 0, this.width, gy, dark);
		g.fill(0, gy + gh, this.width, this.height, dark);
		g.fill(0, gy, gx, gy + gh, dark);
		g.fill(gx + gw, gy, this.width, gy + gh, dark);
		Ui.outline(g, gx - 2, gy - 2, gw + 4, gh + 4, 2, Ui.YELLOW);
		int slot = gridSlotAt(mouseX, mouseY);
		if (slot >= 0 && !cells[slot].isEmpty()) {
			g.fill(slotX(slot), slotY(slot), slotX(slot) + 18, slotY(slot) + 18, 0x80FFFFFF);
			g.setTooltipForNextFrame(this.font, Component.literal(index.labelFor(cells[slot])), mouseX, mouseY);
		}
	}

	private boolean pickClick(MouseButtonEvent event) {
		if (event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
			pickingMain = false;
			return true;
		}
		int slot = gridSlotAt(event.x(), event.y());
		if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && slot >= 0 && !cells[slot].isEmpty()) {
			String prev = shownUnlock();
			if (!cells[slot].equals(prev)) {
				mainHistory.add(prev);
				unlockChoice = cells[slot];
			}
			pickingMain = false;
		}
		return true;
	}

	private boolean mainRowClick(MouseButtonEvent event) {
		if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			return false;
		}
		double mx = event.x(), my = event.y();
		if (Ui.in(mx, my, mainSqX(), mainSqY(), 22, 22) && hasGridItem()) {
			pickingMain = true;
			return true;
		}
		if (Ui.in(mx, my, mainBackX(), mainSqY() + 1, 20, 20)) {
			mainBack();
			return true;
		}
		return false;
	}

	private int dialogW() { return 230; }
	private int dialogH() { return 128; }
	private int dialogX() { return (this.width - dialogW()) / 2; }
	private int dialogY() { return (this.height - dialogH()) / 2; }

	// ---------------------------------------------------------------- render

	@Override
	public boolean isPauseScreen() {
		return true; // pausa o jogo (mundo singleplayer) enquanto edita
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(parent);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		clearButton.active = hasAnything();
		saveButton.active = canPressSave();
		tickHoldResult(mouseX, mouseY);

		super.extractRenderState(g, mouseX, mouseY, delta);

		boolean locked = dialogOpen || pickingMain || (picker != null && picker.isOpen()) || optionOpen();
		int mx = locked ? -10000 : mouseX;
		int my = locked ? -10000 : mouseY;

		drawCraftingPanel(g, mx, my);
		drawSwitcher(g, mx, my);
		drawResults(g, mx, my);
		if (editing != null) {
			drawMainRow(g, mx, my);
		}
		if (pickingMain) {
			drawPickOverlay(g, mouseX, mouseY);
		}
		if (picker != null && !dialogOpen && !pickingMain) {
			picker.render(g, this.font, mouseX, mouseY);
		}

		if (modeBox != null && !dialogOpen && !pickingMain) {
			modeBox.renderList(g, this.font, mouseX, mouseY);
		}
		if (passBox != null && grindMode == CustomRecipe.GRIND_DISENCHANT && !dialogOpen && !pickingMain) {
			passBox.renderList(g, this.font, mouseX, mouseY);
		}
		if (panel != null && !dialogOpen && !pickingMain) {
			panel.render(g, this.font, mouseX, mouseY);
			Component tip = panel.tooltip(mouseX, mouseY);
			if (tip != null) {
				g.setTooltipForNextFrame(this.font, tip, mouseX, mouseY);
			}
		}
		if (!locked && held != null) {
			g.fakeItem(held.icon(), mouseX - 8, mouseY - 8);
		}

		if (!locked && !saveButton.active
				&& Ui.in(mouseX, mouseY, saveButton.getX(), saveButton.getY(), saveButton.getWidth(), saveButton.getHeight())) {
			g.setTooltipForNextFrame(this.font, saveBlockedReason(), mouseX, mouseY);
		}

		if (dialogOpen) {
			drawDialog(g, mouseX, mouseY, delta);
		}
		Ui.flushTip(g, this.font, this.width, this.height);
	}

	/** Segurando o botao no resultado: repete a cada 0,5 s e vai acelerando quanto mais tempo segurar. */
	private void tickHoldResult(int mouseX, int mouseY) {
		if (holdResult == 0 || dialogOpen) {
			return;
		}
		long now = Util.getMillis();
		if (now < nextRepeat || !Ui.in(mouseX, mouseY, resultX(), resultY(), 26, 26)) {
			return;
		}
		if (holdResult > 0) {
			incrementResult();
		} else {
			decrementResult();
		}
		double seconds = (now - holdStart) / 1000.0;
		nextRepeat = now + (long) Math.max(30.0, 500.0 / (1.0 + seconds * 1.5));
	}

	private void startHoldResult(int direction) {
		holdResult = direction;
		holdStart = Util.getMillis();
		nextRepeat = holdStart + 500;
	}

	private void drawCraftingPanel(GuiGraphicsExtractor g, int mx, int my) {
		Ui.panel(g, panelX, panelY, panelW(), panelH());
		g.text(this.font, this.title.getString(), panelX + 8, panelY + 6, Ui.TEXT_DARK, false);
		if (!status.isEmpty() && Util.getMillis() < statusUntil) {
			// mensagem fora do painel, centralizada logo acima dele
			g.centeredText(this.font, Component.literal(status), this.width / 2, panelY - 12, 0xFFFF5555);
		}

		for (int i : station.slots()) {
			int sx = slotX(i);
			int sy = slotY(i);
			Ui.slot(g, sx, sy, 18);
			if (!cells[i].isEmpty()) {
				g.fakeItem(iconWithPotion(cells[i], i), sx + 1, sy + 1);
				if (CustomRecipe.isTag(cells[i])) {
					g.text(this.font, "#", sx + 11, sy + 9, Ui.AQUA, true);
				}
				if (!panelBlocks(mx, my)) {
					drawAttrBadges(g, sx, sy, 18, i);
				}
			}
			boolean hover = Ui.in(mx, my, sx, sy, 18, 18);
			if (hover) {
				g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0x80FFFFFF);
				if (!cells[i].isEmpty()) {
					Ui.tip(g, this.font, cellLabel(i, cells[i]), mx, my, this.width, this.height);
				}
			}
			if (zone == Zone.GRID && gridSel == i && !dialogOpen) {
				Ui.outline(g, sx - 1, sy - 1, 20, 20, 1, Ui.YELLOW);
			}
		}

		Ui.arrow(g, arrowX(), arrowY());

		int rx = resultX();
		int ry = resultY();
		Ui.slot(g, rx, ry, 26);
		String shown = shownResult();
		if (!shown.isEmpty()) {
			ItemStack icon = resultIcon(shown);
			g.fakeItem(icon, rx + 5, ry + 5);
			g.itemDecorations(this.font, icon, rx + 5, ry + 5, shownCount() > 1 ? String.valueOf(shownCount()) : null);
			drawAttrBadges(g, rx, ry, 26, CustomRecipe.RESULT_SLOT);
		}
		if (autoResult()) {
			g.fill(rx + 1, ry + 1, rx + 25, ry + 25, 0x50000000); // resultado automatico: escurecido, nao se edita
		}
		if (Ui.in(mx, my, rx, ry, 26, 26)) {
			if (!autoResult()) {
				g.fill(rx + 1, ry + 1, rx + 25, ry + 25, 0x60FFFFFF);
			}
			if (!shown.isEmpty()) {
				Ui.tip(g, this.font, shownCount() + "x " + cellLabel(CustomRecipe.RESULT_SLOT, shown), mx, my, this.width, this.height);
			}
		}
		if (zone == Zone.GRID && gridSel == 9 && !dialogOpen) {
			Ui.outline(g, rx - 1, ry - 1, 28, 28, 1, Ui.YELLOW);
		}

		if (timeBox != null) {
			timeBox.extractRenderState(g, mx, my, 0f);
			g.text(this.font, "s", panelX + 77, panelY + 56, Ui.TEXT_DARK, false);
			if (Ui.in(mx, my, timeBox.getX(), timeBox.getY(), timeBox.getWidth(), timeBox.getHeight())) {
				g.setTooltipForNextFrame(this.font, Component.translatable("craftings_control.editor.cook_time"), mx, my);
			}
		}
		if (grind()) {
			drawGrindControls(g, mx, my);
		}
		if (scaleVisible() && minBox != null) {
			drawScale(g, mx, my);
		}
		if (station != Station.CRAFTING) {
			return;
		}
		boolean toggleHover = Ui.in(mx, my, toggleX(), toggleY(), 68, 16);
		Ui.miniButton(g, this.font, toggleX(), toggleY(), 68, 16,
				Component.translatable(shapeless ? "craftings_control.shapeless" : "craftings_control.shaped"), toggleHover, true);
		if (toggleHover) {
			g.setTooltipForNextFrame(this.font,
					Component.translatable(shapeless ? "craftings_control.shapeless.tooltip" : "craftings_control.shaped.tooltip"), mx, my);
		}
	}

	private void drawSwitcher(GuiGraphicsExtractor g, int mx, int my) {
		int y = searchY;
		drawSwitcherButton(g, listBtnX(), y, !tableView, Ui.in(mx, my, listBtnX(), y, 20, 20), false);
		drawSwitcherButton(g, tableBtnX(), y, tableView, Ui.in(mx, my, tableBtnX(), y, 20, 20), true);
		if (Ui.in(mx, my, listBtnX(), y, 20, 20)) {
			g.setTooltipForNextFrame(this.font, Component.translatable("craftings_control.view.list"), mx, my);
		} else if (Ui.in(mx, my, tableBtnX(), y, 20, 20)) {
			g.setTooltipForNextFrame(this.font, Component.translatable("craftings_control.view.table"), mx, my);
		}
	}

	private void drawSwitcherButton(GuiGraphicsExtractor g, int x, int y, boolean selected, boolean hover, boolean table) {
		g.fill(x, y, x + 20, y + 20, 0xFF000000);
		g.fill(x + 1, y + 1, x + 19, y + 19, selected ? 0xFF8F8F8F : hover ? 0xFF7A7CAF : 0xFF5A5A5A);
		if (selected) {
			Ui.outline(g, x, y, 20, 20, 1, Ui.WHITE);
		}
		int c = Ui.WHITE;
		if (table) {
			// 4 quadrados (2x2)
			g.fill(x + 4, y + 4, x + 9, y + 9, c);
			g.fill(x + 11, y + 4, x + 16, y + 9, c);
			g.fill(x + 4, y + 11, x + 9, y + 16, c);
			g.fill(x + 11, y + 11, x + 16, y + 16, c);
		} else {
			// 3 linhas: quadradinho + retangulo
			for (int i = 0; i < 3; i++) {
				int ly = y + 4 + i * 5;
				g.fill(x + 3, ly, x + 6, ly + 3, c);
				g.fill(x + 8, ly, x + 17, ly + 3, c);
			}
		}
	}

	private void drawResults(GuiGraphicsExtractor g, int mx, int my) {
		g.fill(listX, listY, listX + listW, listY + listH, 0xA0000000);
		Ui.outline(g, listX, listY, listW, listH, 1, 0xFF555555);

		int left = listX + 1;
		int top = listY + 1;
		int viewW = listW - SCROLL_W - 3;
		int hovered = entryAt(mx, my);

		g.enableScissor(listX + 1, listY + 1, listX + listW - 1, listY + listH - 1);
		int n = filtered.size();
		int rh = rowH();
		int first = Math.max(0, (int) (scroll / rh));
		int perRow = tableView ? COLS : 1;
		int last = Math.min(n - 1, (int) ((scroll + viewH()) / rh + 1) * perRow - 1 + perRow);
		for (int idx = first * perRow; idx <= last && idx < n; idx++) {
			SearchEntry e = filtered.get(idx);
			boolean hover = idx == hovered;
			boolean selected = zone == Zone.RESULTS && idx == resultSel && !dialogOpen;
			boolean isHeld = held != null && held.id().equals(e.id());
			if (tableView) {
				int x = left + 1 + (idx % COLS) * CELL_W;
				int y = top + (idx / COLS) * CELL_H - (int) scroll;
				drawTableCell(g, e, x, y, hover, selected, isHeld);
			} else {
				int y = top + idx * LIST_ROW_H - (int) scroll;
				drawListRow(g, e, left, y, viewW, hover, selected, isHeld);
			}
		}
		g.disableScissor();

		if (n == 0) {
			String empty = Component.translatable("craftings_control.search.empty").getString();
			g.text(this.font, empty, listX + (listW - this.font.width(empty)) / 2, listY + listH / 2 - 4, Ui.GRAY, false);
		}

		// barra de rolagem
		double max = maxScroll();
		if (max > 0) {
			int trackX = listX + listW - SCROLL_W - 1;
			int trackH = viewH();
			g.fill(trackX, listY + 1, trackX + SCROLL_W, listY + 1 + trackH, 0x80000000);
			int thumbH = Math.max(12, (int) ((double) trackH * trackH / contentH()));
			int thumbY = listY + 1 + (int) ((trackH - thumbH) * (scroll / max));
			g.fill(trackX, thumbY, trackX + SCROLL_W, thumbY + thumbH, draggingScroll ? Ui.WHITE : 0xFFAAAAAA);
		}

		if (hovered >= 0) {
			SearchEntry e = filtered.get(hovered);
			String tip = e.tag() ? e.id() + " (" + e.size() + ")" : e.name() + " (" + e.id() + ")";
			g.setTooltipForNextFrame(this.font, Component.literal(tip), mx, my);
		}
	}

	private void drawTableCell(GuiGraphicsExtractor g, SearchEntry e, int x, int y, boolean hover, boolean selected, boolean isHeld) {
		if (hover) {
			g.fill(x, y, x + CELL_W, y + CELL_H, 0x30FFFFFF);
		}
		if (isHeld) {
			Ui.outline(g, x, y, CELL_W, CELL_H, 1, Ui.GREEN);
		}
		if (selected) {
			Ui.outline(g, x, y, CELL_W, CELL_H, 1, Ui.YELLOW);
		}
		g.fakeItem(e.icon(), x + (CELL_W - 16) / 2, y + 2);
		if (e.tag()) {
			g.text(this.font, "#", x + (CELL_W - 16) / 2 + 10, y + 10, Ui.AQUA, true);
		}
		String text = Ui.fit(this.font, e.label(), CELL_W - 2);
		g.text(this.font, text, x + (CELL_W - this.font.width(text)) / 2, y + 20, e.tag() ? Ui.AQUA : Ui.WHITE, false);
	}

	private void drawListRow(GuiGraphicsExtractor g, SearchEntry e, int x, int y, int w, boolean hover, boolean selected, boolean isHeld) {
		if (hover) {
			g.fill(x, y, x + w, y + LIST_ROW_H, 0x30FFFFFF);
		}
		if (isHeld) {
			Ui.outline(g, x, y, w, LIST_ROW_H, 1, Ui.GREEN);
		}
		if (selected) {
			Ui.outline(g, x, y, w, LIST_ROW_H, 1, Ui.YELLOW);
		}
		g.fakeItem(e.icon(), x + 4, y + 2);
		String text = Ui.fit(this.font, e.label(), w - 30);
		g.text(this.font, text, x + 26, y + 6, e.tag() ? Ui.AQUA : Ui.WHITE, false);
	}

	private void drawDialog(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		g.fill(0, 0, this.width, this.height, 0xB0000000);
		int dx = dialogX();
		int dy = dialogY();
		Ui.panel(g, dx, dy, dialogW(), dialogH());
		Component title = Component.translatable("craftings_control.dialog.title");
		g.text(this.font, title.getString(), dx + (dialogW() - this.font.width(title.getString())) / 2, dy + 9, Ui.TEXT_DARK, false);

		if (nameBox != null) {
			nameBox.setPosition(dx + 15, dy + 24);
			nameBox.setWidth(dialogW() - 30);
			nameBox.setFocused(true);
			nameBox.extractRenderState(g, mouseX, mouseY, delta);
		}
		Component unlockTitle = Component.translatable("craftings_control.dialog.unlock");
		g.text(this.font, unlockTitle.getString(), dx + (dialogW() - this.font.width(unlockTitle.getString())) / 2, dy + 50, Ui.TEXT_DARK, false);
		int sx = unlockSquareX(), sy = unlockSquareY();
		Ui.slot(g, sx, sy, 22);
		g.fill(sx + 1, sy + 1, sx + 21, sy + 21, 0x40FFFFFF); // levemente mais claro, para destacar
		String shown = shownUnlock();
		if (!shown.isEmpty()) {
			g.fakeItem(index.iconFor(shown), sx + 3, sy + 3);
		}
		boolean overSquare = Ui.in(mouseX, mouseY, sx, sy, 22, 22);
		if (!dialogError.isEmpty()) {
			g.text(this.font, dialogError, dx + 15, dy + 92, 0xFFAA0000, false);
		}
		int bw = (dialogW() - 30 - 4) / 2;
		int by = dy + 106;
		Ui.miniButton(g, this.font, dx + 15, by, bw, 18, Component.translatable("craftings_control.dialog.confirm"),
				Ui.in(mouseX, mouseY, dx + 15, by, bw, 18), true);
		Ui.miniButton(g, this.font, dx + 15 + bw + 4, by, bw, 18, Component.translatable("craftings_control.dialog.cancel"),
				Ui.in(mouseX, mouseY, dx + 15 + bw + 4, by, bw, 18), true);

		// Seletor do item principal: so tabela, sem busca, so o conteudo, por cima dos elementos de baixo
		if (unlockPopup) {
			int px = popX(), py = popY();
			g.fill(px, py, px + popW(), py + popH(), 0xFF000000);
			g.fill(px + 1, py + 1, px + popW() - 1, py + popH() - 1, 0xFF3A3A3A);
			List<String> choices = gridChoices();
			for (int i = 0; i < choices.size(); i++) {
				int ix = px + 4 + (i % POP_COLS) * 18;
				int iy = py + 4 + (i / POP_COLS) * 18;
				boolean hov = Ui.in(mouseX, mouseY, ix, iy, 18, 18);
				g.fill(ix, iy, ix + 18, iy + 18, hov ? 0xFF7A7CAF : 0xFF555555);
				if (choices.get(i).equals(shown)) {
					Ui.outline(g, ix, iy, 18, 18, 1, Ui.YELLOW);
				}
				g.fakeItem(index.iconFor(choices.get(i)), ix + 1, iy + 1);
				if (hov) {
					g.setTooltipForNextFrame(this.font, Component.literal(index.labelFor(choices.get(i))), mouseX, mouseY);
				}
			}
		} else if (overSquare && !shown.isEmpty()) {
			g.setTooltipForNextFrame(this.font, Component.literal(index.labelFor(shown)), mouseX, mouseY);
		}
	}

	// ---------------------------------------------------------------- hit tests

	/** Indice do item sob o mouse na lista/tabela, ou -1. */
	private int entryAt(double mx, double my) {
		int viewW = listW - SCROLL_W - 3;
		if (!Ui.in(mx, my, listX + 1, listY + 1, viewW, viewH())) {
			return -1;
		}
		double ry = my - (listY + 1) + scroll;
		int idx;
		if (tableView) {
			int col = (int) ((mx - (listX + 2)) / CELL_W);
			if (col < 0 || col >= COLS) {
				return -1;
			}
			idx = (int) (ry / CELL_H) * COLS + col;
		} else {
			idx = (int) (ry / LIST_ROW_H);
		}
		return idx >= 0 && idx < filtered.size() ? idx : -1;
	}

	private int gridSlotAt(double mx, double my) {
		for (int i : station.slots()) {
			if (Ui.in(mx, my, slotX(i), slotY(i), 18, 18)) {
				return i;
			}
		}
		return -1;
	}

	private boolean overScrollbar(double mx, double my) {
		int trackX = listX + listW - SCROLL_W - 1;
		return maxScroll() > 0 && Ui.in(mx, my, trackX, listY + 1, SCROLL_W, viewH());
	}

	private void scrollToMouse(double my) {
		double max = maxScroll();
		if (max <= 0) {
			return;
		}
		int trackH = viewH();
		int thumbH = Math.max(12, (int) ((double) trackH * trackH / contentH()));
		double ratio = (my - (listY + 1) - thumbH / 2.0) / (trackH - thumbH);
		scroll = Math.max(0, Math.min(max, ratio * max));
	}

	private void ensureVisible() {
		if (resultSel < 0) {
			return;
		}
		int rh = rowH();
		int row = tableView ? resultSel / COLS : resultSel;
		double rowTop = (double) row * rh;
		if (rowTop < scroll) {
			scroll = rowTop;
		} else if (rowTop + rh > scroll + viewH()) {
			scroll = rowTop + rh - viewH();
		}
		scroll = Math.max(0, Math.min(maxScroll(), scroll));
	}

	// ---------------------------------------------------------------- mouse

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (dialogOpen) {
			return dialogClick(event, doubleClick);
		}
		if (pickingMain) {
			return pickClick(event);
		}
		double mx = event.x();
		double my = event.y();
		int button = event.button();

		if (panel != null) {
			if (!panel.click(mx, my)) {
				panel = null; // clicar fora fecha o painel
			}
			return true;
		}
		if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && (altDown || ctrlDown)) {
			int attr = attrSlotAt(mx, my);
			if (attr >= 0) {
				if (ctrlDown && cDown) {
					copyFrom(attr);
				} else {
					openPanel(attr, altDown ? AttrPanel.Mode.EFFECT : AttrPanel.Mode.ENCHANT);
				}
				return true;
			}
		}
		if (grindClick(mx, my, button == GLFW.GLFW_MOUSE_BUTTON_LEFT)) {
			return true;
		}
		if (scaleVisible() && minBox != null) {
			for (EditBox box : new EditBox[] {minBox, maxBox}) {
				if (Ui.in(mx, my, box.getX(), box.getY(), box.getWidth(), box.getHeight())) {
					setFocused(null);
					unfocusScale();
					box.setFocused(true);
					box.mouseClicked(event, doubleClick);
					return true;
				}
			}
		}
		if (picker != null && picker.click(mx, my)) {
			return true;
		}
		if (editing != null && mainRowClick(event)) {
			return true;
		}
		if (super.mouseClicked(event, doubleClick)) {
			if (searchBox.isFocused()) {
				zone = Zone.SEARCH;
			}
			return true;
		}
		if (timeBox != null && timeBox.isFocused()) {
			setFocused(null); // clicar fora do campo de tempo tira o foco dele
		}
		unfocusScale();

		boolean left = button == GLFW.GLFW_MOUSE_BUTTON_LEFT;
		boolean right = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT;

		if (left && station == Station.CRAFTING && Ui.in(mx, my, toggleX(), toggleY(), 68, 16)) {
			shapeless = !shapeless;
			return true;
		}
		if (left && Ui.in(mx, my, listBtnX(), searchY, 20, 20)) {
			setView(false);
			return true;
		}
		if (left && Ui.in(mx, my, tableBtnX(), searchY, 20, 20)) {
			setView(true);
			return true;
		}

		int slot = gridSlotAt(mx, my);
		if (slot >= 0) {
			setZone(Zone.GRID);
			gridSel = slot;
			if (left) {
				placeCell(slot);
				dragMode = 1;
			} else if (right) {
				removeCell(slot);
				dragMode = 2;
			}
			return true;
		}
		if (Ui.in(mx, my, resultX(), resultY(), 26, 26)) {
			setZone(Zone.GRID);
			gridSel = 9;
			if (left) {
				incrementResult();
				startHoldResult(1);
			} else if (right) {
				decrementResult();
				startHoldResult(-1);
			}
			return true;
		}

		if (left && overScrollbar(mx, my)) {
			draggingScroll = true;
			scrollToMouse(my);
			return true;
		}
		int idx = entryAt(mx, my);
		if (idx >= 0 && left) {
			setZone(Zone.RESULTS);
			pick(idx);
			dragMode = 1; // pode arrastar ate a grade segurando o botao
			return true;
		}
		if (right) {
			// botao direito fora da grade/resultado: desseleciona o item
			held = null;
			heldCopy = false;
			return true;
		}
		return false;
	}

	private void setView(boolean table) {
		if (tableView != table) {
			double ratio = maxScroll() > 0 ? scroll / maxScroll() : 0;
			tableView = table;
			scroll = Math.min(maxScroll(), ratio * maxScroll());
			ensureVisible();
		}
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (panel != null && panel.drag(event.y())) {
			return true;
		}
		if (draggingScroll) {
			scrollToMouse(event.y());
			return true;
		}
		if (pickingMain) {
			return true;
		}
		if (dragMode != 0 && !dialogOpen) {
			int slot = gridSlotAt(event.x(), event.y());
			if (slot >= 0) {
				gridSel = slot;
				if (dragMode == 1) {
					placeCell(slot);
				} else {
					removeCell(slot);
				}
			}
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		draggingScroll = false;
		dragMode = 0;
		holdResult = 0;
		if (panel != null) {
			panel.release();
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		if (dialogOpen || pickingMain) {
			return true;
		}
		if (panel != null) {
			panel.scrolled(mx, my, scrollY);
			return true;
		}
		if (Ui.in(mx, my, listX, listY, listW, listH) || zone == Zone.RESULTS) {
			scroll = Math.max(0, Math.min(maxScroll(), scroll - scrollY * rowH()));
			return true;
		}
		return super.mouseScrolled(mx, my, scrollX, scrollY);
	}

	private boolean dialogClick(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x();
		double my = event.y();
		int dx = dialogX();
		int dy = dialogY();
		int bw = (dialogW() - 30 - 4) / 2;
		int by = dy + 106;
		if (unlockPopup) {
			int px = popX(), py = popY();
			if (Ui.in(mx, my, px, py, popW(), popH())) {
				int col = (int) (mx - px - 4) / 18;
				int row = (int) (my - py - 4) / 18;
				int idx = row * POP_COLS + col;
				List<String> choices = gridChoices();
				if (mx >= px + 4 && my >= py + 4 && col < POP_COLS && idx >= 0 && idx < choices.size()) {
					unlockChoice = choices.get(idx);
					unlockPopup = false;
				}
				return true;
			}
			unlockPopup = false;
			if (!Ui.in(mx, my, unlockSquareX(), unlockSquareY(), 22, 22)) {
				return true;
			}
		}
		if (Ui.in(mx, my, unlockSquareX(), unlockSquareY(), 22, 22)) {
			if (event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
				unlockChoice = "";
				unlockPopup = false;
			} else {
				unlockPopup = !unlockPopup && gridChoices().size() > 1;
			}
			return true;
		}
		if (Ui.in(mx, my, dx + 15, by, bw, 18)) {
			confirmDialog();
		} else if (Ui.in(mx, my, dx + 15 + bw + 4, by, bw, 18)) {
			closeDialog();
		} else if (nameBox != null) {
			nameBox.mouseClicked(event, doubleClick);
		}
		return true;
	}

	// ---------------------------------------------------------------- teclado

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (panel != null) {
			panel.type(Character.toString(event.codepoint()));
			return true;
		}
		if (dialogOpen) {
			return nameBox != null && nameBox.charTyped(event);
		}
		if (pickingMain) {
			return true;
		}
		if (activeBox() != null) {
			return activeBox().charTyped(event);
		}
		if (zone != Zone.SEARCH) {
			// digitar em qualquer lugar leva para o campo de busca
			setZone(Zone.SEARCH);
		}
		return super.charTyped(event);
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		trackKey(event.key(), false);
		return super.keyReleased(event);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		trackKey(key, true);
		if (panel != null) {
			if (key == GLFW.GLFW_KEY_ESCAPE) {
				panel = null;
			} else if (key == GLFW.GLFW_KEY_BACKSPACE) {
				panel.backspace();
			}
			return true;
		}
		if (pickingMain) {
			if (key == GLFW.GLFW_KEY_ESCAPE) {
				pickingMain = false;
			}
			return true;
		}
		if (dialogOpen) {
			if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
				confirmDialog();
			} else if (key == GLFW.GLFW_KEY_ESCAPE) {
				if (unlockPopup) {
					unlockPopup = false;
				} else {
					closeDialog();
				}
			} else if (nameBox != null) {
				nameBox.keyPressed(event);
			}
			return true;
		}

		if (activeBox() != null) {
			if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_TAB) {
				setZone(Zone.GRID);
				return true;
			}
			return activeBox().keyPressed(event);
		}

		if (key == GLFW.GLFW_KEY_TAB) {
			setZone(switch (zone) {
				case SEARCH -> Zone.RESULTS;
				case RESULTS -> Zone.GRID;
				case GRID -> Zone.SEARCH;
			});
			if (zone == Zone.RESULTS && resultSel < 0 && !filtered.isEmpty()) {
				resultSel = 0;
			}
			return true;
		}

		boolean enter = key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER;
		boolean remove = key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE;

		switch (zone) {
			case SEARCH -> {
				if ((key == GLFW.GLFW_KEY_DOWN || enter) && !filtered.isEmpty()) {
					setZone(Zone.RESULTS);
					if (resultSel < 0) {
						resultSel = 0;
					}
					ensureVisible();
					return true;
				}
				return super.keyPressed(event);
			}
			case RESULTS -> {
				if (key == GLFW.GLFW_KEY_ESCAPE) {
					return super.keyPressed(event);
				}
				if (remove) {
					// Backspace/Delete na lista volta para a busca e apaga
					setZone(Zone.SEARCH);
					return searchBox.keyPressed(event);
				}
				return resultsKey(key, enter);
			}
			case GRID -> {
				if (key == GLFW.GLFW_KEY_ESCAPE) {
					return super.keyPressed(event);
				}
				return gridKey(key, enter, remove);
			}
		}
		return super.keyPressed(event);
	}

	private boolean resultsKey(int key, boolean enter) {
		int n = filtered.size();
		if (n == 0) {
			setZone(Zone.SEARCH);
			return true;
		}
		int step = tableView ? COLS : 1;
		switch (key) {
			case GLFW.GLFW_KEY_RIGHT -> {
				if (tableView) {
					resultSel = Math.min(n - 1, resultSel + 1);
				}
			}
			case GLFW.GLFW_KEY_LEFT -> {
				if (tableView) {
					resultSel = Math.max(0, resultSel - 1);
				}
			}
			case GLFW.GLFW_KEY_DOWN -> resultSel = Math.min(n - 1, resultSel + step);
			case GLFW.GLFW_KEY_UP -> {
				if (resultSel - step < 0) {
					setZone(Zone.SEARCH);
					return true;
				}
				resultSel -= step;
			}
			case GLFW.GLFW_KEY_PAGE_DOWN -> resultSel = Math.min(n - 1, resultSel + step * 3);
			case GLFW.GLFW_KEY_PAGE_UP -> resultSel = Math.max(0, resultSel - step * 3);
			case GLFW.GLFW_KEY_HOME -> resultSel = 0;
			case GLFW.GLFW_KEY_END -> resultSel = n - 1;
			default -> {
				if (enter) {
					pick(resultSel);
					setZone(Zone.GRID); // proximo passo: escolher onde colocar
					return true;
				}
				return false;
			}
		}
		ensureVisible();
		return true;
	}

	private boolean gridKey(int key, boolean enter, boolean remove) {
		if (station != Station.CRAFTING) {
			// poucos quadrados em fila: esquerda/direita andam entre eles e o resultado (9)
			int[] order = Arrays.copyOf(station.slots(), station.slots().length + 1);
			order[order.length - 1] = 9;
			int pos = 0;
			for (int i = 0; i < order.length; i++) {
				if (order[i] == gridSel) {
					pos = i;
				}
			}
			switch (key) {
				case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_UP -> gridSel = order[Math.max(0, pos - 1)];
				case GLFW.GLFW_KEY_RIGHT -> gridSel = order[Math.min(order.length - 1, pos + 1)];
				case GLFW.GLFW_KEY_DOWN -> setZone(Zone.SEARCH);
				default -> {
					if (enter) {
						if (gridSel == 9) {
							incrementResult();
						} else {
							placeCell(gridSel);
						}
						return true;
					}
					if (remove) {
						if (gridSel == 9) {
							decrementResult();
						} else {
							removeCell(gridSel);
						}
						return true;
					}
					return false;
				}
			}
			return true;
		}
		int row = gridSel / 3;
		int col = gridSel % 3;
		switch (key) {
			case GLFW.GLFW_KEY_LEFT -> gridSel = gridSel == 9 ? 5 : (col > 0 ? gridSel - 1 : gridSel);
			case GLFW.GLFW_KEY_RIGHT -> gridSel = gridSel == 9 ? 9 : (col < 2 ? gridSel + 1 : 9);
			case GLFW.GLFW_KEY_UP -> {
				if (gridSel < 9 && row > 0) {
					gridSel -= 3;
				}
			}
			case GLFW.GLFW_KEY_DOWN -> {
				if (gridSel < 9 && row < 2) {
					gridSel += 3;
				} else {
					setZone(Zone.SEARCH);
				}
			}
			default -> {
				if (enter) {
					if (gridSel == 9) {
						incrementResult();
					} else {
						placeCell(gridSel);
					}
					return true;
				}
				if (remove) {
					if (gridSel == 9) {
						decrementResult();
					} else {
						removeCell(gridSel);
					}
					return true;
				}
				return false;
			}
		}
		return true;
	}
}
