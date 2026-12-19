package com.greenmine.hearthling.client.gui;

import com.greenmine.hearthling.client.gui.ui.AstralCustomButton;
import com.greenmine.hearthling.client.gui.ui.AstralDraw;
import com.greenmine.hearthling.client.gui.ui.AstralEditBox;
import com.greenmine.hearthling.client.gui.ui.AstralTheme;
import com.greenmine.hearthling.network.C2SOpenRuneStonePacket;
import com.greenmine.hearthling.network.C2SSaveChestLinksPacket;
import com.greenmine.hearthling.settlement.ChestGroup;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.WorkArea;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Dedicated Chest & Group Linker popup opened on Shift+Right-click of a storage container
 * with the Rune Stone. Allows grouping chests into named ChestGroups and multi-selecting
 * Work Areas to link either a ChestGroup or the clicked chest directly.
 */
public final class ChestLinkScreen extends Screen {
    private static final int ROW_H = 22;

    private final BlockPos chestPos;
    private final String dimension;
    private final String containerName;

    private final List<ChestGroup> groups = new ArrayList<>();
    private final List<WorkArea> dimAreas = new ArrayList<>();
    private final Map<UUID, Set<BlockPos>> draftDirectChests = new HashMap<>();
    private final Map<UUID, Set<UUID>> draftGroupIds = new HashMap<>();

    private UUID focusedGroupId = null;
    private double groupScroll = 0;
    private double areaScroll = 0;

    private int rootX, rootY, rootW, rootH;
    private int col1X, col1W, col2X, col2W;
    private int groupListY, groupListH;
    private int areaListY, areaListH;

    private AstralEditBox newGroupBox;

    public ChestLinkScreen(BlockPos chestPos, String dimension, String containerName, CompoundTag settlementNbt) {
        super(Component.translatable("screen.hearthling.chest_link.title"));
        this.chestPos = chestPos != null ? chestPos.immutable() : BlockPos.ZERO;
        this.dimension = dimension != null ? dimension : "minecraft:overworld";
        this.containerName = (containerName == null || containerName.isBlank()) ? "Chest" : containerName;

        PlayerSettlement settlement = PlayerSettlement.fromNbt(settlementNbt);
        for (ChestGroup g : settlement.getChestGroupsInDimension(this.dimension)) {
            this.groups.add(g.copy());
        }
        for (WorkArea area : settlement.getWorkAreas()) {
            if (!this.dimension.equals(area.getDimension())) continue;
            this.dimAreas.add(area);
            this.draftDirectChests.put(area.getId(), new LinkedHashSet<>(area.getLinkedChestPositions()));
            this.draftGroupIds.put(area.getId(), new LinkedHashSet<>(area.getLinkedChestGroupIds()));
        }
        // If this chest already belongs to a group, focus the first matching group by default
        for (ChestGroup g : this.groups) {
            if (g.containsChest(this.chestPos)) {
                this.focusedGroupId = g.getId();
                break;
            }
        }
    }

