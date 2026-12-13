package com.craftingscontrol.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

import com.craftingscontrol.CraftingsControl;

/** Pacotes do mod. Todos usam texto/JSON simples para ficarem estaveis entre versoes. */
public final class Payloads {
	private Payloads() {
	}

	/** Servidor -> cliente: abre uma tela ("editor" ou "list"). */
	public record OpenScreen(String screen) implements CustomPacketPayload {
		public static final Type<OpenScreen> TYPE = new Type<>(CraftingsControl.id("open_screen"));
		public static final StreamCodec<RegistryFriendlyByteBuf, OpenScreen> CODEC =
				StreamCodec.composite(ByteBufCodecs.STRING_UTF8, OpenScreen::screen, OpenScreen::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Servidor -> cliente: lista de receitas (JSON) e se o jogador pode edita-las. */
	public record RecipeList(String json, boolean canEdit) implements CustomPacketPayload {
		public static final Type<RecipeList> TYPE = new Type<>(CraftingsControl.id("recipe_list"));
		public static final StreamCodec<RegistryFriendlyByteBuf, RecipeList> CODEC = StreamCodec.composite(
				ByteBufCodecs.stringUtf8(900_000), RecipeList::json,
				ByteBufCodecs.BOOL, RecipeList::canEdit,
				RecipeList::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Cliente -> servidor: pede a lista atual. */
	public record RequestList() implements CustomPacketPayload {
		public static final Type<RequestList> TYPE = new Type<>(CraftingsControl.id("request_list"));
		public static final StreamCodec<RegistryFriendlyByteBuf, RequestList> CODEC = StreamCodec.unit(new RequestList());

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Cliente -> servidor: salva uma receita. {@code replaces} e o id antigo (ao renomear). */
	public record Save(String json, String replaces) implements CustomPacketPayload {
		public static final Type<Save> TYPE = new Type<>(CraftingsControl.id("save"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Save> CODEC = StreamCodec.composite(
				ByteBufCodecs.STRING_UTF8, Save::json,
				ByteBufCodecs.STRING_UTF8, Save::replaces,
				Save::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Cliente -> servidor: apaga uma receita pelo id. */
	public record Delete(String id) implements CustomPacketPayload {
		public static final Type<Delete> TYPE = new Type<>(CraftingsControl.id("delete"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Delete> CODEC =
				StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Delete::id, Delete::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Cliente -> servidor: liga ou desliga uma receita pre-pronta (id completo da receita). */
	public record SetPresetEnabled(String id, boolean enabled) implements CustomPacketPayload {
		public static final Type<SetPresetEnabled> TYPE = new Type<>(CraftingsControl.id("set_preset_enabled"));
		public static final StreamCodec<RegistryFriendlyByteBuf, SetPresetEnabled> CODEC = StreamCodec.composite(
				ByteBufCodecs.STRING_UTF8, SetPresetEnabled::id,
				ByteBufCodecs.BOOL, SetPresetEnabled::enabled,
				SetPresetEnabled::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Cliente -> servidor: pede todas as receitas (vanilla, outros mods e deste mod). */
	public record RequestAll() implements CustomPacketPayload {
		public static final Type<RequestAll> TYPE = new Type<>(CraftingsControl.id("request_all"));
		public static final StreamCodec<RegistryFriendlyByteBuf, RequestAll> CODEC = StreamCodec.unit(new RequestAll());

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Servidor -> cliente: uma pagina (pedaco) da lista completa de receitas. */
	public record AllRecipes(int page, int pages, String json, boolean canEdit) implements CustomPacketPayload {
		public static final Type<AllRecipes> TYPE = new Type<>(CraftingsControl.id("all_recipes"));
		public static final StreamCodec<RegistryFriendlyByteBuf, AllRecipes> CODEC = StreamCodec.composite(
				ByteBufCodecs.VAR_INT, AllRecipes::page,
				ByteBufCodecs.VAR_INT, AllRecipes::pages,
				ByteBufCodecs.stringUtf8(900_000), AllRecipes::json,
				ByteBufCodecs.BOOL, AllRecipes::canEdit,
				AllRecipes::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(AllRecipes.TYPE, AllRecipes.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(RequestAll.TYPE, RequestAll.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(OpenScreen.TYPE, OpenScreen.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(RecipeList.TYPE, RecipeList.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(RequestList.TYPE, RequestList.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Save.TYPE, Save.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Delete.TYPE, Delete.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SetPresetEnabled.TYPE, SetPresetEnabled.CODEC);
	}
}
