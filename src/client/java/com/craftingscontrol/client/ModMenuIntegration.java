package com.craftingscontrol.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

import com.craftingscontrol.client.screen.HubScreen;

/** Botao "Configurar" do mod dentro do Mod Menu. */
public class ModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return parent -> new HubScreen(parent);
	}
}