    @Override
    protected void init() {
        rootW = Math.min(430, Math.max(360, this.width - 24));
        rootH = Math.min(252, Math.max(216, this.height - 24));
        rootX = (this.width - rootW) / 2;
        rootY = (this.height - rootH) / 2;

        col1X = rootX + 8;
        col1W = (rootW - 24) / 2;
        col2X = col1X + col1W + 8;
        col2W = rootW - col1W - 24;

        groupListY = rootY + 58;
        groupListH = rootH - 92;
        areaListY = rootY + 58;
        areaListH = rootH - 92;

        // Top-right close button
        addRenderableWidget(new AstralCustomButton(
                rootX + rootW - 22, rootY + 4, 16, 14,
                Component.literal("×"), AstralTheme.ACCENT_ROSE, b -> onClose())
                .withTooltip("Cancel (Esc)"));

        // Left column: New Group input + Add button
        String prevInput = newGroupBox != null ? newGroupBox.getValue() : "";
        newGroupBox = new AstralEditBox(this.font, col1X, rootY + 39, col1W - 42, 14, Component.literal("Group name"));
        newGroupBox.setMaxLength(24);
        newGroupBox.setHint(Component.literal("Group name..."));
        newGroupBox.setValue(prevInput);
        addRenderableWidget(newGroupBox);

        addRenderableWidget(new AstralCustomButton(
                col1X + col1W - 39, rootY + 39, 39, 14,
                Component.literal("+ Add"), AstralTheme.ACCENT_AMBER, b -> createGroupFromInput())
                .withSelected(true)
                .withTooltip("Create a Chest Group and add this chest to it"));

        // Right column: Target indicator + All / Clear quick buttons
        ChestGroup focused = getFocusedGroup();
        String targetLabel = focused != null
                ? ("Group: " + focused.getName())
                : "This Chest Only";
        int targetW = Math.max(72, col2W - 56);
        addRenderableWidget(new AstralCustomButton(
                col2X, rootY + 39, targetW, 14,
                Component.literal(this.font.plainSubstrByWidth(targetLabel, targetW - 8)),
                focused != null ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_CYAN,
                b -> {
                    if (focusedGroupId != null) {
                        focusedGroupId = null;
                        rebuildWidgets();
                    } else if (!groups.isEmpty()) {
                        focusedGroupId = groups.get(0).getId();
                        rebuildWidgets();
                    }
                })
                .withSelected(focused != null)
                .withTooltip(focused != null
                        ? "Click to switch to linking This Chest directly"
                        : "Click to switch to linking a Chest Group (select a group on the left)"));

        addRenderableWidget(new AstralCustomButton(
                col2X + targetW + 2, rootY + 39, 25, 14,
                Component.literal("All"), AstralTheme.ACCENT_EMERALD, b -> setAllAreasForCurrentTarget(true))
                .withTooltip("Link current target to all Work Areas"));

        addRenderableWidget(new AstralCustomButton(
                col2X + targetW + 29, rootY + 39, 27, 14,
                Component.literal("Clr"), AstralTheme.ACCENT_ROSE, b -> setAllAreasForCurrentTarget(false))
                .withTooltip("Unlink current target from all Work Areas"));

        // Footer buttons
        int footY = rootY + rootH - 24;
        addRenderableWidget(new AstralCustomButton(
                rootX + rootW - 196, footY, 64, 16,
                Component.literal("Open Map"), AstralTheme.ACCENT_CYAN, b -> {
                    this.onClose();
                    PacketDistributor.sendToServer(new C2SOpenRuneStonePacket());
                })
                .withTooltip("Open the Rune Stone Map"));

        addRenderableWidget(new AstralCustomButton(
                rootX + rootW - 128, footY, 60, 16,
                Component.literal("Apply"), AstralTheme.ACCENT_EMERALD, b -> applyAndClose())
                .withSelected(true));

        addRenderableWidget(new AstralCustomButton(
                rootX + rootW - 64, footY, 56, 16,
                Component.literal("Cancel"), AstralTheme.ACCENT_SLATE, b -> onClose()));
    }

    private ChestGroup getFocusedGroup() {
        if (focusedGroupId == null) return null;
        for (ChestGroup g : groups) {
            if (g.getId().equals(focusedGroupId)) return g;
        }
        return null;
    }

    private void createGroupFromInput() {
        String raw = newGroupBox != null ? newGroupBox.getValue().trim() : "";
        if (raw.isEmpty()) {
            raw = "Chest Group " + (groups.size() + 1);
        }
        ChestGroup created = new ChestGroup(UUID.randomUUID(), raw, dimension);
        created.addChest(chestPos);
        groups.add(created);
        focusedGroupId = created.getId();
        if (newGroupBox != null) {
            newGroupBox.setValue("");
        }
        rebuildWidgets();
    }

