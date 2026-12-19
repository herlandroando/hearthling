package com.greenmine.hearthling.client.gui;

import com.greenmine.hearthling.client.gui.ui.AstralCustomButton;
import com.greenmine.hearthling.client.gui.ui.AstralDraw;
import com.greenmine.hearthling.client.gui.ui.AstralEditBox;
import com.greenmine.hearthling.client.gui.ui.AstralTheme;
import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.network.C2STotemActionPacket;
import com.greenmine.hearthling.registry.ModItems;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.HpUpgradeTier;
import com.greenmine.hearthling.settlement.InfusionTrack;
import com.greenmine.hearthling.settlement.NightRaidPlanner;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.TotemRitualService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Modern Dark-Astral Hearthling Totem UI with 3 tabs:
 * 1. Summon (Ritual ingredient cards + mandatory Name with Enter-to-submit)
 * 2. Roster & Respawn (Status cards, HP bars, Deploy & 1-Amethyst Respawn)
 * 3. Infuse HP (5-node Tier Progression Track: 30 -> 40 -> 50 -> 65 -> 80 HP)
 */
public final class HearthlingTotemScreen extends Screen {
    private enum Tab { SUMMON, ROSTER, INFUSE }
    private record PendingActivationAction(C2STotemActionPacket.Action action, UUID earthlingId, String name) {}

    private static final int MODAL_W = 304;
    private static final int MODAL_H = 148;

    private final BlockPos totemPos;
    private PlayerSettlement settlement;
    private String feedbackMessage;
    private Tab activeTab = Tab.SUMMON;
    private InfusionTrack activeTrack = InfusionTrack.VITALITY;
    private AstralEditBox nameBox;
    private AstralEditBox renameBox;
    private boolean renaming = false;
    private PendingActivationAction pendingActivation;
    private UUID selectedEarthlingId;
    private int rosterPage = 0;

    private int panelX, panelY;
    private int panelW = 360;
    private int panelH = 228;

    public HearthlingTotemScreen(BlockPos totemPos, CompoundTag settlementNbt, String feedbackMessage) {
        super(Component.translatable("screen.hearthling.totem.title"));
        this.totemPos = totemPos;
        this.settlement = PlayerSettlement.fromNbt(settlementNbt);
        this.feedbackMessage = feedbackMessage != null ? feedbackMessage : "";
    }

    public void refreshSnapshot(CompoundTag settlementNbt, String feedbackMessage) {
        this.settlement = PlayerSettlement.fromNbt(settlementNbt);
        this.feedbackMessage = feedbackMessage != null ? feedbackMessage : "";
        rebuildWidgets();
    }

    public void openInfuseTabForTest() {
        this.activeTab = Tab.INFUSE;
        this.renaming = false;
        this.rebuildWidgets();
    }

    public void openActivationWarningForTest(String sampleName) {
        this.activeTab = Tab.SUMMON;
        this.renaming = false;
        this.pendingActivation = null;
        this.rebuildWidgets();
        if (this.nameBox != null) {
            this.nameBox.setValue(sampleName != null ? sampleName : "Aria");
        }
        submitSummon();
    }

    public void confirmActivationForTest() {
        confirmPendingActivation();
    }

    public boolean isActivationWarningModalOpen() {
        return pendingActivation != null;
    }

