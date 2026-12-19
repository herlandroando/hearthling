package com.greenmine.hearthling.client.gui.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/**
 * Borderless EditBox wrapped with a Dark-Astral styled frame and validation ring.
 */
public final class AstralEditBox extends EditBox {
    private final int padTop;
    private final int frameHeight;
    private boolean valid = true;

    public AstralEditBox(Font font, int x, int y, int width, int height, Component message) {
        this(font, x, y, width, height, Math.max(2, (height - 8) / 2), message);
    }

    private AstralEditBox(Font font, int x, int y, int width, int height, int padTop, Component message) {
        super(font, x + 4, y + padTop, Math.max(8, width - 8), Math.max(8, height - padTop), message);
        this.padTop = padTop;
        this.frameHeight = height;
        this.setBordered(false);
        this.setTextColor(AstralTheme.TEXT_PRIMARY);
        this.setTextColorUneditable(AstralTheme.TEXT_MUTED);
    }

    public void setValid(boolean valid) {
        this.valid = valid;
    }

    public void setFrameBounds(int x, int width) {
        super.setX(x + 4);
        super.setWidth(Math.max(8, width - 8));
    }

    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!this.visible) return;
        int fx = this.getX() - 4;
        int fy = this.getY() - this.padTop;
        int fw = this.width + 8;
        AstralDraw.drawEditBoxFrame(g, fx, fy, fw, this.frameHeight, this.isFocused(), this.valid);
        super.renderWidget(g, mouseX, mouseY, partialTick);
    }
}
