package com.greenmine.hearthling.client.gui.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.function.Consumer;

/**
 * Dark-Astral styled button widget replacing vanilla textured Minecraft buttons
 * in Screen-based UIs (Totem & Rune Stone).
 */
public final class AstralCustomButton extends AbstractButton {
    private final Consumer<AstralCustomButton> onPress;
    private int accent;
    private boolean selected;
    private ItemStack icon = ItemStack.EMPTY;

    public AstralCustomButton(int x, int y, int w, int h, Component message, int accent, Consumer<AstralCustomButton> onPress) {
        super(x, y, w, h, message);
        this.accent = accent;
        this.onPress = onPress;
    }

    public AstralCustomButton withSelected(boolean selected) {
        this.selected = selected;
        return this;
    }

    public AstralCustomButton withIcon(ItemStack icon) {
        this.icon = icon != null ? icon : ItemStack.EMPTY;
        return this;
    }

    public AstralCustomButton withTooltip(String text) {
        if (text != null && !text.isBlank()) {
            this.setTooltip(Tooltip.create(Component.literal(text)));
        }
        return this;
    }

    public void setAccent(int accent) {
        this.accent = accent;
    }

    @Override
    public void onPress() {
        if (onPress != null) {
            onPress.accept(this);
        }
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        AstralDraw.drawButton(
                g,
                mc.font,
                this.getX(),
                this.getY(),
                this.width,
                this.height,
                this.getMessage().getString(),
                this.accent,
                this.active,
                this.selected,
                this.isHoveredOrFocused(),
                this.icon
        );
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
