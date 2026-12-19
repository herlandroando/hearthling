package com.greenmine.hearthling.registry;

import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

public final class ModCreativeTabs {
    private ModCreativeTabs() {}

    public static void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(ModItems.HEARTHLING_TOTEM.get());
            event.accept(ModItems.BRIGHT_TORCH.get());
            event.accept(ModItems.MINE_SHAFT_GATE.get());
            event.accept(ModItems.RUNE_STONE.get());
            event.accept(ModItems.MOB_CAPTURE_ORB.get());
            event.accept(ModItems.MYSTIC_STAFF.get());
            event.accept(ModItems.UMBRAL_INCENSE.get());
            event.accept(ModItems.ECLIPSE_SIGIL.get());
            event.accept(ModItems.ECLIPSE_HALBERD_FRAGMENT.get());
            event.accept(ModItems.VOID_CRACK_CATALYST.get());
            event.accept(ModItems.HEARTH_CORE.get());
            event.accept(ModItems.VOID_STRING.get());
        } else if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(ModItems.HEARTHLING_TOTEM.get());
            event.accept(ModItems.BRIGHT_TORCH.get());
            event.accept(ModItems.MINE_SHAFT_GATE.get());
            event.accept(ModItems.INVENTORY_SHELF.get());
            event.accept(ModItems.FARMER_TOOL_BLOCK.get());
            event.accept(ModItems.EARTHLING_ANVIL.get());
            event.accept(ModItems.BARN_TROUGH.get());
            event.accept(ModItems.KITCHEN_HEARTH.get());
            event.accept(ModItems.LUMBERJACK_STUMP.get());
            event.accept(ModItems.ANGLER_DOCK_POST.get());
            event.accept(ModItems.GUARD_WATCH_POST.get());
            event.accept(ModItems.MYSTIC_ALTAR.get());
            event.accept(ModItems.BUILDER_DRAFTING_TABLE.get());
            event.accept(ModItems.RIFT_VEIN_STONE.get());
            event.accept(ModItems.VOID_RUNE_PILLAR.get());
        } else if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(ModItems.EARTHLING_SPAWN_EGG.get());
            event.accept(ModItems.UMBRAL_WISP_SPAWN_EGG.get());
            event.accept(ModItems.HOLLOW_HUSK_SPAWN_EGG.get());
            event.accept(ModItems.HOLLOW_MYSTIC_SPAWN_EGG.get());
            event.accept(ModItems.ECLIPSE_WARDEN_SPAWN_EGG.get());
            event.accept(ModItems.VOID_WEAVER_SPAWN_EGG.get());
        }
    }
}
