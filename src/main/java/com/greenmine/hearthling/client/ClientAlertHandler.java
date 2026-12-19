package com.greenmine.hearthling.client;

import com.greenmine.hearthling.client.gui.AstralToastOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;

/**
 * Client-only handler for Earthling status alert notifications,
 * displaying sleek Dark-Astral HUD toasts with optional audio cue.
 */
public final class ClientAlertHandler {
    private ClientAlertHandler() {}

    public static void onAlert(String translationKey, boolean isError) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || translationKey.isBlank()) return;

        AstralToastOverlay.push(translationKey, isError);
        if (isError) {
            mc.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.75f, 0.7f);
        }
    }
}
