package com.greenmine.hearthling.client.gui;

import com.greenmine.hearthling.client.gui.ui.AstralCustomButton;
import com.greenmine.hearthling.client.gui.ui.AstralDraw;
import com.greenmine.hearthling.client.gui.ui.AstralTheme;
import com.greenmine.hearthling.registry.ModItems;
import com.greenmine.hearthling.settlement.ChronicleProgress;
import com.greenmine.hearthling.settlement.ChronicleProgress.Chapter;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Dark-Astral Chronicle reader displaying unlocked Hollow Eclipse lore chapters,
 * locked-chapter hints, and expedition counters.
 */
public final class ChronicleScreen extends Screen {
    private final PlayerSettlement settlement;
    private final Screen parentScreen;
    private Chapter selectedChapter;
    private double bodyScroll = 0.0;

    private int panelX, panelY, panelW, panelH;
    private int listX, listY, listW, listH, rowH;
    private int detailX, detailY, detailW, detailH;

    public ChronicleScreen(PlayerSettlement settlement, Screen parentScreen) {
        super(Component.translatable("screen.hearthling.chronicle.title"));
        this.settlement = settlement;
        this.parentScreen = parentScreen;
        Chapter latest = getChronicle().getLatestUnlocked();
        this.selectedChapter = latest != null ? latest : Chapter.CH1_AWAKENED_PROMISE;
    }

    private ChronicleProgress getChronicle() {
        return settlement != null ? settlement.getChronicle() : new ChronicleProgress();
    }

