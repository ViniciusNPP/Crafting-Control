package com.craftingscontrol;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.resources.Identifier;

import net.fabricmc.api.ModInitializer;

import com.craftingscontrol.fletching.Fletching;
import com.craftingscontrol.net.Payloads;
import com.craftingscontrol.server.CraftingsCommands;
import com.craftingscontrol.server.ServerHandler;

public class CraftingsControl implements ModInitializer {
	public static final String MOD_ID = "craftings_control";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		Payloads.register();
		ServerHandler.register();
		CraftingsCommands.register();
		Fletching.register();
		LOGGER.info("Craftings control carregado.");
	}
}
