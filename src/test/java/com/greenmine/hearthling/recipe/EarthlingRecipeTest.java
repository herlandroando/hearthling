package com.greenmine.hearthling.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.greenmine.hearthling.registry.ModItems;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class EarthlingRecipeTest {

    private static final List<String> ALL_RECIPE_FILES = List.of(
            "angler_dock_post.json",
            "barn_trough.json",
            "bright_torch.json",
            "bright_torch_relight.json",
            "builder_drafting_table.json",
            "earthling_anvil.json",
            "farmer_tool_block.json",
            "guard_watch_post.json",
            "hearthling_totem.json",
            "inventory_shelf.json",
            "kitchen_hearth.json",
            "lumberjack_stump.json",
            "mine_shaft_gate.json",
            "mob_capture_orb.json",
            "mystic_altar.json",
            "mystic_staff.json",
            "rune_stone.json",
            "void_crack_catalyst.json"
    );

    private static final Set<String> DISALLOWED_STATIC_ITEMS = Set.of(
            "minecraft:oak_planks",
            "minecraft:oak_log",
            "minecraft:cobblestone",
            "minecraft:stone_bricks",
            "minecraft:chest",
            "minecraft:barrel",
            "minecraft:stick",
            "minecraft:crafting_table",
            "minecraft:wheat",
            "minecraft:hay_block",
            "minecraft:glass",
            "minecraft:anvil",
            "minecraft:iron_ingot",
            "minecraft:copper_ingot",
            "minecraft:amethyst_shard",
            "minecraft:diamond",
            "minecraft:emerald",
            "minecraft:lapis_lazuli",
            "minecraft:copper_block",
            "minecraft:blaze_rod",
            "minecraft:crying_obsidian"
    );

    @Test
    void hearthlingTotemRecipeUsesDynamicMaterialTags() throws Exception {
        JsonObject recipe = readJsonResource("/data/hearthling/recipe/hearthling_totem.json");
        assertEquals("minecraft:crafting_shaped", recipe.get("type").getAsString());

        JsonObject key = recipe.getAsJsonObject("key");
        assertKeyTag(key, "C", "c:ingots/copper");
        assertKeyTag(key, "A", "c:gems/amethyst");
        assertKeyTag(key, "I", "c:ingots/iron");
        assertKeyTag(key, "M", "hearthling:earthling_moss");
        assertKeyTag(key, "B", "minecraft:stone_bricks");

        JsonObject result = recipe.getAsJsonObject("result");
        assertEquals("hearthling:hearthling_totem", result.get("id").getAsString());
        assertEquals(1, result.get("count").getAsInt());
    }

    @Test
    void mobCaptureOrbRecipeIsAccessibleAndUsesDynamicTags() throws Exception {
        JsonObject recipe = readJsonResource("/data/hearthling/recipe/mob_capture_orb.json");
        assertEquals("minecraft:crafting_shaped", recipe.get("type").getAsString());

        JsonObject key = recipe.getAsJsonObject("key");
        assertFalse(key.has("E"), "Mob Capture Orb should no longer require Ender Pearl");
        assertKeyTag(key, "G", "c:glass_blocks/colorless");
        assertKeyTag(key, "A", "c:gems/amethyst");
        assertKeyTag(key, "I", "c:ingots/iron");
        assertKeyTag(key, "M", "hearthling:earthling_moss");

        JsonObject result = recipe.getAsJsonObject("result");
        assertEquals("hearthling:mob_capture_orb", result.get("id").getAsString());
        assertEquals(2, result.get("count").getAsInt());
    }

    @Test
    void brightTorchRuneStoneGateStaffAndCatalystRecipesUseDynamicTags() throws Exception {
        JsonObject torch = readJsonResource("/data/hearthling/recipe/bright_torch.json");
        assertEquals("hearthling:bright_torch", torch.getAsJsonObject("result").get("id").getAsString());
        JsonObject torchKey = torch.getAsJsonObject("key");
        assertKeyTag(torchKey, "A", "c:gems/amethyst");
        assertKeyTag(torchKey, "C", "c:ingots/copper");
        assertKeyItem(torchKey, "T", "minecraft:torch");
        assertKeyTag(torchKey, "S", "c:rods/wooden");

        JsonObject rune = readJsonResource("/data/hearthling/recipe/rune_stone.json");
        assertEquals("hearthling:rune_stone", rune.getAsJsonObject("result").get("id").getAsString());
        JsonObject runeKey = rune.getAsJsonObject("key");
        assertKeyItem(runeKey, "S", "minecraft:smooth_stone");
        assertKeyTag(runeKey, "A", "c:gems/amethyst");
        assertKeyTag(runeKey, "L", "c:gems/lapis");

        JsonObject gate = readJsonResource("/data/hearthling/recipe/mine_shaft_gate.json");
        assertEquals("hearthling:mine_shaft_gate", gate.getAsJsonObject("result").get("id").getAsString());
        JsonObject gateKey = gate.getAsJsonObject("key");
        assertKeyTag(gateKey, "P", "minecraft:planks");
        assertKeyItem(gateKey, "I", "minecraft:iron_pickaxe");
        assertKeyItem(gateKey, "T", "minecraft:torch");
        assertKeyTag(gateKey, "A", "c:gems/amethyst");
        assertKeyTag(gateKey, "B", "minecraft:stone_bricks");

        JsonObject staff = readJsonResource("/data/hearthling/recipe/mystic_staff.json");
        assertEquals("minecraft:crafting_shaped", staff.get("type").getAsString());
        assertEquals("hearthling:mystic_staff", staff.getAsJsonObject("result").get("id").getAsString());
        JsonObject staffKey = staff.getAsJsonObject("key");
        assertKeyTag(staffKey, "D", "c:gems/diamond");
        assertKeyItem(staffKey, "A", "minecraft:amethyst_block");
        assertKeyTag(staffKey, "E", "c:gems/emerald");
        assertKeyTag(staffKey, "C", "c:storage_blocks/copper");
        assertKeyTag(staffKey, "B", "c:rods/blaze");

        JsonObject catalyst = readJsonResource("/data/hearthling/recipe/void_crack_catalyst.json");
        assertEquals("hearthling:void_crack_catalyst", catalyst.getAsJsonObject("result").get("id").getAsString());
        JsonObject catalystKey = catalyst.getAsJsonObject("key");
        assertKeyItem(catalystKey, "S", "hearthling:eclipse_sigil");
        assertKeyTag(catalystKey, "A", "c:gems/amethyst");
        assertKeyTag(catalystKey, "C", "c:obsidians/crying");
    }

    @Test
    void allJobWorkingObjectRecipesUseDynamicWoodAndMaterialTags() throws Exception {
        for (String name : List.of(
                "angler_dock_post.json",
                "barn_trough.json",
                "builder_drafting_table.json",
                "farmer_tool_block.json",
                "guard_watch_post.json",
                "inventory_shelf.json",
                "lumberjack_stump.json"
        )) {
            JsonObject recipe = readJsonResource("/data/hearthling/recipe/" + name);
            assertKeyTag(recipe.getAsJsonObject("key"), "P", "minecraft:planks");
        }

        JsonObject anglerKey = readJsonResource("/data/hearthling/recipe/angler_dock_post.json").getAsJsonObject("key");
        assertKeyItem(anglerKey, "T", "minecraft:fishing_rod");
        assertKeyTag(anglerKey, "C", "c:barrels/wooden");

        JsonObject barnKey = readJsonResource("/data/hearthling/recipe/barn_trough.json").getAsJsonObject("key");
        assertKeyTag(barnKey, "T", "c:crops/wheat");
        assertKeyTag(barnKey, "C", "c:storage_blocks/wheat");

        JsonObject builderKey = readJsonResource("/data/hearthling/recipe/builder_drafting_table.json").getAsJsonObject("key");
        assertKeyItem(builderKey, "T", "minecraft:paper");
        assertKeyTag(builderKey, "C", "c:player_workstations/crafting_tables");

        JsonObject farmerKey = readJsonResource("/data/hearthling/recipe/farmer_tool_block.json").getAsJsonObject("key");
        assertKeyItem(farmerKey, "T", "minecraft:iron_hoe");
        assertKeyItem(farmerKey, "C", "minecraft:composter");

        JsonObject guardKey = readJsonResource("/data/hearthling/recipe/guard_watch_post.json").getAsJsonObject("key");
        assertKeyItem(guardKey, "T", "minecraft:iron_sword");
        assertKeyItem(guardKey, "C", "minecraft:lantern");

        JsonObject shelfKey = readJsonResource("/data/hearthling/recipe/inventory_shelf.json").getAsJsonObject("key");
        assertKeyTag(shelfKey, "T", "c:ingots/iron");
        assertKeyTag(shelfKey, "C", "c:chests/wooden");

        JsonObject stumpKey = readJsonResource("/data/hearthling/recipe/lumberjack_stump.json").getAsJsonObject("key");
        assertKeyItem(stumpKey, "T", "minecraft:iron_axe");
        assertKeyTag(stumpKey, "C", "minecraft:logs");

        JsonObject anvilKey = readJsonResource("/data/hearthling/recipe/earthling_anvil.json").getAsJsonObject("key");
        assertKeyTag(anvilKey, "P", "c:ingots/iron");
        assertKeyTag(anvilKey, "T", "c:ingots/copper");
        assertKeyTag(anvilKey, "C", "minecraft:anvil");

        JsonObject hearthKey = readJsonResource("/data/hearthling/recipe/kitchen_hearth.json").getAsJsonObject("key");
        assertKeyTag(hearthKey, "P", "c:cobblestones");
        assertKeyItem(hearthKey, "T", "minecraft:campfire");
        assertKeyItem(hearthKey, "C", "minecraft:smoker");

        JsonObject altarKey = readJsonResource("/data/hearthling/recipe/mystic_altar.json").getAsJsonObject("key");
        assertKeyTag(altarKey, "P", "minecraft:stone_bricks");
        assertKeyTag(altarKey, "T", "c:gems/amethyst");
        assertKeyItem(altarKey, "C", "minecraft:amethyst_block");
    }

    @Test
    void noRecipeHardcodesOakOrReplaceableStaticMaterials() throws Exception {
        for (String file : ALL_RECIPE_FILES) {
            JsonObject recipe = readJsonResource("/data/hearthling/recipe/" + file);
            if (recipe.has("key")) {
                for (Map.Entry<String, JsonElement> entry : recipe.getAsJsonObject("key").entrySet()) {
                    JsonObject val = entry.getValue().getAsJsonObject();
                    if (val.has("item")) {
                        String item = val.get("item").getAsString();
                        assertFalse(DISALLOWED_STATIC_ITEMS.contains(item),
                                file + " key " + entry.getKey() + " should use a tag instead of static item " + item);
                    }
                }
            }
            if (recipe.has("ingredients")) {
                for (JsonElement ing : recipe.getAsJsonArray("ingredients")) {
                    JsonObject val = ing.getAsJsonObject();
                    if (val.has("item")) {
                        String item = val.get("item").getAsString();
                        assertFalse(DISALLOWED_STATIC_ITEMS.contains(item),
                                file + " ingredient should use a tag instead of static item " + item);
                    }
                }
            }
        }
    }

    @Test
    void earthlingMossTagContainsAccessibleGreeneryAndMoss() throws Exception {
        JsonObject tag = readJsonResource("/data/hearthling/tags/item/earthling_moss.json");
        assertFalse(tag.get("replace").getAsBoolean());

        List<String> values = toStringList(tag.getAsJsonArray("values"));
        assertEquals(List.of(
                "minecraft:moss_block",
                "minecraft:mossy_cobblestone",
                "minecraft:vine",
                "minecraft:glow_lichen",
                "#minecraft:saplings",
                "#minecraft:leaves"
        ), values);
        assertEquals("hearthling:earthling_moss", ModItems.EARTHLING_MOSS_TAG.location().toString());
    }

    private static void assertKeyTag(JsonObject key, String symbol, String expectedTag) {
        JsonObject obj = key.getAsJsonObject(symbol);
        assertNotNull(obj, "Missing recipe key: " + symbol);
        assertTrue(obj.has("tag"), "Expected tag for key " + symbol + " but got " + obj);
        assertEquals(expectedTag, obj.get("tag").getAsString());
    }

    private static void assertKeyItem(JsonObject key, String symbol, String expectedItem) {
        JsonObject obj = key.getAsJsonObject(symbol);
        assertNotNull(obj, "Missing recipe key: " + symbol);
        assertTrue(obj.has("item"), "Expected item for key " + symbol + " but got " + obj);
        assertEquals(expectedItem, obj.get("item").getAsString());
    }

    private static JsonObject readJsonResource(String resourcePath) throws IOException {
        try (InputStream stream = EarthlingRecipeTest.class.getResourceAsStream(resourcePath)) {
            assertNotNull(stream, "Missing classpath resource: " + resourcePath);
            try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
    }

    private static List<String> toStringList(JsonArray array) {
        List<String> values = new ArrayList<>(array.size());
        for (JsonElement element : array) {
            values.add(element.getAsString());
        }
        return values;
    }
}