    @Override
    protected void init() {
        panelW = Math.max(364, Math.min(468, this.width - 24));
        panelH = Math.max(224, Math.min(278, this.height - 16));
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        listW = 142;
        listX = panelX + 10;
        listY = panelY + 32;
        listH = panelH - 56;
        rowH = Math.max(22, listH / Chapter.values().length);

        detailX = listX + listW + 8;
        detailY = listY;
        detailW = panelX + panelW - 10 - detailX;
        detailH = listH;

        if (parentScreen != null) {
            addRenderableWidget(new AstralCustomButton(
                    panelX + panelW - 44, panelY + 4, 18, 16,
                    Component.literal("<-"), AstralTheme.ACCENT_CYAN,
                    b -> Minecraft.getInstance().setScreen(parentScreen))
                    .withTooltip("Back (Esc)"));
        }

        addRenderableWidget(new AstralCustomButton(
                panelX + panelW - 24, panelY + 4, 18, 16,
                Component.literal("×"), AstralTheme.ACCENT_ROSE,
                b -> Minecraft.getInstance().setScreen(null))
                .withTooltip("Close"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (parentScreen != null) {
            Minecraft.getInstance().setScreen(parentScreen);
        } else {
            super.onClose();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0) {
            Chapter[] chapters = Chapter.values();
            for (int i = 0; i < chapters.length; i++) {
                int cy = listY + i * rowH;
                if (mouseX >= listX && mouseX <= listX + listW && mouseY >= cy && mouseY < cy + rowH - 2) {
                    if (selectedChapter != chapters[i]) {
                        selectedChapter = chapters[i];
                        bodyScroll = 0.0;
                    }
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= detailX && mouseX <= detailX + detailW && mouseY >= detailY && mouseY <= detailY + detailH) {
            int maxScroll = computeMaxBodyScroll();
            if (maxScroll > 0) {
                bodyScroll = Math.max(0.0, Math.min(maxScroll, bodyScroll - scrollY * 14.0));
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private int computeMaxBodyScroll() {
        ChronicleProgress chronicle = getChronicle();
        if (!chronicle.isUnlocked(selectedChapter)) {
            return 0;
        }
        int textAreaW = Math.max(40, detailW - 22);
        int viewH = Math.max(40, detailH - 34);
        List<FormattedCharSequence> lines = this.font.split(
                Component.translatable(selectedChapter.getBodyTranslationKey()), textAreaW);
        int contentH = lines.size() * 11;
        return Math.max(0, contentH - viewH);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Rendered explicitly before custom panel in render()
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, AstralTheme.BACKDROP_DIM);

        ChronicleProgress chronicle = getChronicle();
        int headerAccent = chronicle.isTotemAwakened() ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_AMETHYST;

        AstralDraw.drawPanel(g, panelX, panelY, panelW, panelH, headerAccent);
        AstralDraw.drawHeaderStrip(g, panelX, panelY, panelW, 24, headerAccent);

        // Header icon, title, progress pill, and status badge
        g.renderItem(new ItemStack(ModItems.RUNE_STONE.get()), panelX + 8, panelY + 4);
        String titleStr = this.title.getString();
        g.drawString(this.font, titleStr, panelX + 28, panelY + 8, AstralTheme.TEXT_PRIMARY, false);

        int badgeX = panelX + 28 + this.font.width(titleStr) + 8;
        int controlsLeft = panelX + panelW - (parentScreen != null ? 50 : 30);
        String countText = chronicle.getUnlockedCount() + "/" + chronicle.getTotalChapters();
        if (badgeX + this.font.width(countText) + 10 < controlsLeft) {
            AstralDraw.drawBadge(g, this.font, badgeX, panelY + 7, countText, AstralTheme.ACCENT_CYAN);
            badgeX += this.font.width(countText) + 14;
        }
        String statusText = chronicle.isTotemAwakened() ? "Inner Hearth" : "Hollow Eclipse";
        int statusColor = chronicle.isTotemAwakened() ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_AMETHYST;
        if (badgeX + this.font.width(statusText) + 10 < controlsLeft) {
            AstralDraw.drawBadge(g, this.font, badgeX, panelY + 7, statusText, statusColor);
        }

        // Left column: 7 chapter cards
        Chapter[] chapters = Chapter.values();
        for (int i = 0; i < chapters.length; i++) {
            Chapter ch = chapters[i];
            int cy = listY + i * rowH;
            int chH = rowH - 2;
            boolean unlocked = chronicle.isUnlocked(ch);
            boolean selected = ch == selectedChapter;
            boolean hovered = mouseX >= listX && mouseX <= listX + listW && mouseY >= cy && mouseY < cy + chH;
            int cardAccent = unlocked
                    ? (ch == Chapter.CH7_INNER_HEARTH ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_AMETHYST)
                    : AstralTheme.ACCENT_SLATE;

            AstralDraw.drawCard(g, listX, cy, listW, chH, selected, hovered, cardAccent);

            String numLabel = ch.getRomanNumeral() + ".";
            g.drawString(this.font, numLabel, listX + 7, cy + (chH - 8) / 2,
                    unlocked ? cardAccent : AstralTheme.TEXT_MUTED, false);

            String chTitle = unlocked
                    ? Component.translatable(ch.getTitleTranslationKey()).getString()
                    : "???";
            int textX = listX + 24;
            int maxTitleW = listW - 30;
            String clipped = this.font.plainSubstrByWidth(chTitle, maxTitleW);
            g.drawString(this.font, clipped, textX, cy + (chH - 8) / 2,
                    unlocked ? AstralTheme.TEXT_PRIMARY : AstralTheme.TEXT_MUTED, false);
        }

        // Right column: chapter reader well
        boolean selUnlocked = chronicle.isUnlocked(selectedChapter);
        int wellBorder = selUnlocked
                ? (selectedChapter == Chapter.CH7_INNER_HEARTH ? AstralTheme.ACCENT_EMERALD : AstralTheme.BORDER_PRIMARY)
                : AstralTheme.BORDER_SUBTLE;
        AstralDraw.drawWell(g, detailX, detailY, detailW, detailH, wellBorder);

        String chapterHeader = "Chapter " + selectedChapter.getRomanNumeral() + " — "
                + (selUnlocked
                ? Component.translatable(selectedChapter.getTitleTranslationKey()).getString()
                : "Locked");
        int headingColor = selUnlocked
                ? (selectedChapter == Chapter.CH7_INNER_HEARTH ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_ICE)
                : AstralTheme.TEXT_MUTED;
        g.drawString(this.font, this.font.plainSubstrByWidth(chapterHeader, detailW - 18),
                detailX + 9, detailY + 8, headingColor, false);
        g.fill(detailX + 8, detailY + 21, detailX + detailW - 8, detailY + 22, AstralTheme.DIVIDER);

        if (selUnlocked) {
            int textX = detailX + 9;
            int textY = detailY + 27;
            int textAreaW = Math.max(40, detailW - 22);
            int viewH = Math.max(40, detailH - 34);
            List<FormattedCharSequence> lines = this.font.split(
                    Component.translatable(selectedChapter.getBodyTranslationKey()), textAreaW);
            int contentH = lines.size() * 11;
            int maxScroll = Math.max(0, contentH - viewH);
            if (bodyScroll > maxScroll) {
                bodyScroll = maxScroll;
            }

            g.enableScissor(detailX + 4, textY, detailX + detailW - 10, detailY + detailH - 5);
            int drawY = textY - (int) Math.round(bodyScroll);
            for (FormattedCharSequence line : lines) {
                if (drawY + 10 >= textY && drawY <= detailY + detailH - 5) {
                    g.drawString(this.font, line, textX, drawY, AstralTheme.TEXT_PRIMARY, false);
                }
                drawY += 11;
            }
            g.disableScissor();

            if (contentH > viewH) {
                AstralDraw.drawScrollbar(g, detailX + detailW - 7, textY, viewH, contentH, viewH, bodyScroll);
            }
        } else {
            int centerX = detailX + detailW / 2;
            int lockY = detailY + detailH / 2 - 22;
            g.drawCenteredString(this.font, "Sealed Chronicle Page", centerX, lockY, AstralTheme.ACCENT_AMETHYST);
            List<FormattedCharSequence> hintLines = this.font.split(
                    Component.translatable(selectedChapter.getHintTranslationKey()), Math.max(60, detailW - 28));
            int hy = lockY + 16;
            for (FormattedCharSequence hintLine : hintLines) {
                g.drawCenteredString(this.font, hintLine, centerX, hy, AstralTheme.TEXT_SECONDARY);
                hy += 11;
            }
        }

        // Footer expedition counters
        int footerY = panelY + panelH - 16;
        g.fill(panelX + 10, footerY - 4, panelX + panelW - 10, footerY - 3, AstralTheme.DIVIDER);
        String counters = String.format(
                "Surges: %d   |   Sigils: %d/4   |   Rifts: %d   |   Boss: %d",
                chronicle.getShadowSurgesWitnessed(),
                chronicle.getEclipseSigilsCollected(),
                chronicle.getVoidCracksOpened(),
                chronicle.getVoidWeaversDefeated());
        g.drawString(this.font, this.font.plainSubstrByWidth(counters, panelW - 24),
                panelX + 12, footerY, AstralTheme.TEXT_MUTED, false);

        super.render(g, mouseX, mouseY, partialTick);
    }
}
