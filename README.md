# Craftings Control

Create, edit, and customize crafting recipes directly in Minecraft! With an intuitive visual interface, **Craftings Control** allows you to modify recipes from different workstations, create new combinations, and customize your gameplay experience, all without the need for datapacks.

## Download

- **Direct Download:** Available in [Releases](../../releases).
- **CurseForge:** Coming soon.
- **Modrinth:** Coming soon.

## Compatibility

| Minecraft | Loader |
| :-------: | :----: |
| 26.2 | Fabric |

## Features

### Recipe Editor

Create and edit vanilla and modded recipes directly in-game through a visual interface. Search for items, use tags, choose ingredients, set the output, and customize the recipe layout.

- Support for *Shaped* and *Shapeless* recipes.
- Search for vanilla and modded items.
- Support for item tags.
- Customize output quantities.
- Set minimum and maximum craft amounts, when supported by the workstation.
- Configure potion effects and enchantments.

### Multiple Workstation Support

The mod allows you to create and customize recipes for different workstations:

- Crafting Table
- Furnace
- Blast Furnace
- Smoker
- Campfire
- Soul Campfire
- Smithing Table
- Grindstone
- Fletching Table

Each workstation has its own layout and configuration options.

### Recipe List

View and manage available recipes in the game through a single interface.

- Filters for vanilla, modded, and mod-created recipes.
- Search recipes by name.
- Edit and remove recipes.
- Enable and disable built-in recipes.

### Built-in Recipes

- Coloring: Recolor concrete, concrete powder, terracotta, glass, glass panes, candles, banners, harnesses, and carpets.

- Stone and Building Blocks: Slabs, stairs, walls, bricks, clay, quartz, and packed ice conversions.

- Woodworking: Logs and planks to sticks, doors, buttons, trapdoors, signs, hanging signs, and chests.

- Tools and Equipment: Strip logs and wood, horse armor, and nautilus armor.

- Furnace Recipes: Smelting raw metal blocks into ingots and melting tools and armor into their respective materials.

- Other Recipes: Piston conversions, dropper/dispenser conversions, melon conversions, wool to string, and blue ice recipes.

- Grindstone: Disenchant enchanted items into enchanted books.

- Fletching Table: Arrow crafting and arrow cleaning recipes.

### Effects and Enchantments System

- Add potion effects to items that support them, choosing a specific level or allowing any level.
- Add one or multiple enchantments to the same crafting ingredient or output item.
- Preserve effects and enchantments when using items in compatible recipes.

### Game Integration

Recipes are applied directly to Minecraft's recipe system, without the need for datapacks or manually executing `/reload`.

- Recipes are stored globally in `config/craftings_control/recipes.json`.
- Changes are synchronized with players.
- Recipes are automatically reapplied when entering a world.
- Dedicated server support, provided the mod is installed on both the server and the client.

## Commands

| Command | Description |
| ------- | ----------- |
| `/craftingscontrol open` | Opens the recipe editor. |
| `/craftingscontrol open list` | Opens the recipe list. |
| `/craftingscontrol list` | Lists recipes through the command. |
| `/craftingscontrol remove <name or id>` | Removes a recipe. |
| `/craftingscontrol apply` | Reapplies recipes. |

You can also create recipes directly using the `/craftingscontrol set` command.

For example, the following command creates a recipe that turns 6 stone blocks into 4 stone bricks:

```mcfunction
/craftingscontrol set minecraft:stone, minecraft:stone, null, minecraft:stone, minecraft:stone, null, minecraft:stone, minecraft:stone, null create minecraft:stone_bricks 4
```

The ingredients are defined in order, from left to right and top to bottom. Use `null` for empty slots.

## Known Limitations

- Editing recipes on dedicated servers requires OP level 2 permissions.
- The mod must be installed on both the client and the server to work on dedicated servers.
- The `doLimitedCrafting` gamerule prevents recipes from this mod from being used when enabled.

## License

Licensed under GPL-3.0-only. Source: https://github.com/ViniciusNPP/Crafting-Control
