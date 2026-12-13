package com.craftingscontrol.client;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import com.craftingscontrol.net.Payloads;
import com.craftingscontrol.recipe.CustomRecipe;
import com.craftingscontrol.recipe.RecipeStore;

/**
 * Ponte entre as telas e os dados.
 * <ul>
 *   <li>Dentro de um mundo: tudo passa pelo servidor (pacotes). Vale para singleplayer tambem.</li>
 *   <li>Fora de um mundo (ex.: Mod Menu no menu inicial): le/escreve direto o arquivo de config;
 *       as receitas entram em vigor quando um mundo for aberto.</li>
 * </ul>
 */
public final class ClientState {
	private static List<CustomRecipe> cache = List.of();
	private static boolean canEdit = true;

	/** Uma linha da lista completa. {@code source}: "vanilla", "mod" ou "other"; {@code preset}: pre-pronta do mod. */
	public record Entry(CustomRecipe recipe, String source, boolean editable, String origin, boolean preset,
			boolean disabled, String reason) {
	}

	private static List<Entry> all = List.of();
	private static List<Entry> building = new ArrayList<>();

	private ClientState() {
	}

	public static List<Entry> all() {
		return all;
	}

	/** Atualiza a lista completa (vanilla + outros mods + mod). */
	public static void refreshAll() {
		if (!inWorld()) {
			List<Entry> list = new ArrayList<>();
			for (CustomRecipe r : RecipeStore.load()) {
				list.add(new Entry(r, "mod", true, r.replaces(), false, false, ""));
			}
			all = list;
		} else if (serverHasMod()) {
			ClientPlayNetworking.send(new Payloads.RequestAll());
		} else {
			all = List.of();
		}
	}

	public static void onAll(int page, int pages, String json, boolean edit) {
		if (page == 0) {
			building = new ArrayList<>();
		}
		try {
			for (var e : JsonParser.parseString(json).getAsJsonArray()) {
				var o = e.getAsJsonObject();
				building.add(new Entry(CustomRecipe.fromJson(o),
						o.has("source") ? o.get("source").getAsString() : "mod",
						!o.has("editable") || o.get("editable").getAsBoolean(),
						o.has("origin") ? o.get("origin").getAsString() : "",
						o.has("preset") && o.get("preset").getAsBoolean(),
						o.has("disabled") && o.get("disabled").getAsBoolean(),
						o.has("reason") ? o.get("reason").getAsString() : ""));
			}
		} catch (RuntimeException ex) {
			// pagina invalida: ignora
		}
		canEdit = edit;
		if (page >= pages - 1) {
			all = building;
		}
	}

	public static boolean inWorld() {
		return Minecraft.getInstance().level != null;
	}

	public static boolean serverHasMod() {
		return inWorld() && ClientPlayNetworking.canSend(Payloads.Save.TYPE);
	}

	/** Atualiza a lista: pede ao servidor (em mundo) ou le o arquivo (fora de mundo). */
	public static void refresh() {
		if (!inWorld()) {
			cache = RecipeStore.load();
			canEdit = true;
		} else if (serverHasMod()) {
			ClientPlayNetworking.send(new Payloads.RequestList());
		} else {
			cache = List.of();
		}
	}

	public static void onList(String json, boolean edit) {
		try {
			JsonArray arr = JsonParser.parseString(json).getAsJsonArray();
			cache = RecipeStore.fromJsonArray(arr);
		} catch (RuntimeException e) {
			cache = List.of();
		}
		canEdit = edit;
	}

	public static void onDisconnect() {
		cache = List.of();
		all = List.of();
		canEdit = true;
	}

	public static List<CustomRecipe> recipes() {
		return cache;
	}

	public static boolean canSave() {
		return !inWorld() || (serverHasMod() && canEdit);
	}

	public static Component cannotSaveReason() {
		if (inWorld() && !serverHasMod()) {
			return Component.translatable("craftings_control.reason.server_without_mod");
		}
		return Component.translatable("craftings_control.reason.no_permission");
	}

	public static void save(CustomRecipe recipe, String replacesId) {
		if (inWorld()) {
			ClientPlayNetworking.send(new Payloads.Save(recipe.toJson().toString(), replacesId));
		} else {
			RecipeStore.upsert(recipe, replacesId);
			refresh();
		}
	}

	/** Liga/desliga uma receita pre-pronta (so em mundo; fora dele nao ha pre-prontas na lista). */
	public static void setPresetEnabled(String recipeId, boolean enabled) {
		if (inWorld()) {
			ClientPlayNetworking.send(new Payloads.SetPresetEnabled(recipeId, enabled));
		}
	}

	public static void delete(String id) {
		if (inWorld()) {
			ClientPlayNetworking.send(new Payloads.Delete(id));
		} else {
			RecipeStore.delete(id);
			refresh();
		}
	}
}
