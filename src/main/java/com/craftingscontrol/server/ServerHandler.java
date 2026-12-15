package com.craftingscontrol.server;

import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import com.craftingscontrol.CraftingsControl;
import com.craftingscontrol.net.Payloads;
import com.craftingscontrol.recipe.CustomRecipe;
import com.craftingscontrol.recipe.Presets;
import com.craftingscontrol.recipe.RecipeApplier;
import com.craftingscontrol.recipe.RecipeBuilder;
import com.craftingscontrol.recipe.RecipeCatalog;
import com.craftingscontrol.recipe.RecipeStore;
import com.craftingscontrol.recipe.Station;

/** Logica do lado do servidor: permissao, salvar/apagar, aplicar e sincronizar. */
public final class ServerHandler {
	private ServerHandler() {
	}

	public static void register() {
		// Reaplica as receitas quando o mundo/servidor inicia e depois de um /reload.
		ServerLifecycleEvents.SERVER_STARTED.register(server -> RecipeApplier.apply(server, false, true));
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
			if (success) {
				RecipeApplier.apply(server, true, true);
			}
		});
		RecipeUnlocker.register();

		ServerPlayNetworking.registerGlobalReceiver(Payloads.RequestList.TYPE, (payload, context) ->
				sendList(context.player(), context.server()));

		ServerPlayNetworking.registerGlobalReceiver(Payloads.RequestAll.TYPE, (payload, context) ->
				sendAll(context.player(), context.server()));

		ServerPlayNetworking.registerGlobalReceiver(Payloads.Save.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = context.server();
			if (!canEdit(server, player)) {
				deny(player);
				return;
			}
			try {
				CustomRecipe recipe = CustomRecipe.fromJson(JsonParser.parseString(payload.json()).getAsJsonObject());
				save(server, player, recipe, payload.replaces());
			} catch (RuntimeException e) {
				player.sendSystemMessage(Component.translatable("craftings_control.message.invalid", String.valueOf(e.getMessage()))
						.withStyle(ChatFormatting.RED));
			}
		});

		ServerPlayNetworking.registerGlobalReceiver(Payloads.Delete.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			MinecraftServer server = context.server();
			if (!canEdit(server, player)) {
				deny(player);
				return;
			}
			delete(server, player, payload.id());
		});

		ServerPlayNetworking.registerGlobalReceiver(Payloads.SetPresetEnabled.TYPE, (payload, context) -> {
			if (!canEdit(context.server(), context.player())) {
				deny(context.player());
				return;
			}
			Presets.setRecipeEnabled(payload.id(), payload.enabled());
			RecipeApplier.apply(context.server(), true);
			broadcastList(context.server());
		});
	}

	/** Em mundo singleplayer qualquer um pode editar; em servidores, so quem tem nivel 2 (gamemaster). */
	public static boolean canEdit(MinecraftServer server, ServerPlayer player) {
		return server.isSingleplayer() || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	public static boolean canUseCommands(CommandSourceStack source) {
		// O jogo tambem testa esta condicao com uma fonte "de mentira" (sem servidor) ao montar a arvore de comandos.
		MinecraftServer server = source.getServer();
		if (server != null && server.isSingleplayer()) {
			return true;
		}
		return source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	private static void deny(ServerPlayer player) {
		player.sendSystemMessage(Component.translatable("craftings_control.message.no_permission").withStyle(ChatFormatting.RED));
	}

	/**
	 * Valida, salva, aplica e avisa todos os jogadores. Retorna {@code null} se deu certo, ou o erro.
	 * Se a receita substitui outra e ficou igual a ela, a do mod e apagada (a original volta a valer).
	 */
	public static String trySave(MinecraftServer server, CustomRecipe recipe, String replacesId) {
		// pedra de amolar nao tem receita "de verdade" no jogo: so checamos se os itens existem
		String error = recipe.station() == Station.GRINDSTONE || recipe.station() == Station.FLETCHING ? RecipeBuilder.validate(server.registryAccess(), recipe)
				: RecipeBuilder.build(server.registryAccess(), recipe).error();
		if (error != null) {
			return error;
		}
		if (RecipeCatalog.restoresOriginal(server, recipe)) {
			RecipeStore.delete(recipe.id());
			if (replacesId != null && !replacesId.isEmpty()) {
				RecipeStore.delete(replacesId);
			}
		} else {
			RecipeStore.upsert(recipe, replacesId);
		}
		RecipeApplier.apply(server, true);
		broadcastList(server);
		return null;
	}

	public static void save(MinecraftServer server, ServerPlayer player, CustomRecipe recipe, String replacesId) {
		String error = trySave(server, recipe, replacesId);
		if (error != null) {
			player.sendSystemMessage(Component.translatable("craftings_control.message.invalid", error).withStyle(ChatFormatting.RED));
		} else {
			boolean restored = RecipeStore.find(recipe.id()) == null;
			CraftingsControl.LOGGER.info("{} {} a receita '{}'", player.getName().getString(), restored ? "restaurou" : "salvou", recipe.name());
			player.sendSystemMessage(Component.translatable(restored ? "craftings_control.message.restored" : "craftings_control.message.saved",
					recipe.name()).withStyle(ChatFormatting.GREEN));
		}
	}

	public static boolean tryDelete(MinecraftServer server, String idOrName) {
		CustomRecipe found = RecipeStore.find(idOrName);
		if (found == null) {
			return false;
		}
		RecipeStore.delete(found.id());
		RecipeApplier.apply(server, true);
		broadcastList(server);
		return true;
	}

	public static void delete(MinecraftServer server, ServerPlayer player, String id) {
		if (tryDelete(server, id)) {
			player.sendSystemMessage(Component.translatable("craftings_control.message.deleted", id).withStyle(ChatFormatting.YELLOW));
		} else {
			player.sendSystemMessage(Component.translatable("craftings_control.message.not_found", id).withStyle(ChatFormatting.RED));
		}
	}

	public static void sendList(ServerPlayer player, MinecraftServer server) {
		if (!ServerPlayNetworking.canSend(player, Payloads.RecipeList.TYPE)) {
			return;
		}
		List<CustomRecipe> all = RecipeStore.load();
		ServerPlayNetworking.send(player, new Payloads.RecipeList(RecipeStore.toJsonArray(all).toString(), canEdit(server, player)));
	}

	/** Envia todas as receitas em paginas pequenas (o limite de um pacote do servidor e ~1 MiB). */
	public static void sendAll(ServerPlayer player, MinecraftServer server) {
		if (!ServerPlayNetworking.canSend(player, Payloads.AllRecipes.TYPE)) {
			return;
		}
		JsonArray all = RecipeCatalog.build(server);
		final int pageSize = 120;
		int pages = Math.max(1, (all.size() + pageSize - 1) / pageSize);
		boolean edit = canEdit(server, player);
		for (int page = 0; page < pages; page++) {
			JsonArray chunk = new JsonArray();
			for (int i = page * pageSize; i < Math.min(all.size(), (page + 1) * pageSize); i++) {
				chunk.add(all.get(i));
			}
			ServerPlayNetworking.send(player, new Payloads.AllRecipes(page, pages, chunk.toString(), edit));
		}
	}

	public static void broadcastList(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			sendList(player, server);
			sendAll(player, server);
		}
	}
}
