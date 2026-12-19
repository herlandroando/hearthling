package com.greenmine.hearthling.registry;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.item.BrightTorchBlockItem;
import com.greenmine.hearthling.item.EclipseHalberdFragmentItem;
import com.greenmine.hearthling.item.EclipseSigilItem;
import com.greenmine.hearthling.item.HearthCoreItem;
import com.greenmine.hearthling.item.MobCaptureOrbItem;
import com.greenmine.hearthling.item.MysticStaffItem;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.item.UmbralIncenseItem;
import com.greenmine.hearthling.item.VoidCrackCatalystItem;
import com.greenmine.hearthling.item.VoidStringItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final TagKey<Item> EARTHLING_MOSS_TAG = ItemTags.create(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "earthling_moss")
    );

    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(HearthlingMod.MOD_ID);

    public static final DeferredItem<Item> HEARTHLING_TOTEM = ITEMS.register(
            "hearthling_totem",
            () -> new BlockItem(ModBlocks.HEARTHLING_TOTEM.get(), new Item.Properties().stacksTo(1).rarity(Rarity.RARE))
    );

    public static final DeferredItem<Item> BRIGHT_TORCH = ITEMS.register(
            "bright_torch",
            () -> new BrightTorchBlockItem(ModBlocks.BRIGHT_TORCH.get(), new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON))
    );

    public static final DeferredItem<Item> MINE_SHAFT_GATE = ITEMS.register(
            "mine_shaft_gate",
            () -> new BlockItem(ModBlocks.MINE_SHAFT_GATE.get(), new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON))
    );

    public static final DeferredItem<Item> INVENTORY_SHELF = ITEMS.register(
            "inventory_shelf",
            () -> new BlockItem(ModBlocks.INVENTORY_SHELF.get(), new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON))
    );
    public static final DeferredItem<Item> FARMER_TOOL_BLOCK = ITEMS.register(
            "farmer_tool_block",
            () -> new BlockItem(ModBlocks.FARMER_TOOL_BLOCK.get(), new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON))
    );
    public static final DeferredItem<Item> EARTHLING_ANVIL = ITEMS.register(
            "earthling_anvil",
            () -> new BlockItem(ModBlocks.EARTHLING_ANVIL.get(), new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON))
    );
    public static final DeferredItem<Item> BARN_TROUGH = ITEMS.register(
            "barn_trough",
            () -> new BlockItem(ModBlocks.BARN_TROUGH.get(), new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON))
    );
    public static final DeferredItem<Item> KITCHEN_HEARTH = ITEMS.register(
            "kitchen_hearth",
            () -> new BlockItem(ModBlocks.KITCHEN_HEARTH.get(), new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON))
    );
    public static final DeferredItem<Item> LUMBERJACK_STUMP = ITEMS.register(
            "lumberjack_stump",
            () -> new BlockItem(ModBlocks.LUMBERJACK_STUMP.get(), new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON))
    );
    public static final DeferredItem<Item> ANGLER_DOCK_POST = ITEMS.register(
            "angler_dock_post",
            () -> new BlockItem(ModBlocks.ANGLER_DOCK_POST.get(), new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON))
    );
    public static final DeferredItem<Item> GUARD_WATCH_POST = ITEMS.register(
            "guard_watch_post",
            () -> new BlockItem(ModBlocks.GUARD_WATCH_POST.get(), new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON))
    );
    public static final DeferredItem<Item> MYSTIC_ALTAR = ITEMS.register(
            "mystic_altar",
            () -> new BlockItem(ModBlocks.MYSTIC_ALTAR.get(), new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON))
    );
    public static final DeferredItem<Item> BUILDER_DRAFTING_TABLE = ITEMS.register(
            "builder_drafting_table",
            () -> new BlockItem(ModBlocks.BUILDER_DRAFTING_TABLE.get(), new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON))
    );

    public static final DeferredItem<Item> RIFT_VEIN_STONE = ITEMS.register(
            "rift_vein_stone",
            () -> new BlockItem(ModBlocks.RIFT_VEIN_STONE.get(), new Item.Properties().rarity(Rarity.UNCOMMON))
    );

    public static final DeferredItem<Item> VOID_RUNE_PILLAR = ITEMS.register(
            "void_rune_pillar",
            () -> new BlockItem(ModBlocks.VOID_RUNE_PILLAR.get(), new Item.Properties().rarity(Rarity.UNCOMMON))
    );

    public static final DeferredItem<Item> RUNE_STONE = ITEMS.register(
            "rune_stone",
            () -> new RuneStoneItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON))
    );

    public static final DeferredItem<Item> MOB_CAPTURE_ORB = ITEMS.register(
            "mob_capture_orb",
            () -> new MobCaptureOrbItem(new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON))
    );

    public static final DeferredItem<Item> MYSTIC_STAFF = ITEMS.register(
            "mystic_staff",
            () -> new MysticStaffItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE))
    );

    public static final DeferredItem<Item> ECLIPSE_SIGIL = ITEMS.register(
            "eclipse_sigil",
            () -> new EclipseSigilItem(new Item.Properties().stacksTo(16).rarity(Rarity.RARE))
    );

    public static final DeferredItem<Item> ECLIPSE_HALBERD_FRAGMENT = ITEMS.register(
            "eclipse_halberd_fragment",
            () -> new EclipseHalberdFragmentItem(new Item.Properties().stacksTo(64).rarity(Rarity.RARE))
    );

    public static final DeferredItem<Item> UMBRAL_INCENSE = ITEMS.register(
            "umbral_incense",
            () -> new UmbralIncenseItem(new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON))
    );

    public static final DeferredItem<Item> VOID_CRACK_CATALYST = ITEMS.register(
            "void_crack_catalyst",
            () -> new VoidCrackCatalystItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC))
    );

    public static final DeferredItem<Item> HEARTH_CORE = ITEMS.register(
            "hearth_core",
            () -> new HearthCoreItem(new Item.Properties().stacksTo(16).rarity(Rarity.EPIC))
    );

    public static final DeferredItem<Item> VOID_STRING = ITEMS.register(
            "void_string",
            () -> new VoidStringItem(new Item.Properties().stacksTo(64).rarity(Rarity.UNCOMMON))
    );

    public static final DeferredItem<Item> EARTHLING_SPAWN_EGG = ITEMS.register(
            "earthling_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.EARTHLING, 0x597D45, 0xA96BFF, new Item.Properties())
    );

    public static final DeferredItem<Item> UMBRAL_WISP_SPAWN_EGG = ITEMS.register(
            "umbral_wisp_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.UMBRAL_WISP, 0x1E1A2B, 0xC084FC, new Item.Properties())
    );

    public static final DeferredItem<Item> HOLLOW_HUSK_SPAWN_EGG = ITEMS.register(
            "hollow_husk_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.HOLLOW_HUSK, 0x4A4A52, 0x9333EA, new Item.Properties())
    );

    public static final DeferredItem<Item> HOLLOW_MYSTIC_SPAWN_EGG = ITEMS.register(
            "hollow_mystic_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.HOLLOW_MYSTIC, 0x3B3442, 0xD946EF, new Item.Properties())
    );

    public static final DeferredItem<Item> ECLIPSE_WARDEN_SPAWN_EGG = ITEMS.register(
            "eclipse_warden_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.ECLIPSE_WARDEN, 0x171420, 0xB36BFF, new Item.Properties())
    );

    public static final DeferredItem<Item> VOID_WEAVER_SPAWN_EGG = ITEMS.register(
            "void_weaver_spawn_egg",
            () -> new DeferredSpawnEggItem(ModEntities.VOID_WEAVER, 0x120E1D, 0xD8B4FE, new Item.Properties())
    );

    private ModItems() {}
}
