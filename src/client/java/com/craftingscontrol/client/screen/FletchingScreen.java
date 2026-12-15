package com.craftingscontrol.client.screen;

import java.util.List;

import net.minecraft.Util;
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

	@Override
	protected void extractSlot(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY) {
		super.extractSlot(g, slot, mouseX, mouseY);
		if (slot.index < 3 && !slot.hasItem()) {
			int step = (int) ((Util.getMillis() / 1500L) % GHOSTS.size());
			ItemStack ghost = GHOSTS.get(step).get(slot.index);
			if (!ghost.isEmpty()) {
				g.fakeItem(ghost, slot.x, slot.y);
				g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0xB08B8B8B);
			}
		}
	}
}
