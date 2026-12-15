package com.craftingscontrol.fletching;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;

import com.craftingscontrol.CraftingsControl;

public final class Fletching {
	public static final int CAULDRON_CAPACITY = 64;

	public static final MenuType<FletchingMenu> MENU = Registry.register(BuiltInRegistries.MENU,
			CraftingsControl.id("fletching"), new MenuType<>(FletchingMenu::new, FeatureFlags.VANILLA_SET));

	/** Flechas limpas por caldeirao (em memoria; zera ao fechar o servidor). */
	private static final Map<String, Integer> USED = new HashMap<>();

	private Fletching() {
	}

	public static void register() {
		UseBlockCallback.EVENT.register(Fletching::onUse);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> USED.clear());
	}

	private static InteractionResult onUse(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (player.isSpectator()) {
			return InteractionResult.PASS;
		}
		BlockPos pos = hit.getBlockPos();
		if (level.getBlockState(pos).is(Blocks.FLETCHING_TABLE)) {
			if (hand != InteractionHand.MAIN_HAND || player.isShiftKeyDown()) {
				return InteractionResult.PASS;
			}
			if (!level.isClientSide()) {
				player.openMenu(new SimpleMenuProvider((id, inv, p) ->
						new FletchingMenu(id, inv, ContainerLevelAccess.create(level, pos)),
						Component.translatable("container.craftings_control.fletching")));
			}
			return InteractionResult.SUCCESS;
		}
		if (level.getBlockState(pos).is(Blocks.WATER_CAULDRON)) {
			ItemStack held = player.getItemInHand(hand);
			if (held.is(Items.TIPPED_ARROW) || held.is(Items.SPECTRAL_ARROW)) {
				if (!level.isClientSide()) {
					clean(player, level, pos, held);
				}
				return InteractionResult.SUCCESS;
			}
		}
		return InteractionResult.PASS;
	}

	private static void clean(Player player, Level level, BlockPos pos, ItemStack held) {
		String key = level.dimension() + "@" + pos.asLong();
		int used = USED.getOrDefault(key, 0);
		// agachado lava 1 por vez; em pe, a pilha inteira
		int k = Math.min(player.isShiftKeyDown() ? 1 : held.getCount(), CAULDRON_CAPACITY - used);
		if (k <= 0) {
			return;
		}
		if (!player.getAbilities().instabuild) {
			held.shrink(k);
		}
		FletchingMenu.give(player, new ItemStack(Items.ARROW, k));
		used += k;
		if (used >= CAULDRON_CAPACITY) {
			USED.remove(key);
			level.setBlockAndUpdate(pos, Blocks.CAULDRON.defaultBlockState());
		} else {
			USED.put(key, used);
		}
		level.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 1.0F, 1.0F);
	}
}