    @Override
    protected void init() {
        panelW = Math.max(336, Math.min(428, this.width - 24));
        panelH = Math.max(216, Math.min(268, this.height - 16));
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        if (pendingActivation != null) {
            int modalX = (this.width - MODAL_W) / 2;
            int modalY = (this.height - MODAL_H) / 2;
            int btnGap = 10;
            int btnW = (MODAL_W - 28 - btnGap) / 2;
            int btnY = modalY + MODAL_H - 28;
            addRenderableWidget(new AstralCustomButton(
                    modalX + 14, btnY, btnW, 18,
                    Component.translatable("gui.hearthling.totem.activate_warning_cancel"), AstralTheme.ACCENT_SLATE,
                    b -> { pendingActivation = null; rebuildWidgets(); }));
            addRenderableWidget(new AstralCustomButton(
                    modalX + 14 + btnW + btnGap, btnY, btnW, 18,
                    Component.translatable("gui.hearthling.totem.activate_warning_confirm"), AstralTheme.ACCENT_ROSE,
                    b -> confirmPendingActivation())
                    .withSelected(true)
                    .withIcon(new ItemStack(ModItems.RUNE_STONE.get())));
            return;
        }

        // Chronicle & Close buttons in top-right header
        addRenderableWidget(new AstralCustomButton(
                panelX + panelW - 92, panelY + 4, 64, 16,
                Component.literal("Chronicle"), AstralTheme.ACCENT_AMETHYST,
                b -> Minecraft.getInstance().setScreen(new ChronicleScreen(this.settlement, this)))
                .withTooltip("Read Hearthling Chronicle ("
                        + settlement.getChronicle().getUnlockedCount() + "/"
                        + settlement.getChronicle().getTotalChapters() + ")"));

        addRenderableWidget(new AstralCustomButton(
                panelX + panelW - 24, panelY + 4, 18, 16,
                Component.literal("×"), AstralTheme.ACCENT_ROSE, b -> onClose())
                .withTooltip("Close (Esc)"));

        // Segmented tabs
        int tabGap = 6;
        int tabW = (panelW - 24 - tabGap * 2) / 3;
        int tabY = panelY + 29;
        long fallenCount = settlement.getEarthlings().stream()
                .filter(r -> r.getStatus() == EarthlingRecord.Status.FALLEN)
                .count();
        String rosterLabel = fallenCount > 0 ? "Roster (" + fallenCount + " Fallen)" : "Roster & Respawn";

        addRenderableWidget(new AstralCustomButton(
                panelX + 12, tabY, tabW, 18,
                Component.literal("Summon"), AstralTheme.ACCENT_AMETHYST,
                b -> { activeTab = Tab.SUMMON; renaming = false; rebuildWidgets(); })
                .withSelected(activeTab == Tab.SUMMON)
                .withIcon(new ItemStack(ModItems.HEARTHLING_TOTEM.get())));

        addRenderableWidget(new AstralCustomButton(
                panelX + 12 + tabW + tabGap, tabY, tabW, 18,
                Component.literal(rosterLabel), fallenCount > 0 ? AstralTheme.ACCENT_ROSE : AstralTheme.ACCENT_CYAN,
                b -> { activeTab = Tab.ROSTER; rebuildWidgets(); })
                .withSelected(activeTab == Tab.ROSTER));

        addRenderableWidget(new AstralCustomButton(
                panelX + 12 + (tabW + tabGap) * 2, tabY, tabW, 18,
                Component.literal("Infuse"), AstralTheme.ACCENT_EMERALD,
                b -> { activeTab = Tab.INFUSE; renaming = false; rebuildWidgets(); })
                .withSelected(activeTab == Tab.INFUSE)
                .withIcon(new ItemStack(Items.AMETHYST_SHARD)));

        List<EarthlingRecord> roster = new ArrayList<>(settlement.getEarthlings());
        if (selectedEarthlingId == null && !roster.isEmpty()) {
            selectedEarthlingId = roster.get(0).getEarthlingId();
        }

        if (activeTab == Tab.SUMMON) {
            int btnW = 94;
            int boxW = panelW - 24 - btnW - 8;
            String prevName = nameBox != null ? nameBox.getValue() : "";
            nameBox = new AstralEditBox(this.font, panelX + 12, panelY + 67, boxW, 18, Component.literal("Name"));
            nameBox.setMaxLength(24);
            nameBox.setHint(Component.literal("Enter Earthling Name (Required)..."));
            nameBox.setValue(prevName);
            addRenderableWidget(nameBox);

            addRenderableWidget(new AstralCustomButton(
                    panelX + 12 + boxW + 8, panelY + 67, btnW, 18,
                    Component.literal("Summon"), AstralTheme.ACCENT_AMETHYST,
                    b -> submitSummon())
                    .withSelected(true)
                    .withIcon(new ItemStack(Items.AMETHYST_SHARD))
                    .withTooltip("Consume ritual materials and summon a named Earthling (Enter)"));
        } else if (activeTab == Tab.ROSTER) {
            int barY = panelY + 51;
            int barW = panelW - 24;
            if (renaming && selectedEarthlingId != null) {
                int rBoxW = barW - 76;
                String prevRename = renameBox != null ? renameBox.getValue() : "";
                renameBox = new AstralEditBox(this.font, panelX + 12, barY, rBoxW, 16, Component.literal("Rename"));
                renameBox.setMaxLength(24);
                renameBox.setHint(Component.literal("New name..."));
                renameBox.setValue(prevRename);
                addRenderableWidget(renameBox);
                this.setFocused(renameBox);
                renameBox.setFocused(true);

                addRenderableWidget(new AstralCustomButton(
                        panelX + 12 + rBoxW + 3, barY, 44, 16,
                        Component.literal("Save"), AstralTheme.ACCENT_EMERALD,
                        b -> submitRename())
                        .withSelected(true));
                addRenderableWidget(new AstralCustomButton(
                        panelX + 12 + rBoxW + 50, barY, 26, 16,
                        Component.literal("×"), AstralTheme.ACCENT_ROSE,
                        b -> { renaming = false; rebuildWidgets(); }));
            } else {
                int gap = 4;
                int bW = (barW - gap * 3) / 4;
                addRenderableWidget(new AstralCustomButton(
                        panelX + 12, barY, bW, 16,
                        Component.literal("Deploy All"), AstralTheme.ACCENT_CYAN,
                        b -> dispatchEarthlingSpawnAction(C2STotemActionPacket.Action.DEPLOY_ALL, null, ""))
                        .withTooltip("Deploy all Stored Earthlings at the Totem"));
                addRenderableWidget(new AstralCustomButton(
                        panelX + 12 + (bW + gap), barY, bW, 16,
                        Component.literal("Recall All"), AstralTheme.ACCENT_ICE,
                        b -> PacketDistributor.sendToServer(
                                new C2STotemActionPacket(totemPos, C2STotemActionPacket.Action.RECALL_ALL, null, "")))
                        .withTooltip("Recall all Active Earthlings safely into the Totem"));
                addRenderableWidget(new AstralCustomButton(
                        panelX + 12 + (bW + gap) * 2, barY, bW, 16,
                        Component.literal("Respawn All"), fallenCount > 0 ? AstralTheme.ACCENT_ROSE : AstralTheme.ACCENT_SLATE,
                        b -> dispatchEarthlingSpawnAction(C2STotemActionPacket.Action.RESPAWN_ALL, null, ""))
                        .withTooltip("Respawn all Fallen Earthlings (1 Amethyst Shard each)"));
                addRenderableWidget(new AstralCustomButton(
                        panelX + 12 + (bW + gap) * 3, barY, barW - (bW + gap) * 3, 16,
                        Component.literal("Rename"), AstralTheme.ACCENT_AMETHYST,
                        b -> {
                            EarthlingRecord sel = selectedEarthlingId != null ? settlement.getEarthling(selectedEarthlingId) : null;
                            if (sel != null) {
                                renaming = true;
                                if (renameBox == null) {
                                    renameBox = new AstralEditBox(this.font, panelX + 12, barY, barW - 76, 16, Component.literal("Rename"));
                                }
                                renameBox.setValue(sel.getName());
                                rebuildWidgets();
                            }
                        })
                        .withTooltip("Rename selected Earthling (click a row first)"));
            }

            int rowH = 24;
            int pageSize = Math.max(3, (panelH - 108) / rowH);
            int maxPage = Math.max(0, (roster.size() - 1) / pageSize);
            rosterPage = Math.max(0, Math.min(rosterPage, maxPage));
            int start = rosterPage * pageSize;
            int rowY = panelY + 71;
            for (int i = start; i < Math.min(roster.size(), start + pageSize); i++) {
                EarthlingRecord rec = roster.get(i);
                final UUID id = rec.getEarthlingId();
                if (rec.getStatus() == EarthlingRecord.Status.FALLEN) {
                    addRenderableWidget(new AstralCustomButton(
                            panelX + panelW - 116, rowY + 2, 102, 18,
                            Component.literal("Respawn (1 Shard)"), AstralTheme.ACCENT_ROSE,
                            b -> dispatchEarthlingSpawnAction(C2STotemActionPacket.Action.RESPAWN, id, ""))
                            .withIcon(new ItemStack(Items.AMETHYST_SHARD))
                            .withTooltip("Offer 1 Amethyst Shard to revive " + rec.getName()));
                } else if (rec.getStatus() == EarthlingRecord.Status.STORED) {
                    addRenderableWidget(new AstralCustomButton(
                            panelX + panelW - 86, rowY + 2, 72, 18,
                            Component.literal("Deploy"), AstralTheme.ACCENT_CYAN,
                            b -> dispatchEarthlingSpawnAction(C2STotemActionPacket.Action.DEPLOY, id, ""))
                            .withTooltip("Deploy " + rec.getName() + " at the Totem"));
                } else if (rec.getStatus() == EarthlingRecord.Status.ACTIVE) {
                    addRenderableWidget(new AstralCustomButton(
                            panelX + panelW - 56, rowY + 2, 42, 18,
                            Component.literal("Inv"), AstralTheme.ACCENT_EMERALD,
                            b -> PacketDistributor.sendToServer(
                                    new C2STotemActionPacket(totemPos, C2STotemActionPacket.Action.OPEN_INV, id, "")))
                            .withTooltip("Open " + rec.getName() + "'s inventory & task settings"));
                }
                rowY += rowH;
            }
            if (roster.size() > pageSize) {
                addPaginationButtons(maxPage);
            }
        } else if (activeTab == Tab.INFUSE) {
            int listW = Math.max(114, Math.min(144, (panelW - 32) * 36 / 100));
            int rowH = 22;
            int pageSize = Math.max(4, (panelH - 96) / rowH);
            int maxPage = Math.max(0, (roster.size() - 1) / pageSize);
            rosterPage = Math.max(0, Math.min(rosterPage, maxPage));
            int start = rosterPage * pageSize;
            int rowY = panelY + 55;
            for (int i = start; i < Math.min(roster.size(), start + pageSize); i++) {
                EarthlingRecord rec = roster.get(i);
                final UUID id = rec.getEarthlingId();
                boolean isSel = id.equals(selectedEarthlingId);
                addRenderableWidget(new AstralCustomButton(
                        panelX + 12, rowY, listW, 19,
                        Component.literal(rec.getName() + " · T" + rec.getTierForTrack(activeTrack)),
                        isSel ? AstralTheme.ACCENT_AMETHYST : AstralTheme.ACCENT_CYAN,
                        b -> { selectedEarthlingId = id; rebuildWidgets(); })
                        .withSelected(isSel));
                rowY += rowH;
            }
            if (roster.size() > pageSize) {
                addPaginationButtons(maxPage);
            }

            int detailX = panelX + 20 + listW;
            int detailW = panelX + panelW - 12 - detailX;
            int trackGap = 3;
            int trackW = (detailW - 12 - trackGap * 2) / 3;
            InfusionTrack[] tracks = InfusionTrack.values();
            for (int t = 0; t < tracks.length; t++) {
                InfusionTrack tr = tracks[t];
                int tCol = switch (tr) {
                    case VITALITY -> AstralTheme.ACCENT_EMERALD;
                    case HASTE -> AstralTheme.ACCENT_AMBER;
                    case AEGIS -> AstralTheme.ACCENT_CYAN;
                };
                addRenderableWidget(new AstralCustomButton(
                        detailX + 6 + t * (trackW + trackGap), panelY + 58, trackW, 15,
                        Component.literal(tr.getLabel()), tCol,
                        b -> { activeTrack = tr; rebuildWidgets(); })
                        .withSelected(activeTrack == tr)
                        .withTooltip(tr.getSubtitle()));
            }

            if (selectedEarthlingId != null) {
                EarthlingRecord sel = settlement.getEarthling(selectedEarthlingId);
                if (sel != null) {
                    InfusionTrack.TierSpec nextSpec = InfusionTrack.getNextSpec(
                            activeTrack, sel.getTierForTrack(activeTrack), settlement.isTotemAwakened());
                    if (nextSpec != null) {
                        C2STotemActionPacket.Action infuseAction = switch (activeTrack) {
                            case VITALITY -> C2STotemActionPacket.Action.INFUSE_HP;
                            case HASTE -> C2STotemActionPacket.Action.INFUSE_HASTE;
                            case AEGIS -> C2STotemActionPacket.Action.INFUSE_AEGIS;
                        };
                        addRenderableWidget(new AstralCustomButton(
                                detailX + 6, panelY + panelH - 50, detailW - 12, 18,
                                Component.literal("Infuse " + activeTrack.getLabel()), AstralTheme.ACCENT_EMERALD,
                                b -> PacketDistributor.sendToServer(
                                        new C2STotemActionPacket(totemPos, infuseAction, selectedEarthlingId, "")))
                                .withSelected(true)
                                .withIcon(new ItemStack(Items.AMETHYST_SHARD))
                                .withTooltip("Permanently upgrade " + sel.getName() + "'s " + activeTrack.getSubtitle()));
                    }
                }
            }

            if (!settlement.isTotemAwakened()) {
                addRenderableWidget(new AstralCustomButton(
                        detailX + 6, panelY + panelH - 25, detailW - 12, 16,
                        Component.literal("Awaken Totem (Hearth Core)"), AstralTheme.ACCENT_AMBER,
                        b -> PacketDistributor.sendToServer(
                                new C2STotemActionPacket(totemPos, C2STotemActionPacket.Action.AWAKEN_TOTEM, null, "")))
                        .withSelected(true)
                        .withIcon(new ItemStack(ModItems.HEARTH_CORE.get()))
                        .withTooltip("Offer 1 Hearth Core to unlock Inner Hearth, Eternal Torches & Tier 5"));
            }
        }
    }