    private void setAllAreasForCurrentTarget(boolean link) {
        ChestGroup focused = getFocusedGroup();
        for (WorkArea area : dimAreas) {
            if (focused != null) {
                Set<UUID> gids = draftGroupIds.computeIfAbsent(area.getId(), k -> new LinkedHashSet<>());
                if (link) gids.add(focused.getId());
                else gids.remove(focused.getId());
            } else {
                Set<BlockPos> chests = draftDirectChests.computeIfAbsent(area.getId(), k -> new LinkedHashSet<>());
                if (link) chests.add(chestPos);
                else chests.remove(chestPos);
            }
        }
    }

    private void applyAndClose() {
        List<C2SSaveChestLinksPacket.AreaLinkSnapshot> snapshots = new ArrayList<>(dimAreas.size());
        for (WorkArea area : dimAreas) {
            List<BlockPos> chests = new ArrayList<>(draftDirectChests.getOrDefault(area.getId(), Set.of()));
            List<UUID> gids = new ArrayList<>(draftGroupIds.getOrDefault(area.getId(), Set.of()));
            snapshots.add(new C2SSaveChestLinksPacket.AreaLinkSnapshot(area.getId(), chests, gids));
        }
        PacketDistributor.sendToServer(new C2SSaveChestLinksPacket(chestPos, dimension, groups, snapshots));
        onClose();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Rendered explicitly as solid dim backdrop in render() without post-panel blur
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, AstralTheme.BACKDROP_DIM);
        AstralDraw.drawPanel(g, rootX, rootY, rootW, rootH, AstralTheme.ACCENT_AMBER);
        AstralDraw.drawHeaderStrip(g, rootX, rootY, rootW, 22, AstralTheme.ACCENT_AMBER);

        String header = containerName + " (" + chestPos.getX() + ", " + chestPos.getY() + ", " + chestPos.getZ() + ")";
        g.drawString(this.font, this.font.plainSubstrByWidth(header, rootW - 36),
                rootX + 8, rootY + 7, AstralTheme.TEXT_PRIMARY, false);

        // Column headers
        g.drawString(this.font, "Chest Groups (check to add)", col1X, rootY + 28, AstralTheme.ACCENT_AMBER, false);
        g.drawString(this.font, "Work Areas (multi-select)", col2X, rootY + 28, AstralTheme.ACCENT_CYAN, false);

        renderGroupList(g, mouseX, mouseY);
        renderAreaList(g, mouseX, mouseY);

        // Footer summary
        int inGroups = 0;
        for (ChestGroup grp : groups) {
            if (grp.containsChest(chestPos)) inGroups++;
        }
        int linkedAreas = 0;
        for (WorkArea area : dimAreas) {
            if (isAreaUsingThisChestOrFocusedGroup(area)) linkedAreas++;
        }
        String summary = "In " + inGroups + " group(s) · " + linkedAreas + " area(s) checked";
        g.drawString(this.font, this.font.plainSubstrByWidth(summary, rootW - 208),
                rootX + 8, rootY + rootH - 20, AstralTheme.TEXT_SECONDARY, false);

