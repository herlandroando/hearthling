package com.greenmine.hearthling.client;

import com.greenmine.hearthling.network.C2SOpenRuneStonePacket;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Registers and handles Hearthling client keybindings.
 */
public final class HearthlingKeybinds {
    private static final String CATEGORY = "key.categories.hearthling";

    public static final KeyMapping PING_EARTHLING = new KeyMapping(
            "key.hearthling.ping_earthling",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(),
            CATEGORY
    );

    public static final KeyMapping OPEN_RUNE_STONE = new KeyMapping(
            "key.hearthling.open_rune_stone",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_G,
            CATEGORY
    );

    private HearthlingKeybinds() {}

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(PING_EARTHLING);
        event.register(OPEN_RUNE_STONE);
    }

    public static void handleClientTick(Minecraft mc) {
        if (mc.player == null) return;
        while (PING_EARTHLING.consumeClick()) {
            EarthlingPingManager.sendPingAll();
        }
        while (OPEN_RUNE_STONE.consumeClick()) {
            PacketDistributor.sendToServer(new C2SOpenRuneStonePacket());
        }
    }
}
