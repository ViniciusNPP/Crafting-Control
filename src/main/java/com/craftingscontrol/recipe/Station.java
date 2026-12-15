package com.craftingscontrol.recipe;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Blocos funcionais cujas receitas o mod edita. Os ingredientes ficam sempre nas primeiras celulas
 * de {@link CustomRecipe#cells()}: fornalhas/fogueira usam a 0; a smithing table usa 0 = molde,
 * 1 = base, 2 = adicao. O indice 9 (nas telas) e sempre o resultado.
 */
public enum Station {
	CRAFTING("crafting", "minecraft:crafting_table", null, 0),
	FURNACE("furnace", "minecraft:furnace", "minecraft:smelting", 200),
	BLAST_FURNACE("blast_furnace", "minecraft:blast_furnace", "minecraft:blasting", 100),
	SMOKER("smoker", "minecraft:smoker", "minecraft:smoking", 100),
	CAMPFIRE("campfire", "minecraft:campfire", "minecraft:campfire_cooking", 600),
	/** Nao existe receita de pedra de amolar no jogo: estas ficam so no mod (ver {@link GrindstoneRecipes}). */
	GRINDSTONE("grindstone", "minecraft:grindstone", null, 0),
	SMITHING("smithing", "minecraft:smithing_table", "minecraft:smithing_transform", 0),
	/** Receitas da mesa de flecheiro: so no mod (ver {@code FletchingRecipes}). Celulas: 0 = topo, 1 = meio, 2 = baixo. */
	FLETCHING("fletching", "minecraft:fletching_table", null, 0);

	private final String id;
	private final String icon;
	private final @Nullable String jsonType;
	private final int defaultTime;

	Station(String id, String icon, @Nullable String jsonType, int defaultTime) {
		this.id = id;
		this.icon = icon;
		this.jsonType = jsonType;
		this.defaultTime = defaultTime;
	}

	public String id() {
		return id;
	}

	/** Id do item que representa o bloco (icone nos seletores). */
	public String icon() {
		return icon;
	}

	/** Tipo de receita do jogo; {@code null} para a mesa de trabalho (que tem dois: com e sem formato). */
	public @Nullable String jsonType() {
		return jsonType;
	}

	public boolean cooking() {
		return defaultTime > 0;
	}

	/** Tempo padrao de cozimento em ticks (0 se a estacao nao cozinha). */
	public int defaultTime() {
		return defaultTime;
	}

	/** Celulas de ingrediente que a tela mostra (as demais ficam sempre vazias). */
	public int[] slots() {
		return switch (this) {
			case CRAFTING -> new int[] {0, 1, 2, 3, 4, 5, 6, 7, 8};
			case SMITHING -> new int[] {0, 1, 2};
			case GRINDSTONE -> new int[] {0, 1};
			case FLETCHING -> new int[] {0, 1, 2};
			default -> new int[] {0};
		};
	}

	/** A receita tem o minimo para existir? (mesa: qualquer ingrediente; fornalhas: a entrada; smithing: a base). */
	public boolean hasRequiredInput(List<String> cells) {
		return switch (this) {
			case CRAFTING -> cells.stream().anyMatch(c -> !c.isEmpty());
			case SMITHING -> !cells.get(1).isEmpty();
			case GRINDSTONE -> !cells.get(0).isEmpty() || !cells.get(1).isEmpty();
			case FLETCHING -> !cells.get(0).isEmpty() || !cells.get(1).isEmpty() || !cells.get(2).isEmpty();
			default -> !cells.get(0).isEmpty();
		};
	}

	/** Item que desbloqueia a receita quando nada foi escolhido: na smithing, a base. */
	public int preferredUnlockCell() {
		return this == SMITHING ? 1 : 0;
	}

	public static Station fromId(@Nullable String id) {
		for (Station s : values()) {
			if (s.id.equals(id)) {
				return s;
			}
		}
		return CRAFTING;
	}

	/** Estacao de um tipo de receita do jogo, ou {@code null} se o mod nao edita esse tipo. */
	public static @Nullable Station fromType(String type) {
		if (type.equals("minecraft:crafting_shaped") || type.equals("minecraft:crafting_shapeless")) {
			return CRAFTING;
		}
		for (Station s : values()) {
			if (type.equals(s.jsonType)) {
				return s;
			}
		}
		return null;
	}
}