    private void addPaginationButtons(int maxPage) {
        int fy = panelY + panelH - 25;
        addRenderableWidget(new AstralCustomButton(
                panelX + 12, fy, 20, 16, Component.literal("<"), AstralTheme.ACCENT_CYAN,
                b -> { if (rosterPage > 0) { rosterPage--; rebuildWidgets(); } }));
        addRenderableWidget(new AstralCustomButton(
                panelX + 68, fy, 20, 16, Component.literal(">"), AstralTheme.ACCENT_CYAN,
                b -> { if (rosterPage < maxPage) { rosterPage++; rebuildWidgets(); } }));
    }

    private boolean hasRuneStoneOrCreative() {
        var player = Minecraft.getInstance().player;
        if (player == null) return false;
        if (player.isCreative()) return true;
        return TotemRitualService.hasRuneStone(player.getInventory());
    }

    private void dispatchEarthlingSpawnAction(C2STotemActionPacket.Action action, UUID earthlingId, String name) {
        if (settlement.isDarkThreatActivated()) {
            PacketDistributor.sendToServer(new C2STotemActionPacket(totemPos, action, earthlingId, name, false));
            if (action == C2STotemActionPacket.Action.SUMMON && nameBox != null) {
                nameBox.setValue("");
                nameBox.setValid(true);
            }
            return;
        }
        if (!hasRuneStoneOrCreative()) {
            feedbackMessage = Component.translatable("msg.hearthling.need_rune_stone_activation").getString();
            return;
        }
        pendingActivation = new PendingActivationAction(action, earthlingId, name);
        rebuildWidgets();
    }

