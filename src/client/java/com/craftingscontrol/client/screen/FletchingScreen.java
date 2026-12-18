package com.craftingscontrol.client.screen;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.craftingscontrol.fletching.FletchingMenu;

/** Tela da mesa de flecheiro: tres quadrados em diagonal, seta e resultado. */
public class FletchingScreen extends AbstractContainerScreen<FletchingMenu> {
	/** Silhuetas por receita: topo, meio, baixo (vazio = nada). */
	private static final List<List<ItemStack>> GHOSTS = List.of(
			List.of(new ItemStack(Items.FLINT), new ItemStack(Items.STICK), new ItemStack(Items.FEATHER)),
			List.of(new ItemStack(Items.GLOWSTONE_DUST), new ItemStack(Items.ARROW), ItemStack.EMPTY),
			List.of(new ItemStack(Items.POTION), new ItemStack(Items.ARROW), ItemStack.EMPTY),
			List.of(new ItemStack(Items.SPLASH_POTION), new ItemStack(Items.ARROW), ItemStack.EMPTY),
			List.of(new ItemStack(Items.LINGERING_POTION), new ItemStack(Items.ARROW), ItemStack.EMPTY));

	public FletchingScreen(FletchingMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, 176, 176);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractBackground(g, mouseX, mouseY, a);
		Ui.panel(g, leftPos, topPos, imageWidth, imageHeight);
		for (Slot slot : menu.slots) {
			if (slot.index == 3) {
				Ui.slot(g, leftPos + slot.x - 5, topPos + slot.y - 5, 26);
			} else {
				Ui.slot(g, leftPos + slot.x - 1, topPos + slot.y - 1, 18);
			}
		}
		Ui.arrow(g, leftPos + 90, topPos + 37);
	}

	/** Pixels escuros (o contorno) da textura do item, em uma grade 16x16; cache por item. */
	private static final Map<String, boolean[]> OUTLINES = new HashMap<>();
	private static final int GHOST_COLOR = 0xFF404040;

	private static boolean @Nullable [] outline(ItemStack stack) {
		String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		if (OUTLINES.containsKey(path)) {
			return OUTLINES.get(path);
		}
		boolean[] result = null;
		try (InputStream in = Minecraft.getInstance().getResourceManager()
				.getResource(Identifier.withDefaultNamespace("textures/item/" + path + ".png")).orElseThrow().open();
				NativeImage image = NativeImage.read(in)) {
			int w = image.getWidth();
			int h = image.getHeight();
			boolean[] dark = new boolean[256];
			boolean[] edge = new boolean[256];
			int darkCount = 0;
			for (int y = 0; y < 16; y++) {
				for (int x = 0; x < 16; x++) {
					int px = image.getPixel(x * w / 16, y * h / 16);
					if ((px >>> 24) < 128) {
						continue;
					}
					int lum = ((px >> 16 & 255) + (px >> 8 & 255) + (px & 255)) / 3;
					if (lum < 96) {
						dark[y * 16 + x] = true;
						darkCount++;
					}
					boolean border = x == 0 || y == 0 || x == 15 || y == 15;
					for (int d = 0; d < 4 && !border; d++) {
						int nx = x + (d == 0 ? -1 : d == 1 ? 1 : 0);
						int ny = y + (d == 2 ? -1 : d == 3 ? 1 : 0);
						border = (image.getPixel(nx * w / 16, ny * h / 16) >>> 24) < 128;
					}
					edge[y * 16 + x] = border;
				}
			}
			result = edge; // contorno completo: o pixel opaco que encosta no vazio
		} catch (Exception e) {
			result = null; // sem textura propria: cai no icone apagado
		}
		OUTLINES.put(path, result);
		return result;
	}

	/** Desenha so o contorno cinza do item (o resto do quadrado fica sem cor). */
	private static void silhouette(GuiGraphicsExtractor g, ItemStack ghost, int x, int y) {
		boolean[] pixels = outline(ghost);
		if (pixels == null) {
			g.fakeItem(ghost, x, y);
			g.fill(x, y, x + 16, y + 16, 0xB08B8B8B);
			return;
		}
		for (int i = 0; i < 256; i++) {
			if (pixels[i]) {
				g.fill(x + i % 16, y + i / 16, x + i % 16 + 1, y + i / 16 + 1, GHOST_COLOR);
			}
		}
	}

	/** Receitas que ainda cabem no que ja esta nos quadrados (todas, se estiver tudo vazio). */
	private List<List<ItemStack>> matchingSteps() {
		List<List<ItemStack>> out = new ArrayList<>();
		for (List<ItemStack> step : GHOSTS) {
			boolean ok = true;
			for (int i = 0; i < 3 && ok; i++) {
				ItemStack have = menu.slots.get(i).getItem();
				ItemStack want = step.get(i);
				if (!have.isEmpty()) {
					ok = !want.isEmpty() && have.is(want.getItem());
				}
			}
			if (ok) {
				out.add(step);
			}
		}
		return out;
	}

	@Override
	protected void extractSlot(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY) {
		super.extractSlot(g, slot, mouseX, mouseY);
		if (slot.index < 3 && !slot.hasItem()) {
			List<List<ItemStack>> steps = matchingSteps();
			if (steps.isEmpty()) {
				return;
			}
			ItemStack ghost = steps.get((int) ((System.currentTimeMillis() / 1500L) % steps.size())).get(slot.index);
			if (!ghost.isEmpty()) {
				silhouette(g, ghost, slot.x, slot.y);
			}
		}
	}
}
