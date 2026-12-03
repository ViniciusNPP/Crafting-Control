package com.craftingscontrol.server;

import java.util.List;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import com.craftingscontrol.net.Payloads;
import com.craftingscontrol.recipe.CustomRecipe;
import com.craftingscontrol.recipe.RecipeApplier;
import com.craftingscontrol.recipe.RecipeStore;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** /craftingscontrol (alias /newcrafting): open, open list, set, list, remove, apply. */
public final class CraftingsCommands {
	private CraftingsCommands() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> register(dispatcher));
	}

	private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		LiteralArgumentBuilder<CommandSourceStack> root = literal("craftingscontrol")
				.requires(ServerHandler::canUseCommands)
				.then(literal("open")
						.executes(ctx -> open(ctx.getSource(), "editor"))
						.then(literal("list").executes(ctx -> open(ctx.getSource(), "list"))))
				.then(literal("list").executes(ctx -> list(ctx.getSource())))
				.then(literal("apply").executes(ctx -> {
					int n = RecipeApplier.apply(ctx.getSource().getServer(), true);
					ctx.getSource().sendSystemMessage(Component.translatable("craftings_control.command.applied", n));
					return n;
				}))
				.then(literal("remove")
						.then(argument("name", StringArgumentType.greedyString())
								.suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
										RecipeStore.load().stream().map(CustomRecipe::id).toList(), builder))
								.executes(ctx -> remove(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
				.then(literal("set")
						.then(argument("recipe", StringArgumentType.greedyString())
								.executes(ctx -> set(ctx.getSource(), StringArgumentType.getString(ctx, "recipe")))));

		LiteralCommandNode<CommandSourceStack> node = dispatcher.register(root);
		// Alias com o nome original pedido: /newcrafting ...
		dispatcher.register(literal("newcrafting").requires(ServerHandler::canUseCommands).redirect(node));
	}

	private static int open(CommandSourceStack source, String screen) {
		ServerPlayer player = source.getPlayer();
		if (player == null) {
			source.sendSystemMessage(Component.translatable("craftings_control.command.player_only").withStyle(ChatFormatting.RED));
			return 0;
		}
		if (!ServerPlayNetworking.canSend(player, Payloads.OpenScreen.TYPE)) {
			source.sendSystemMessage(Component.translatable("craftings_control.command.client_missing").withStyle(ChatFormatting.RED));
			return 0;
		}
		ServerPlayNetworking.send(player, new Payloads.OpenScreen(screen));
		return 1;
	}

	private static int list(CommandSourceStack source) {
		List<CustomRecipe> all = RecipeStore.load();
		if (all.isEmpty()) {
			source.sendSystemMessage(Component.translatable("craftings_control.command.list_empty"));
			return 0;
		}
		source.sendSystemMessage(Component.translatable("craftings_control.command.list_header", all.size()).withStyle(ChatFormatting.GOLD));
		for (CustomRecipe r : all) {
			source.sendSystemMessage(Component.literal(" - " + r.id() + " -> " + r.count() + "x " + r.result()
					+ (r.shapeless() ? " (shapeless)" : "")));
		}
		return all.size();
	}

	private static int remove(CommandSourceStack source, String name) {
		if (ServerHandler.tryDelete(source.getServer(), name.trim())) {
			source.sendSystemMessage(Component.translatable("craftings_control.message.deleted", name.trim()).withStyle(ChatFormatting.YELLOW));
			return 1;
		}
		source.sendSystemMessage(Component.translatable("craftings_control.message.not_found", name.trim()).withStyle(ChatFormatting.RED));
		return 0;
	}

	private static int set(CommandSourceStack source, String text) {
		try {
			CustomRecipe recipe = SetCommandParser.parse(text);
			String error = ServerHandler.trySave(source.getServer(), recipe, "");
			if (error != null) {
				source.sendSystemMessage(Component.translatable("craftings_control.message.invalid", error).withStyle(ChatFormatting.RED));
				return 0;
			}
			source.sendSystemMessage(Component.translatable("craftings_control.message.saved", recipe.name()).withStyle(ChatFormatting.GREEN));
			return 1;
		} catch (SetCommandParser.SyntaxError e) {
			source.sendSystemMessage(Component.translatable(e.key(), e.arg()).withStyle(ChatFormatting.RED));
			return 0;
		}
	}
}