    private void confirmPendingActivation() {
        if (pendingActivation == null) return;
        PendingActivationAction pending = pendingActivation;
        pendingActivation = null;
        PacketDistributor.sendToServer(
                new C2STotemActionPacket(totemPos, pending.action(), pending.earthlingId(), pending.name(), true));
        if (pending.action() == C2STotemActionPacket.Action.SUMMON && nameBox != null) {
            nameBox.setValue("");
            nameBox.setValid(true);
        }
        rebuildWidgets();
    }

    private void submitSummon() {
        if (nameBox == null) return;
        String n = nameBox.getValue().trim();
        if (!n.isEmpty()) {
            nameBox.setValid(true);
            dispatchEarthlingSpawnAction(C2STotemActionPacket.Action.SUMMON, null, n);
        } else {
            nameBox.setValid(false);
            feedbackMessage = "Please enter a name for your new Earthling!";
        }
    }

    private void submitRename() {
        if (renameBox == null || selectedEarthlingId == null) return;
        String n = renameBox.getValue().trim();
        if (!n.isEmpty()) {
            PacketDistributor.sendToServer(
                    new C2STotemActionPacket(totemPos, C2STotemActionPacket.Action.RENAME, selectedEarthlingId, n));
            renaming = false;
            renameBox.setValid(true);
            rebuildWidgets();
        } else {
            renameBox.setValid(false);
            feedbackMessage = "Please enter a valid name!";
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (pendingActivation != null) {
            return true;
        }
        if (activeTab == Tab.ROSTER && button == 0) {
            List<EarthlingRecord> list = new ArrayList<>(settlement.getEarthlings());
            int rowH = 24;
            int pageSize = Math.max(3, (panelH - 108) / rowH);
            int start = rosterPage * pageSize;
            int rowY = panelY + 71;
            for (int i = start; i < Math.min(list.size(), start + pageSize); i++) {
                if (mouseX >= panelX + 12 && mouseX <= panelX + panelW - 12 && mouseY >= rowY && mouseY < rowY + 22) {
                    selectedEarthlingId = list.get(i).getEarthlingId();
                    rebuildWidgets();
                    return true;
                }
                rowY += rowH;
            }
        }
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (pendingActivation != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                pendingActivation = null;
                rebuildWidgets();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                confirmPendingActivation();
                return true;
            }
            return true;
        }
        if (activeTab == Tab.SUMMON && nameBox != null && nameBox.isFocused()
                && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            submitSummon();
            return true;
        }
        if (activeTab == Tab.ROSTER && renaming && renameBox != null && renameBox.isFocused()
                && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            submitRename();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Rendered explicitly before custom panel in render()
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, AstralTheme.BACKDROP_DIM);

        AstralDraw.drawPanel(g, panelX, panelY, panelW, panelH, AstralTheme.ACCENT_AMETHYST);
        AstralDraw.drawHeaderStrip(g, panelX, panelY, panelW, 24, AstralTheme.ACCENT_AMETHYST);

        // Header icon, title, and settlement badges
        g.renderItem(new ItemStack(ModItems.HEARTHLING_TOTEM.get()), panelX + 8, panelY + 4);
        g.drawString(this.font, "Hearthling Totem", panelX + 28, panelY + 8, AstralTheme.TEXT_PRIMARY, false);
        int badgeX = panelX + 28 + this.font.width("Hearthling Totem") + 8;
        int badgeLimitX = panelX + panelW - 96;
        String auraBadge = "64m Aura";
        if (badgeX + this.font.width(auraBadge) + 8 < badgeLimitX) {
            AstralDraw.drawBadge(g, this.font, badgeX, panelY + 7, auraBadge, AstralTheme.ACCENT_AMETHYST);
            badgeX += this.font.width(auraBadge) + 12;
        }
        String ownedBadge = settlement.countOwnedEarthlings() + " Owned";
        if (badgeX + this.font.width(ownedBadge) + 8 < badgeLimitX) {
            AstralDraw.drawBadge(g, this.font, badgeX, panelY + 7, ownedBadge, AstralTheme.ACCENT_CYAN);
            badgeX += this.font.width(ownedBadge) + 12;
        }
        int raidCap = NightRaidPlanner.computeMaxAllowedRaidLevel(
                settlement.getChronicle(), EarthlingServerConfig.getNightUmbralRaidMaxLevel());
        int shownLevel = Math.min(settlement.getRaidLevel(), raidCap);
        String raidBadge = "Raid Lv." + shownLevel + "/" + raidCap;
        int raidColor = settlement.hasActiveRaid()
                ? AstralTheme.ACCENT_ROSE
                : (settlement.isTotemAwakened() && !EarthlingServerConfig.isNightUmbralRaidsAfterAwakening())
                        ? AstralTheme.ACCENT_EMERALD
                        : (settlement.isDarkThreatActivated() ? AstralTheme.ACCENT_AMBER : AstralTheme.TEXT_MUTED);
        if (badgeX + this.font.width(raidBadge) + 8 < badgeLimitX) {
            AstralDraw.drawBadge(g, this.font, badgeX, panelY + 7, raidBadge, raidColor);
        }

        Inventory inv = Minecraft.getInstance().player != null ? Minecraft.getInstance().player.getInventory() : null;

        if (activeTab == Tab.SUMMON) {
            g.drawString(this.font, "Name Your New Earthling", panelX + 12, panelY + 55, AstralTheme.TEXT_SECONDARY, false);
            g.drawString(this.font, "Summoning Ritual Cost", panelX + 12, panelY + 95, AstralTheme.ACCENT_AMBER, false);
            if (!settlement.isDarkThreatActivated()) {
                boolean hasRune = hasRuneStoneOrCreative();
                String runeBadge = hasRune ? "Rune Stone ✓" : "Need Rune Stone !";
                int badgeCol = hasRune ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_ROSE;
                int badgeW = this.font.width(runeBadge) + 8;
                AstralDraw.drawBadge(g, this.font, panelX + panelW - 12 - badgeW, panelY + 93, runeBadge, badgeCol);
            }

            int cardGap = 8;
            int cardW = (panelW - 24 - cardGap) / 2;
            int cardH = 34;
            int gx = panelX + 12;
            int gy = panelY + 108;
            drawTagIngredientCard(g, inv, ModItems.EARTHLING_MOSS_TAG, Items.OAK_SAPLING,
                    TotemRitualService.SUMMON_MOSS_COUNT, "Sapling / Moss", gx, gy, cardW, cardH);
            drawIngredientCard(g, inv, Items.COPPER_INGOT, TotemRitualService.SUMMON_COPPER_COUNT, "Copper Ingot", gx + cardW + cardGap, gy, cardW, cardH);
            drawIngredientCard(g, inv, Items.IRON_INGOT, TotemRitualService.SUMMON_IRON_COUNT, "Iron Ingot", gx, gy + cardH + 6, cardW, cardH);
            drawIngredientCard(g, inv, Items.AMETHYST_SHARD, TotemRitualService.SUMMON_AMETHYST_COUNT, "Amethyst Shard", gx + cardW + cardGap, gy + cardH + 6, cardW, cardH);
        } else if (activeTab == Tab.ROSTER) {
            List<EarthlingRecord> list = new ArrayList<>(settlement.getEarthlings());
            int rowH = 24;
            int pageSize = Math.max(3, (panelH - 108) / rowH);
            int maxPage = Math.max(0, (list.size() - 1) / pageSize);
            int start = rosterPage * pageSize;
            int rowY = panelY + 71;

            if (list.isEmpty()) {
                AstralDraw.drawWell(g, panelX + 12, panelY + 74, panelW - 24, 54, AstralTheme.BORDER_SUBTLE);
                g.drawCenteredString(this.font, "No Earthlings summoned yet", panelX + panelW / 2, panelY + 90, AstralTheme.TEXT_SECONDARY);
                g.drawCenteredString(this.font, "Use the Summon tab to call your first companion!", panelX + panelW / 2, panelY + 104, AstralTheme.TEXT_MUTED);
            } else {
                for (int i = start; i < Math.min(list.size(), start + pageSize); i++) {
                    EarthlingRecord rec = list.get(i);
                    boolean isSel = rec.getEarthlingId().equals(selectedEarthlingId);
                    int statusColor = switch (rec.getStatus()) {
                        case ACTIVE -> AstralTheme.ACCENT_EMERALD;
                        case STORED -> AstralTheme.ACCENT_ICE;
                        case FALLEN -> AstralTheme.ACCENT_ROSE;
                    };
                    AstralDraw.drawCard(g, panelX + 12, rowY, panelW - 24, 22, isSel, false, isSel ? AstralTheme.ACCENT_AMETHYST : statusColor);
                    AstralDraw.drawBadge(g, this.font, panelX + 16, rowY + 5, rec.getStatus().name(), statusColor);
                    int nameX = panelX + 16 + this.font.width(rec.getStatus().name()) + 14;
                    g.drawString(this.font, this.font.plainSubstrByWidth(rec.getName(), 92), nameX, rowY + 7, AstralTheme.TEXT_PRIMARY, false);

                    String statTxt = Math.round(rec.getLastHp()) + "/" + (int) rec.getMaxHealth() + " HP · T"
                            + rec.getHpTier() + "/" + rec.getHasteTier() + "/" + rec.getAegisTier();
                    int statX = rec.getStatus() == EarthlingRecord.Status.ACTIVE ? panelX + panelW - 146 : panelX + panelW - 208;
                    if (statX > nameX + 16) {
                        g.drawString(this.font, statTxt, statX, rowY + 7, AstralTheme.TEXT_SECONDARY, false);
                    }
                    rowY += rowH;
                }
                if (list.size() > pageSize) {
                    g.drawCenteredString(this.font, (rosterPage + 1) + "/" + (maxPage + 1),
                            panelX + 50, panelY + panelH - 21, AstralTheme.TEXT_SECONDARY);
                }
            }
        } else if (activeTab == Tab.INFUSE) {
            int listW = Math.max(114, Math.min(144, (panelW - 32) * 36 / 100));
            int detailX = panelX + 20 + listW;
            int detailW = panelX + panelW - 12 - detailX;
            AstralDraw.drawWell(g, detailX, panelY + 55, detailW, panelH - 84, AstralTheme.BORDER_SUBTLE);

            EarthlingRecord sel = selectedEarthlingId != null ? settlement.getEarthling(selectedEarthlingId) : null;
            if (sel == null) {
                g.drawCenteredString(this.font, "Summon an Earthling first", detailX + detailW / 2, panelY + 102, AstralTheme.TEXT_SECONDARY);
            } else {
                int curTier = sel.getTierForTrack(activeTrack);
                InfusionTrack.TierSpec cur = InfusionTrack.getSpec(activeTrack, curTier);
                InfusionTrack.TierSpec next = InfusionTrack.getNextSpec(
                        activeTrack, curTier, settlement.isTotemAwakened());

                g.drawString(this.font, this.font.plainSubstrByWidth(sel.getName(), detailW - 76), detailX + 8, panelY + 78, AstralTheme.TEXT_PRIMARY, false);
                String badgeText = switch (activeTrack) {
                    case VITALITY -> (int) cur.primaryValue() + " HP";
                    case HASTE -> String.format("%.2fx", cur.primaryValue());
                    case AEGIS -> (int) cur.primaryValue() + " Armor";
                };
                AstralDraw.drawBadge(g, this.font, detailX + detailW - 56, panelY + 76, badgeText, AstralTheme.ACCENT_EMERALD);

                // 5-node progression track for active track
                drawInfusionTrack(g, detailX + 10, panelY + 90, detailW - 20, activeTrack, curTier);

                if (next == null) {
                    AstralDraw.drawCard(g, detailX + 8, panelY + 120, detailW - 16, 36, true, false, AstralTheme.ACCENT_AMBER);
                    g.drawCenteredString(this.font, "MAX " + activeTrack.getLabel().toUpperCase() + " TIER!", detailX + detailW / 2, panelY + 134, AstralTheme.ACCENT_AMBER);
                } else {
                    g.drawString(this.font, this.font.plainSubstrByWidth("Next: " + next.displayName(), detailW - 16),
                            detailX + 8, panelY + 114, AstralTheme.ACCENT_AMETHYST, false);
                    int cW = (detailW - 22) / 2;
                    ResourceLocation catRl = ResourceLocation.tryParse(next.catalystItemId());
                    Item cat = (catRl != null && BuiltInRegistries.ITEM.containsKey(catRl)) ? BuiltInRegistries.ITEM.get(catRl) : null;
                    if (cat != null) {
                        drawIngredientCard(g, inv, cat, next.catalystCount(), cat.getDescription().getString(),
                                detailX + 8, panelY + 125, cW, 32);
                    }
                    drawIngredientCard(g, inv, Items.AMETHYST_SHARD, next.amethystCount(), "Amethyst",
                            detailX + 14 + cW, panelY + 125, cW, 32);
                    g.drawString(this.font, "Persists permanently across death", detailX + 8, panelY + panelH - 61, AstralTheme.TEXT_MUTED, false);
                }
            }

            List<EarthlingRecord> list = new ArrayList<>(settlement.getEarthlings());
            int rowH = 22;
            int pageSize = Math.max(4, (panelH - 96) / rowH);
            if (list.size() > pageSize) {
                int maxPage = Math.max(0, (list.size() - 1) / pageSize);
                g.drawCenteredString(this.font, (rosterPage + 1) + "/" + (maxPage + 1),
                        panelX + 50, panelY + panelH - 21, AstralTheme.TEXT_SECONDARY);
            }
        }

        // Dedicated non-overlapping feedback banner
        if (!feedbackMessage.isEmpty()) {
            String lowerFb = feedbackMessage.toLowerCase();
            boolean isErr = lowerFb.contains("missing")
                    || lowerFb.contains("need")
                    || lowerFb.contains("enter")
                    || lowerFb.contains("rune stone")
                    || lowerFb.contains("confirm");
            int fbCol = isErr ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_EMERALD;
            boolean hasPaging = activeTab != Tab.SUMMON && settlement.getEarthlings().size() > Math.max(3, (panelH - 108) / (activeTab == Tab.ROSTER ? 24 : 22));
            int fbX = hasPaging ? (panelX + 94) : (panelX + 12);
            int fbW = hasPaging ? (panelW - 106) : (panelW - 24);
            int fbY = panelY + panelH - 25;
            AstralDraw.drawCard(g, fbX, fbY, fbW, 16, true, false, fbCol);
            g.drawString(this.font, this.font.plainSubstrByWidth(feedbackMessage, fbW - 12),
                    fbX + 6, fbY + 4, fbCol, false);
        }

        if (pendingActivation != null) {
            g.flush();
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 400.0F);
            renderActivationWarningModal(g);
            super.render(g, mouseX, mouseY, partialTick);
            g.pose().popPose();
            return;
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void renderActivationWarningModal(GuiGraphics g) {
        g.fill(0, 0, this.width, this.height, 0xB804070E);
        int modalX = (this.width - MODAL_W) / 2;
        int modalY = (this.height - MODAL_H) / 2;

        AstralDraw.drawPanel(g, modalX, modalY, MODAL_W, MODAL_H, AstralTheme.ACCENT_ROSE);
        AstralDraw.drawHeaderStrip(g, modalX, modalY, MODAL_W, 24, AstralTheme.ACCENT_ROSE);

        g.renderItem(new ItemStack(ModItems.RUNE_STONE.get()), modalX + 8, modalY + 4);
        g.drawString(this.font, Component.translatable("gui.hearthling.totem.activate_warning_title"),
                modalX + 28, modalY + 8, AstralTheme.ACCENT_AMBER, false);

        AstralDraw.drawWell(g, modalX + 12, modalY + 30, MODAL_W - 24, MODAL_H - 64, AstralTheme.BORDER_SUBTLE);
        Component body = Component.translatable("gui.hearthling.totem.activate_warning_body");
        List<FormattedCharSequence> lines = this.font.split(body, MODAL_W - 38);
        int textY = modalY + 37;
        for (int i = 0; i < Math.min(lines.size(), 5); i++) {
            g.drawString(this.font, lines.get(i), modalX + 19, textY, AstralTheme.TEXT_PRIMARY, false);
            textY += 11;
        }

        boolean hasRune = Minecraft.getInstance().player != null
                && TotemRitualService.hasRuneStone(Minecraft.getInstance().player.getInventory());
        String note = hasRune ? "Rune Stone ready (not consumed)" : "Creative Mode activation";
        AstralDraw.drawBadge(g, this.font, modalX + 19, modalY + MODAL_H - 50, note, AstralTheme.ACCENT_EMERALD);
    }

    private void drawInfusionTrack(GuiGraphics g, int x, int y, int w, InfusionTrack track, int currentTier) {
        int maxTier = settlement.isTotemAwakened() ? InfusionTrack.AWAKENED_MAX_TIER : InfusionTrack.MAX_TIER;
        int n = maxTier + 1;
        int step = w / Math.max(1, n - 1);
        g.fill(x + 4, y + 6, x + w - 4, y + 8, AstralTheme.BORDER_SUBTLE);
        if (currentTier > 0) {
            g.fill(x + 4, y + 6, x + 4 + Math.min(w - 8, currentTier * step), y + 8, AstralTheme.ACCENT_EMERALD);
        }
        for (int i = 0; i < n; i++) {
            int nx = (i == n - 1) ? (x + w - 8) : (x + i * step);
            boolean reached = i <= currentTier;
            boolean isCurrent = i == currentTier;
            int col = isCurrent ? AstralTheme.ACCENT_AMETHYST : (reached ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE);
            g.fill(nx, y + 2, nx + 10, y + 12, AstralTheme.WELL_BG);
            g.renderOutline(nx, y + 2, 10, 10, col);
            if (reached) {
                g.fill(nx + 2, y + 4, nx + 8, y + 10, col);
            }
            InfusionTrack.TierSpec spec = InfusionTrack.getSpec(track, i);
            String label = switch (track) {
                case VITALITY -> String.valueOf((int) spec.primaryValue());
                case HASTE -> "T" + i;
                case AEGIS -> "+" + (int) spec.primaryValue();
            };
            g.drawCenteredString(this.font, label, nx + 5, y + 14, reached ? AstralTheme.TEXT_PRIMARY : AstralTheme.TEXT_MUTED);
        }
    }

    private void drawIngredientCard(GuiGraphics g, Inventory inv, Item item, int need, String label, int x, int y, int w, int h) {
        int have = inv == null ? 0 : TotemRitualService.countItem(inv, item);
        renderIngredientCardFrame(g, new ItemStack(item), have, need, label, x, y, w, h);
    }

    private void drawTagIngredientCard(GuiGraphics g, Inventory inv, TagKey<Item> tag, Item fallbackIcon,
                                       int need, String label, int x, int y, int w, int h) {
        int have = inv == null ? 0 : TotemRitualService.countTag(inv, tag);
        ItemStack icon = new ItemStack(fallbackIcon);
        if (inv != null) {
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack st = inv.getItem(i);
                if (!st.isEmpty() && st.is(tag)) {
                    icon = st.copyWithCount(1);
                    break;
                }
            }
        }
        renderIngredientCardFrame(g, icon, have, need, label, x, y, w, h);
    }

    private void renderIngredientCardFrame(GuiGraphics g, ItemStack icon, int have, int need, String label, int x, int y, int w, int h) {
        boolean ok = have >= need || (Minecraft.getInstance().player != null && Minecraft.getInstance().player.isCreative());
        int accent = ok ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_ROSE;

        AstralDraw.drawCard(g, x, y, w, h, ok, false, accent);
        g.renderItem(icon, x + 5, y + (h - 16) / 2);
        g.drawString(this.font, this.font.plainSubstrByWidth(label, Math.max(16, w - 40)), x + 25, y + 6, AstralTheme.TEXT_PRIMARY, false);
        String countStr = have + "/" + need;
        g.drawString(this.font, countStr, x + 25, y + 18, accent, false);
        g.drawString(this.font, ok ? "✓" : "!", x + w - 12, y + 6, accent, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