        super.render(g, mouseX, mouseY, partialTick);
        renderListTooltips(g, mouseX, mouseY);
    }

    private void renderGroupList(GuiGraphics g, int mouseX, int mouseY) {
        int listW = col1W - 6;
        AstralDraw.drawWell(g, col1X, groupListY, listW, groupListH, AstralTheme.BORDER_SUBTLE);
        if (groups.isEmpty()) {
            g.drawCenteredString(this.font, "No groups yet", col1X + listW / 2, groupListY + groupListH / 2 - 10, AstralTheme.TEXT_MUTED);
            g.drawCenteredString(this.font, "Create one above!", col1X + listW / 2, groupListY + groupListH / 2 + 2, AstralTheme.TEXT_MUTED);
            return;
        }

        g.enableScissor(col1X + 1, groupListY + 1, col1X + listW - 1, groupListY + groupListH - 1);
        for (int i = 0; i < groups.size(); i++) {
            int ry = (int) (groupListY + 2 + i * ROW_H - groupScroll);
            if (ry + ROW_H < groupListY || ry > groupListY + groupListH) continue;
            ChestGroup grp = groups.get(i);
            boolean focused = grp.getId().equals(focusedGroupId);
            boolean member = grp.containsChest(chestPos);
            boolean hov = mouseX >= col1X + 2 && mouseX <= col1X + listW - 2 && mouseY >= ry && mouseY < ry + ROW_H - 2;
            AstralDraw.drawCard(g, col1X + 2, ry, listW - 4, ROW_H - 2, focused, hov, AstralTheme.ACCENT_AMBER);

            // Membership checkbox [✓]
            int cbX = col1X + 6;
            int cbY = ry + 4;
            g.fill(cbX, cbY, cbX + 12, cbY + 12, member ? 0xFF1E3A2F : AstralTheme.WELL_BG);
            g.renderOutline(cbX, cbY, 12, 12, member ? AstralTheme.ACCENT_EMERALD : AstralTheme.BORDER_SUBTLE);
            if (member) {
                g.drawString(this.font, "✓", cbX + 3, cbY + 2, AstralTheme.ACCENT_EMERALD, false);
            }

            // Group name & count
            String countStr = "(" + grp.getChestPositions().size() + ")";
            int countW = this.font.width(countStr);
            int nameMaxW = Math.max(20, listW - 48 - countW);
            g.drawString(this.font, this.font.plainSubstrByWidth(grp.getName(), nameMaxW),
                    col1X + 22, ry + 6, focused ? AstralTheme.ACCENT_AMBER : AstralTheme.TEXT_PRIMARY, false);
            g.drawString(this.font, countStr, col1X + listW - 22 - countW, ry + 6, AstralTheme.TEXT_MUTED, false);

            // Delete group '×'
            int delX = col1X + listW - 17;
            boolean delHov = mouseX >= delX && mouseX <= delX + 11 && mouseY >= ry + 3 && mouseY <= ry + 15;
            g.drawString(this.font, "×", delX + 3, ry + 5, delHov ? AstralTheme.ACCENT_ROSE : AstralTheme.TEXT_MUTED, false);
        }
        g.disableScissor();
        AstralDraw.drawScrollbar(g, col1X + listW + 2, groupListY, groupListH, groups.size() * ROW_H + 4, groupListH, groupScroll);
    }

    private void renderAreaList(GuiGraphics g, int mouseX, int mouseY) {
        int listW = col2W - 6;
        AstralDraw.drawWell(g, col2X, areaListY, listW, areaListH, AstralTheme.BORDER_SUBTLE);
        if (dimAreas.isEmpty()) {
            g.drawCenteredString(this.font, "No Work Areas here", col2X + listW / 2, areaListY + areaListH / 2 - 10, AstralTheme.TEXT_MUTED);
            g.drawCenteredString(this.font, "Use Open Map to zone", col2X + listW / 2, areaListY + areaListH / 2 + 2, AstralTheme.TEXT_MUTED);
            return;
        }

        ChestGroup focused = getFocusedGroup();
        g.enableScissor(col2X + 1, areaListY + 1, col2X + listW - 1, areaListY + areaListH - 1);
        for (int i = 0; i < dimAreas.size(); i++) {
            int ry = (int) (areaListY + 2 + i * ROW_H - areaScroll);
            if (ry + ROW_H < areaListY || ry > areaListY + areaListH) continue;
            WorkArea area = dimAreas.get(i);
            boolean checked = isAreaUsingThisChestOrFocusedGroup(area);
            boolean hov = mouseX >= col2X + 2 && mouseX <= col2X + listW - 2 && mouseY >= ry && mouseY < ry + ROW_H - 2;
            int accent = area.getType().getMapColor();
            AstralDraw.drawCard(g, col2X + 2, ry, listW - 4, ROW_H - 2, checked, hov, accent);

            // Checkbox
            int cbX = col2X + 6;
            int cbY = ry + 4;
            g.fill(cbX, cbY, cbX + 12, cbY + 12, checked ? 0xFF1E3A2F : AstralTheme.WELL_BG);
            g.renderOutline(cbX, cbY, 12, 12, checked ? AstralTheme.ACCENT_EMERALD : AstralTheme.BORDER_SUBTLE);
            if (checked) {
                g.drawString(this.font, "✓", cbX + 3, cbY + 2, AstralTheme.ACCENT_EMERALD, false);
            }

            // Role dot
            g.fill(col2X + 22, ry + 7, col2X + 27, ry + 12, accent);

            // Status summary on right
            int directCount = draftDirectChests.getOrDefault(area.getId(), Set.of()).size();
            int groupCount = draftGroupIds.getOrDefault(area.getId(), Set.of()).size();
            String badge = (directCount == 0 && groupCount == 0)
                    ? "Auto"
                    : (directCount + "c/" + groupCount + "g");
            int badgeW = this.font.width(badge);
            int nameMaxW = Math.max(24, listW - 38 - badgeW);
            g.drawString(this.font, this.font.plainSubstrByWidth(area.getName(), nameMaxW),
                    col2X + 30, ry + 6, AstralTheme.TEXT_PRIMARY, false);
            g.drawString(this.font, badge, col2X + listW - 7 - badgeW, ry + 6,
                    focused != null && draftGroupIds.getOrDefault(area.getId(), Set.of()).contains(focused.getId())
                            ? AstralTheme.ACCENT_AMBER : AstralTheme.TEXT_MUTED, false);
        }
        g.disableScissor();
        AstralDraw.drawScrollbar(g, col2X + listW + 2, areaListY, areaListH, dimAreas.size() * ROW_H + 4, areaListH, areaScroll);
    }

    private boolean isAreaUsingThisChestOrFocusedGroup(WorkArea area) {
        if (focusedGroupId != null) {
            return draftGroupIds.getOrDefault(area.getId(), Set.of()).contains(focusedGroupId);
        }
        return draftDirectChests.getOrDefault(area.getId(), Set.of()).contains(chestPos);
    }

    private void renderListTooltips(GuiGraphics g, int mouseX, int mouseY) {
        int list1W = col1W - 6;
        if (mouseX >= col1X && mouseX <= col1X + list1W && mouseY >= groupListY && mouseY <= groupListY + groupListH) {
            for (int i = 0; i < groups.size(); i++) {
                int ry = (int) (groupListY + 2 + i * ROW_H - groupScroll);
                if (mouseY >= ry && mouseY < ry + ROW_H - 2) {
                    ChestGroup grp = groups.get(i);
                    List<Component> lines = new ArrayList<>();
                    lines.add(Component.literal(grp.getName() + " (" + grp.getChestPositions().size() + " chests)"));
                    lines.add(Component.literal("Left box: toggle this chest · Row: assign to areas"));
                    int shown = 0;
                    for (BlockPos p : grp.getChestPositions()) {
                        if (shown++ >= 5) {
                            lines.add(Component.literal("... +" + (grp.getChestPositions().size() - 5) + " more"));
                            break;
                        }
                        lines.add(Component.literal(" • " + p.getX() + ", " + p.getY() + ", " + p.getZ()));
                    }
                    g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
                    return;
                }
            }
        }

        int list2W = col2W - 6;
        if (mouseX >= col2X && mouseX <= col2X + list2W && mouseY >= areaListY && mouseY <= areaListY + areaListH) {
            for (int i = 0; i < dimAreas.size(); i++) {
                int ry = (int) (areaListY + 2 + i * ROW_H - areaScroll);
                if (mouseY >= ry && mouseY < ry + ROW_H - 2) {
                    WorkArea area = dimAreas.get(i);
                    List<Component> lines = new ArrayList<>();
                    lines.add(Component.literal(area.getName() + " [" + area.getType().getDefaultLabel() + "]"));
                    Set<UUID> gids = draftGroupIds.getOrDefault(area.getId(), Set.of());
                    Set<BlockPos> chests = draftDirectChests.getOrDefault(area.getId(), Set.of());
                    for (UUID gid : gids) {
                        for (ChestGroup grp : groups) {
                            if (grp.getId().equals(gid)) {
                                lines.add(Component.literal("Group: " + grp.getName() + " (" + grp.getChestPositions().size() + " chests)"));
                            }
                        }
                    }
                    for (BlockPos p : chests) {
                        lines.add(Component.literal("Direct: " + p.getX() + ", " + p.getY() + ", " + p.getZ()));
                    }
                    if (gids.isEmpty() && chests.isEmpty()) {
                        lines.add(Component.literal("Currently: Auto-discover chests"));
                    }
                    g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
                    return;
                }
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int list1W = col1W - 6;
            if (mouseX >= col1X && mouseX <= col1X + list1W && mouseY >= groupListY && mouseY <= groupListY + groupListH) {
                for (int i = 0; i < groups.size(); i++) {
                    int ry = (int) (groupListY + 2 + i * ROW_H - groupScroll);
                    if (mouseY >= ry && mouseY < ry + ROW_H - 2) {
                        ChestGroup grp = groups.get(i);
                        int delX = col1X + list1W - 17;
                        if (mouseX >= delX && mouseX <= delX + 13) {
                            UUID removedId = grp.getId();
                            groups.remove(i);
                            for (Set<UUID> gids : draftGroupIds.values()) {
                                gids.remove(removedId);
                            }
                            if (removedId.equals(focusedGroupId)) {
                                focusedGroupId = null;
                            }
                            rebuildWidgets();
                            return true;
                        }
                        int cbX = col1X + 6;
                        if (mouseX >= cbX - 2 && mouseX <= cbX + 14) {
                            if (grp.containsChest(chestPos)) {
                                grp.removeChest(chestPos);
                            } else {
                                grp.addChest(chestPos);
                            }
                            return true;
                        }
                        // Clicking row focuses/unfocuses group as target
                        focusedGroupId = grp.getId().equals(focusedGroupId) ? null : grp.getId();
                        rebuildWidgets();
                        return true;
                    }
                }
            }

            int list2W = col2W - 6;
            if (mouseX >= col2X && mouseX <= col2X + list2W && mouseY >= areaListY && mouseY <= areaListY + areaListH) {
                for (int i = 0; i < dimAreas.size(); i++) {
                    int ry = (int) (areaListY + 2 + i * ROW_H - areaScroll);
                    if (mouseY >= ry && mouseY < ry + ROW_H - 2) {
                        WorkArea area = dimAreas.get(i);
                        if (focusedGroupId != null) {
                            Set<UUID> gids = draftGroupIds.computeIfAbsent(area.getId(), k -> new LinkedHashSet<>());
                            if (!gids.remove(focusedGroupId)) {
                                gids.add(focusedGroupId);
                            }
                        } else {
                            Set<BlockPos> chests = draftDirectChests.computeIfAbsent(area.getId(), k -> new LinkedHashSet<>());
                            if (!chests.remove(chestPos)) {
                                chests.add(chestPos);
                            }
                        }
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= col1X && mouseX <= col1X + col1W && mouseY >= groupListY && mouseY <= groupListY + groupListH) {
            int max = Math.max(0, groups.size() * ROW_H + 4 - groupListH);
            groupScroll = Math.max(0, Math.min(max, groupScroll - scrollY * 14));
            return true;
        }
        if (mouseX >= col2X && mouseX <= col2X + col2W && mouseY >= areaListY && mouseY <= areaListY + areaListH) {
            int max = Math.max(0, dimAreas.size() * ROW_H + 4 - areaListH);
            areaScroll = Math.max(0, Math.min(max, areaScroll - scrollY * 14));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
                && newGroupBox != null && newGroupBox.isFocused()) {
            createGroupFromInput();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
