package com.craftingscontrol.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import com.craftingscontrol.client.screen.FletchingScreen;
import com.craftingscontrol.client.screen.RecipeEditorScreen;
import com.craftingscontrol.client.screen.RecipeListScreen;
import com.craftingscontrol.net.Payloads;

public class CraftingsControlClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		MenuScreens.register(com.craftingscontrol.fletching.Fletching.MENU, FletchingScreen::new);
		ClientPlayNetworking.registerGlobalReceiver(Payloads.RecipeList.TYPE, (payload, context) ->
				ClientState.onList(payload.json(), payload.canEdit()));

		ClientPlayNetworking.registerGlobalReceiver(Payloads.AllRecipes.TYPE, (payload, context) ->
				ClientState.onAll(payload.page(), payload.pages(), payload.json(), payload.canEdit()));

		ClientPlayNetworking.registerGlobalReceiver(Payloads.OpenScreen.TYPE, (payload, context) -> {
			Minecraft mc = context.client();
			if ("list".equals(payload.screen())) {
				mc.gui.setScreen(new RecipeListScreen(null));
			} else {
				mc.gui.setScreen(new RecipeEditorScreen(null, null));
			}
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientState.onDisconnect());
	}
}
