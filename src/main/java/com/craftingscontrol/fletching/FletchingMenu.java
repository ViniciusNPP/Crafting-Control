package com.craftingscontrol.fletching;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

public class FletchingMenu extends AbstractContainerMenu {
	static final int RESULT = 3;
	private static final int INV_START = 4;
	private static final int INV_END = 40;

	private final ContainerLevelAccess access;
	/** O servidor decide as receitas (as do jogador so existem la); o cliente so mostra o que ele manda. */
	private final boolean clientSide;
	private final HolderLookup.Provider registries;
	private final Container input = new SimpleContainer(3) {
		@Override
		public void setChanged() {
			super.setChanged();
			FletchingMenu.this.slotsChanged(this);
		}
	};
	private final Container result = new SimpleContainer(1);

	public FletchingMenu(int id, Inventory inventory) {
		this(id, inventory, ContainerLevelAccess.NULL);
	}

	public FletchingMenu(int id, Inventory inventory, ContainerLevelAccess access) {
		super(Fletching.MENU, id);
		this.access = access;
		this.clientSide = inventory.player.level().isClientSide();
		this.registries = inventory.player.level().registryAccess();
		this.addSlot(new Slot(input, 0, 63, 18) {
			@Override
			public boolean mayPlace(ItemStack s) {
				return clientSide || FletchingRecipes.accepts(0, s);
			}
		});
		this.addSlot(new Slot(input, 1, 45, 36) {
			@Override
			public boolean mayPlace(ItemStack s) {
				return clientSide || FletchingRecipes.accepts(1, s);
			}
		});
		this.addSlot(new Slot(input, 2, 27, 54) {
			@Override
			public boolean mayPlace(ItemStack s) {
				return clientSide || FletchingRecipes.accepts(2, s);
			}
		});
		this.addSlot(new Slot(result, 0, 125, 36) {
			@Override
			public boolean mayPlace(ItemStack s) {
				return false;
			}

			@Override
			public void onTake(Player player, ItemStack carried) {
				FletchingMenu.this.take(player);
			}
		});
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 9; col++) {
				this.addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 94 + row * 18));
			}
		}
		for (int col = 0; col < 9; col++) {
			this.addSlot(new Slot(inventory, col, 8 + col * 18, 152));
		}
	}

	private void take(Player player) {
		if (clientSide) {
			return;
		}
		FletchingRecipes.Result r = FletchingRecipes.match(input.getItem(0), input.getItem(1), input.getItem(2), registries);
		if (r != null) {
			for (int i = 0; i < 3; i++) {
				input.getItem(i).shrink(r.use()[i]);
			}
			for (int i = 0; i < 3; i++) {
				ItemStack back = r.left()[i];
				if (!back.isEmpty()) {
					if (input.getItem(i).isEmpty()) {
						input.setItem(i, back.copy());
					} else {
						give(player, back.copy());
					}
				}
			}
		}
		input.setChanged();
	}

	@Override
	public void slotsChanged(Container container) {
		if (container == input && !clientSide) {
			FletchingRecipes.Result r = FletchingRecipes.match(input.getItem(0), input.getItem(1), input.getItem(2), registries);
			result.setItem(0, r == null ? ItemStack.EMPTY : r.out().copy());
		}
		super.slotsChanged(container);
	}

	static void give(Player player, ItemStack stack) {
		if (!player.getInventory().add(stack) && !stack.isEmpty()) {
			player.drop(stack, false);
		}
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		if (!player.level().isClientSide()) {
			for (int i = 0; i < 3; i++) {
				ItemStack s = input.removeItemNoUpdate(i);
				if (!s.isEmpty()) {
					give(player, s);
				}
			}
		}
	}

	@Override
	public boolean stillValid(Player player) {
		return stillValid(access, player, Blocks.FLETCHING_TABLE);
	}

	/** Sem sobrescrever com @Override de proposito: se o nome mudar, so perde a protecao do clique duplo. */
	public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
		return slot.container != result;
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = this.slots.get(index);
		if (slot == null || !slot.hasItem()) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getItem();
		ItemStack copy = stack.copy();
		if (index == RESULT) {
			if (!moveItemStackTo(stack, INV_START, INV_END, true)) {
				return ItemStack.EMPTY;
			}
			slot.onQuickCraft(stack, copy);
		} else if (index < 3) {
			if (!moveItemStackTo(stack, INV_START, INV_END, false)) {
				return ItemStack.EMPTY;
			}
		} else {
			boolean moved = false;
			for (int i = 0; i < 3 && !moved; i++) {
				if (this.slots.get(i).mayPlace(stack) && !this.slots.get(i).hasItem()) {
					moved = moveItemStackTo(stack, i, i + 1, false);
				}
			}
			if (!moved) {
				moved = index < 31 ? moveItemStackTo(stack, 31, INV_END, false) : moveItemStackTo(stack, INV_START, 31, false);
			}
			if (!moved) {
				return ItemStack.EMPTY;
			}
		}
		if (stack.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		if (stack.getCount() == copy.getCount()) {
			return ItemStack.EMPTY;
		}
		slot.onTake(player, stack);
		return copy;
	}
}
