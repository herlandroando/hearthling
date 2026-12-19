package com.greenmine.hearthling.registry;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.inventory.EarthlingMenu;
import com.greenmine.hearthling.inventory.LinkedChestMenu;
import com.greenmine.hearthling.inventory.RemoteStorageMenu;
import com.greenmine.hearthling.inventory.UnifiedStorageMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, HearthlingMod.MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<EarthlingMenu>> EARTHLING_MENU = MENUS.register(
            "earthling_menu",
            () -> IMenuTypeExtension.create(EarthlingMenu::new)
    );

    public static final DeferredHolder<MenuType<?>, MenuType<LinkedChestMenu>> LINKED_CHEST_3 = MENUS.register(
            "linked_chest_3",
            () -> IMenuTypeExtension.create(LinkedChestMenu::createClient)
    );

    public static final DeferredHolder<MenuType<?>, MenuType<LinkedChestMenu>> LINKED_CHEST_6 = MENUS.register(
            "linked_chest_6",
            () -> IMenuTypeExtension.create(LinkedChestMenu::createClient)
    );

    public static final DeferredHolder<MenuType<?>, MenuType<RemoteStorageMenu>> REMOTE_STORAGE_MENU = MENUS.register(
            "remote_storage_menu",
            () -> IMenuTypeExtension.create(RemoteStorageMenu::createClient)
    );

    public static final DeferredHolder<MenuType<?>, MenuType<UnifiedStorageMenu>> UNIFIED_STORAGE_MENU = MENUS.register(
            "unified_storage_menu",
            () -> IMenuTypeExtension.create(UnifiedStorageMenu::createClient)
    );

    private ModMenus() {}
}
