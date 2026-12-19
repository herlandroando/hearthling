package com.greenmine.hearthling.client.gui;

import com.greenmine.hearthling.client.gui.ui.AstralDraw;
import com.greenmine.hearthling.client.gui.ui.AstralEditBox;
import com.greenmine.hearthling.client.gui.ui.AstralTheme;
import com.greenmine.hearthling.earthling.sim.SeedCompatHelper;
import com.greenmine.hearthling.settlement.BarnLivestockRules;
import com.greenmine.hearthling.settlement.BarnLivestockRules.BarnMobRule;
import com.greenmine.hearthling.settlement.BarnLivestockRules.BarnPenStats;
import com.greenmine.hearthling.settlement.BarnLivestockRules.BarnSpeciesSummary;
import com.greenmine.hearthling.settlement.BlacksmithMaterialFilter;
import com.greenmine.hearthling.settlement.BlacksmithMaterialFilter.MaterialTier;
import com.greenmine.hearthling.settlement.ChestGroup;
import com.greenmine.hearthling.settlement.CookItemFilter;
import com.greenmine.hearthling.settlement.FarmCropFilter;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Reusable Dark-Astral modal picker & filter catalog overlay shared by Tool Block screens
 * ({@link WorkStationScreen} and {@link MineShaftGateScreen}).
 */
public final class StationOverlayPickers {
    public enum Mode {
        NONE,
        CHESTS,
        HARVEST_FILTER,
        SEEDS,
        COOK,
        SMELT,
        MATERIALS,
        BARN_PEN
    }

    public enum CatalogCategory {
        ALL,
        ORES,
        ITEMS,
        TAGS,
        MODDED
    }

    public interface Host {
        void onOverlayUpdated(boolean saveImmediately);
        default void onBarnRefreshRequested() {}
    }

    private record BaseItemEntry(String itemId, ItemStack stack, String displayName, boolean isSeed) {}
    private record SeedEntry(String itemId, ItemStack stack, String displayName, boolean inBag) {}
    private record BarnCatalogEntry(String entityId, String displayName, ItemStack icon) {}
    private record BarnRowEntry(
            String entityId,
            String displayName,
            ItemStack icon,
            BarnSpeciesSummary liveStats,
            BarnMobRule rule
    ) {}
    private record HarvestCatalogEntry(
            String ruleId,
            String resourceId,
            String displayName,
            String modNamespace,
            ItemStack icon,
            boolean isOre,
            boolean isBlock,
            boolean isTag
    ) {}

    private static List<BaseItemEntry> cachedBaseItemEntries = null;
    private static List<HarvestCatalogEntry> cachedHarvestCatalog = null;
    private static List<BarnCatalogEntry> cachedAnimalCatalog = null;

    public static void clearCaches() {
        cachedBaseItemEntries = null;
        cachedHarvestCatalog = null;
        cachedAnimalCatalog = null;
        CookCatalogHelper.clearCache();
        BlacksmithCatalogHelper.clearCache();
    }

    private final Host host;
    private Mode mode = Mode.NONE;
    private Font font;
    private int screenW;
    private int screenH;

    // Shared context references supplied by host
    private PlayerSettlement settlement;
    private String dimension = "minecraft:overworld";
    private List<BlockPos> linkedChests = new ArrayList<>();
    private List<UUID> linkedChestGroups = new ArrayList<>();
    private boolean harvestFilterEnabled = false;
    private List<String> harvestFilterRules = new ArrayList<>();
    private FarmCropFilter farmCropFilter = FarmCropFilter.ANY;
    private CookItemFilter cookItemFilter = CookItemFilter.ANY;
    private CookItemFilter smeltItemFilter = CookItemFilter.ANY;
    private BlacksmithMaterialFilter materialFilter = BlacksmithMaterialFilter.DEFAULT;
    private boolean barnHarvestMobs = true;
    private boolean barnAutoCull = false;
    private int barnDefaultCap = 8;
    private Map<String, BarnMobRule> barnMobRules = new LinkedHashMap<>();
    private BarnPenStats barnPenStats = BarnPenStats.EMPTY;

    // Overlay widgets & state
    private AstralEditBox pickerSearchBox;
    private AstralEditBox harvestActiveSearchBox;
    private AstralEditBox harvestCatalogSearchBox;
    private double listScroll = 0;
    private double secondaryScroll = 0;
    private String searchText = "";
    private boolean seedShowAllItems = false;
    private boolean barnShowCatalog = false;
    private CatalogCategory harvestCategory = CatalogCategory.ALL;

    private final List<SeedEntry> seedCatalog = new ArrayList<>();
    private final List<CookCatalogHelper.CatalogEntry> itemCatalog = new ArrayList<>();
    private final List<BarnRowEntry> barnRows = new ArrayList<>();
    private final List<String> filteredActiveRules = new ArrayList<>();
    private final List<HarvestCatalogEntry> filteredHarvestCatalog = new ArrayList<>();

    public StationOverlayPickers(Host host) {
        this.host = host;
    }

    public Mode getMode() {
        return mode;
    }

    public boolean isOpen() {
        return mode != Mode.NONE;
    }

    public void close() {
        this.mode = Mode.NONE;
        this.listScroll = 0;
        this.secondaryScroll = 0;
        if (pickerSearchBox != null) pickerSearchBox.setFocused(false);
        if (harvestActiveSearchBox != null) harvestActiveSearchBox.setFocused(false);
        if (harvestCatalogSearchBox != null) harvestCatalogSearchBox.setFocused(false);
    }

    public void syncContext(PlayerSettlement settlement, String dimension,
                            List<BlockPos> linkedChests, List<UUID> linkedChestGroups,
                            boolean harvestFilterEnabled, List<String> harvestFilterRules,
                            FarmCropFilter farmCropFilter, CookItemFilter cookItemFilter,
                            CookItemFilter smeltItemFilter, BlacksmithMaterialFilter materialFilter) {
        this.settlement = settlement;
        this.dimension = dimension != null ? dimension : "minecraft:overworld";
        this.linkedChests = linkedChests != null ? new ArrayList<>(linkedChests) : new ArrayList<>();
        this.linkedChestGroups = linkedChestGroups != null ? new ArrayList<>(linkedChestGroups) : new ArrayList<>();
        this.harvestFilterEnabled = harvestFilterEnabled;
        this.harvestFilterRules = harvestFilterRules != null ? new ArrayList<>(harvestFilterRules) : new ArrayList<>();
        this.farmCropFilter = farmCropFilter != null ? farmCropFilter : FarmCropFilter.ANY;
        this.cookItemFilter = cookItemFilter != null ? cookItemFilter : CookItemFilter.ANY;
        this.smeltItemFilter = smeltItemFilter != null ? smeltItemFilter : CookItemFilter.ANY;
        this.materialFilter = materialFilter != null ? materialFilter : BlacksmithMaterialFilter.DEFAULT;
        refreshCurrentLists();
    }

    public List<BlockPos> getLinkedChests() { return linkedChests; }
    public List<UUID> getLinkedChestGroups() { return linkedChestGroups; }
    public boolean isHarvestFilterEnabled() { return harvestFilterEnabled; }
    public List<String> getHarvestFilterRules() { return harvestFilterRules; }
    public FarmCropFilter getFarmCropFilter() { return farmCropFilter; }
    public CookItemFilter getCookItemFilter() { return cookItemFilter; }
    public CookItemFilter getSmeltItemFilter() { return smeltItemFilter; }
    public BlacksmithMaterialFilter getMaterialFilter() { return materialFilter; }

    public void syncBarnContext(boolean harvestMobsEnabled, boolean autoCullEnabled, int defaultCap,
                                Map<String, BarnMobRule> rules, BarnPenStats penStats) {
        this.barnHarvestMobs = harvestMobsEnabled;
        this.barnAutoCull = autoCullEnabled;
        this.barnDefaultCap = BarnLivestockRules.clampCap(defaultCap);
        this.barnMobRules = rules != null ? new LinkedHashMap<>(rules) : new LinkedHashMap<>();
        this.barnPenStats = penStats != null ? penStats : BarnPenStats.EMPTY;
        if (mode == Mode.BARN_PEN) {
            refreshBarnRows();
        }
    }

    public boolean isBarnHarvestMobs() { return barnHarvestMobs; }
    public Map<String, BarnMobRule> getBarnMobRules() { return barnMobRules; }

    public void initLayout(Font font, int screenW, int screenH) {
        this.font = font;
        this.screenW = screenW;
        this.screenH = screenH;
        rebuildSearchBoxes();
        refreshCurrentLists();
    }

    public void open(Mode newMode) {
        this.mode = newMode != null ? newMode : Mode.NONE;
        this.listScroll = 0;
        this.secondaryScroll = 0;
        this.searchText = "";
        rebuildSearchBoxes();
        refreshCurrentLists();
        if (this.mode == Mode.HARVEST_FILTER && harvestCatalogSearchBox != null) {
            harvestCatalogSearchBox.setFocused(true);
        } else if ((this.mode == Mode.SEEDS || this.mode == Mode.COOK || this.mode == Mode.SMELT || this.mode == Mode.BARN_PEN) && pickerSearchBox != null) {
            pickerSearchBox.setFocused(true);
        }
    }

    private int overlayW() {
        if (mode == Mode.BARN_PEN) return Math.min(406, screenW - 14);
        return mode == Mode.HARVEST_FILTER ? Math.min(392, screenW - 16) : Math.min(250, screenW - 24);
    }

    private int overlayH() {
        if (mode == Mode.BARN_PEN) return Math.min(240, screenH - 14);
        return mode == Mode.HARVEST_FILTER ? Math.min(228, screenH - 16) : Math.min(216, screenH - 16);
    }

    private int overlayX() {
        return (screenW - overlayW()) / 2;
    }

    private int overlayY() {
        return (screenH - overlayH()) / 2;
    }

    private void rebuildSearchBoxes() {
        if (font == null) return;
        int x0 = overlayX();
        int y0 = overlayY();
        int w = overlayW();

        if (mode == Mode.HARVEST_FILTER) {
            int leftW = (w - 22) / 2;
            String prevAct = harvestActiveSearchBox != null ? harvestActiveSearchBox.getValue() : "";
            harvestActiveSearchBox = new AstralEditBox(font, x0 + 12, y0 + 46, leftW - 8, 14, Component.literal("Active"));
            harvestActiveSearchBox.setHint(Component.literal("Search active rules..."));
            harvestActiveSearchBox.setValue(prevAct);
            harvestActiveSearchBox.setResponder(s -> refreshActiveRules());

            int rightX = x0 + 14 + leftW;
            int rightW = w - (14 + leftW) - 8;
            String prevCat = harvestCatalogSearchBox != null ? harvestCatalogSearchBox.getValue() : "";
            harvestCatalogSearchBox = new AstralEditBox(font, rightX + 4, y0 + 46, rightW - 8, 14, Component.literal("Catalog"));
            harvestCatalogSearchBox.setHint(Component.literal("Search blocks, items, #tags..."));
            harvestCatalogSearchBox.setValue(prevCat);
            harvestCatalogSearchBox.setResponder(s -> {
                secondaryScroll = 0;
                refreshHarvestCatalog();
            });
            pickerSearchBox = null;
        } else if (mode == Mode.BARN_PEN) {
            pickerSearchBox = new AstralEditBox(font, x0 + 8, y0 + 29, 136, 14, Component.literal("Search"));
            pickerSearchBox.setMaxLength(32);
            pickerSearchBox.setHint(Component.literal("Search species..."));
            pickerSearchBox.setValue(searchText);
            pickerSearchBox.setResponder(s -> {
                searchText = s != null ? s : "";
                listScroll = 0;
                refreshBarnRows();
            });
            harvestActiveSearchBox = null;
            harvestCatalogSearchBox = null;
        } else if (mode == Mode.SEEDS || mode == Mode.COOK || mode == Mode.SMELT) {
            int searchW = Math.max(60, w - (mode == Mode.SEEDS ? 94 : 100));
            pickerSearchBox = new AstralEditBox(font, x0 + 6, y0 + 25, searchW, 14, Component.literal("Search"));
            pickerSearchBox.setMaxLength(32);
            pickerSearchBox.setHint(Component.literal("Search..."));
            pickerSearchBox.setValue(searchText);
            pickerSearchBox.setResponder(s -> {
                searchText = s != null ? s : "";
                listScroll = 0;
                refreshCurrentLists();
            });
            harvestActiveSearchBox = null;
            harvestCatalogSearchBox = null;
        } else {
            pickerSearchBox = null;
            harvestActiveSearchBox = null;
            harvestCatalogSearchBox = null;
        }
    }

    private void refreshCurrentLists() {
        switch (mode) {
            case HARVEST_FILTER -> {
                ensureHarvestCatalog();
                refreshActiveRules();
                refreshHarvestCatalog();
            }
            case SEEDS -> refreshSeedCatalog();
            case COOK -> refreshCookCatalog();
            case SMELT -> refreshSmeltCatalog();
            case BARN_PEN -> refreshBarnRows();
            default -> {}
        }
    }

    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (mode == Mode.NONE || font == null) return;
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 260.0F);
        g.fill(0, 0, screenW, screenH, 0xA805070E);

        switch (mode) {
            case HARVEST_FILTER -> renderHarvestFilter(g, mouseX, mouseY, partialTick);
            case CHESTS -> renderChestPicker(g, mouseX, mouseY);
            case SEEDS -> renderSeedPicker(g, mouseX, mouseY, partialTick);
            case COOK -> renderItemFilterPicker(g, mouseX, mouseY, partialTick, false);
            case SMELT -> renderItemFilterPicker(g, mouseX, mouseY, partialTick, true);
            case MATERIALS -> renderMaterialPicker(g, mouseX, mouseY);
            case BARN_PEN -> renderBarnPenOverlay(g, mouseX, mouseY, partialTick);
            default -> {}
        }
        g.pose().popPose();
    }

    public boolean mouseClicked(double mx, double my, int button) {
        if (mode == Mode.NONE) return false;
        int x0 = overlayX(), y0 = overlayY(), w = overlayW(), h = overlayH();
        if (mx < x0 || mx > x0 + w || my < y0 || my > y0 + h) {
            if (button == 0) {
                close();
                host.onOverlayUpdated(false);
                return true;
            }
            return true;
        }
        if (mode == Mode.HARVEST_FILTER) {
            if (button == 0 && handleHarvestFilterClick(mx, my)) return true;
            if (harvestActiveSearchBox != null && harvestActiveSearchBox.mouseClicked(mx, my, button)) {
                harvestActiveSearchBox.setFocused(true);
                if (harvestCatalogSearchBox != null) harvestCatalogSearchBox.setFocused(false);
                return true;
            }
            if (harvestCatalogSearchBox != null && harvestCatalogSearchBox.mouseClicked(mx, my, button)) {
                harvestCatalogSearchBox.setFocused(true);
                if (harvestActiveSearchBox != null) harvestActiveSearchBox.setFocused(false);
                return true;
            }
            if (harvestActiveSearchBox != null) harvestActiveSearchBox.setFocused(false);
            if (harvestCatalogSearchBox != null) harvestCatalogSearchBox.setFocused(false);
            return true;
        }
        if (pickerSearchBox != null && pickerSearchBox.mouseClicked(mx, my, button)) {
            pickerSearchBox.setFocused(true);
            return true;
        }
        if (pickerSearchBox != null) pickerSearchBox.setFocused(false);
        if (button != 0) return true;

        return switch (mode) {
            case CHESTS -> handleChestClick(mx, my);
            case SEEDS -> handleSeedClick(mx, my);
            case COOK -> handleItemFilterClick(mx, my, false);
            case SMELT -> handleItemFilterClick(mx, my, true);
            case MATERIALS -> handleMaterialClick(mx, my);
            case BARN_PEN -> handleBarnPenClick(mx, my);
            default -> true;
        };
    }

    public boolean mouseScrolled(double mx, double my, double scrollY) {
        if (mode == Mode.NONE) return false;
        int x0 = overlayX(), y0 = overlayY(), w = overlayW(), h = overlayH();
        if (mode == Mode.HARVEST_FILTER) {
            int leftW = (w - 22) / 2;
            int rightX = x0 + 14 + leftW;
            if (mx >= x0 && mx <= x0 + leftW + 10) {
                int listH = h - 74;
                int max = Math.max(0, filteredActiveRules.size() * 20 - listH);
                listScroll = Math.max(0, Math.min(max, listScroll - scrollY * 22));
            } else if (mx >= rightX) {
                int listH = h - 110;
                int max = Math.max(0, filteredHarvestCatalog.size() * 20 - listH);
                secondaryScroll = Math.max(0, Math.min(max, secondaryScroll - scrollY * 22));
            }
            return true;
        }
        int rowH = mode == Mode.CHESTS ? 20 : (mode == Mode.BARN_PEN ? 22 : 18);
        int listH = mode == Mode.BARN_PEN ? (h - 70) : (h - 48);
        int count = switch (mode) {
            case CHESTS -> countChestRows();
            case SEEDS -> seedCatalog.size();
            case COOK, SMELT -> itemCatalog.size();
            case BARN_PEN -> barnRows.size();
            default -> 0;
        };
        int max = Math.max(0, count * rowH - listH);
        listScroll = Math.max(0, Math.min(max, listScroll - scrollY * rowH));
        return true;
    }

    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (mode == Mode.NONE) return false;
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            close();
            host.onOverlayUpdated(false);
            return true;
        }
        if (harvestActiveSearchBox != null && harvestActiveSearchBox.isFocused()) {
            harvestActiveSearchBox.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        if (harvestCatalogSearchBox != null && harvestCatalogSearchBox.isFocused()) {
            harvestCatalogSearchBox.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        if (pickerSearchBox != null && pickerSearchBox.isFocused()) {
            pickerSearchBox.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        return true;
    }

    public boolean charTyped(char codePoint, int modifiers) {
        if (mode == Mode.NONE) return false;
        if (harvestActiveSearchBox != null && harvestActiveSearchBox.isFocused()) {
            return harvestActiveSearchBox.charTyped(codePoint, modifiers);
        }
        if (harvestCatalogSearchBox != null && harvestCatalogSearchBox.isFocused()) {
            return harvestCatalogSearchBox.charTyped(codePoint, modifiers);
        }
        if (pickerSearchBox != null && pickerSearchBox.isFocused()) {
            return pickerSearchBox.charTyped(codePoint, modifiers);
        }
        return true;
    }

    // ---- Harvest Filter ----

    private void renderHarvestFilter(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x0 = overlayX(), y0 = overlayY(), w = overlayW(), h = overlayH();
        AstralDraw.drawPanel(g, x0, y0, w, h, AstralTheme.ACCENT_CYAN);
        AstralDraw.drawHeaderStrip(g, x0, y0, w, 26, AstralTheme.ACCENT_CYAN);
        g.drawString(font, "Harvest Filter (Void Others)", x0 + 10, y0 + 9, AstralTheme.TEXT_PRIMARY, false);

        AstralDraw.drawButton(g, font, x0 + w - 210, y0 + 5, 62, 16,
                "Filter: " + (harvestFilterEnabled ? "ON" : "OFF"),
                harvestFilterEnabled ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_SLATE,
                true, harvestFilterEnabled, hit(mouseX, mouseY, x0 + w - 210, y0 + 5, 62, 16), ItemStack.EMPTY);
        AstralDraw.drawButton(g, font, x0 + w - 144, y0 + 5, 58, 16,
                "+ #Ores", AstralTheme.ACCENT_CYAN,
                true, false, hit(mouseX, mouseY, x0 + w - 144, y0 + 5, 58, 16), ItemStack.EMPTY);
        AstralDraw.drawButton(g, font, x0 + w - 82, y0 + 5, 38, 16,
                "Clear", AstralTheme.ACCENT_ROSE,
                true, false, hit(mouseX, mouseY, x0 + w - 82, y0 + 5, 38, 16), ItemStack.EMPTY);
        AstralDraw.drawButton(g, font, x0 + w - 40, y0 + 5, 32, 16,
                "Done", AstralTheme.ACCENT_ICE,
                true, true, hit(mouseX, mouseY, x0 + w - 40, y0 + 5, 32, 16), ItemStack.EMPTY);

        int leftW = (w - 22) / 2;
        AstralDraw.drawWell(g, x0 + 8, y0 + 30, leftW, h - 38, AstralTheme.BORDER_SUBTLE);
        g.drawString(font, "Keep Listed (" + harvestFilterRules.size() + ")", x0 + 14, y0 + 34, AstralTheme.TEXT_SECONDARY, false);
        if (harvestActiveSearchBox != null) harvestActiveSearchBox.render(g, mouseX, mouseY, partialTick);

        int listX = x0 + 11, listY = y0 + 63, listW = leftW - 11, listH = h - 74;
        g.enableScissor(listX, listY, listX + listW, listY + listH);
        String hovTip = null;
        for (int i = 0; i < filteredActiveRules.size(); i++) {
            int ry = (int) (listY + i * 20 - listScroll);
            if (ry + 20 < listY || ry > listY + listH) continue;
            String ruleId = filteredActiveRules.get(i);
            boolean hov = hit(mouseX, mouseY, listX, ry, listW, 18);
            if (hov) hovTip = ruleId;
            AstralDraw.drawCard(g, listX, ry, listW, 18, false, hov, AstralTheme.ACCENT_ROSE);
            g.renderItem(resolveRuleIcon(ruleId), listX + 3, ry + 1);
            g.drawString(font, font.plainSubstrByWidth(resolveRuleLabel(ruleId), listW - 38),
                    listX + 22, ry + 5, AstralTheme.TEXT_PRIMARY, false);
            g.drawString(font, "×", listX + listW - 11, ry + 5, AstralTheme.ACCENT_ROSE, false);
        }
        g.disableScissor();
        AstralDraw.drawScrollbar(g, listX + listW + 2, listY, listH, filteredActiveRules.size() * 20, listH, listScroll);

        int rightX = x0 + 14 + leftW;
        int rightW = w - (14 + leftW) - 8;
        AstralDraw.drawWell(g, rightX, y0 + 30, rightW, h - 38, AstralTheme.BORDER_SUBTLE);
        g.drawString(font, "Add Blocks / Items / #Tags", rightX + 6, y0 + 34, AstralTheme.TEXT_SECONDARY, false);
        if (harvestCatalogSearchBox != null) harvestCatalogSearchBox.render(g, mouseX, mouseY, partialTick);

        CatalogCategory[] cats = CatalogCategory.values();
        int catY = y0 + 63;
        int catGap = 2;
        int catW = (rightW - 10 - (cats.length - 1) * catGap) / cats.length;
        for (int i = 0; i < cats.length; i++) {
            int cx = rightX + 5 + i * (catW + catGap);
            String label = switch (cats[i]) {
                case ALL -> "All";
                case ORES -> "Ores";
                case ITEMS -> "Items";
                case TAGS -> "#Tag";
                case MODDED -> "Mod";
            };
            boolean sel = harvestCategory == cats[i];
            AstralDraw.drawButton(g, font, cx, catY, catW, 14, label,
                    sel ? AstralTheme.ACCENT_CYAN : AstralTheme.ACCENT_SLATE,
                    true, sel, hit(mouseX, mouseY, cx, catY, catW, 14), ItemStack.EMPTY);
        }

        int rListX = rightX + 4, rListY = y0 + 80, rListW = rightW - 13, rListH = h - 110;
        Set<String> activeSet = new HashSet<>(harvestFilterRules);
        g.enableScissor(rListX, rListY, rListX + rListW, rListY + rListH);
        for (int i = 0; i < filteredHarvestCatalog.size(); i++) {
            int ry = (int) (rListY + i * 20 - secondaryScroll);
            if (ry + 20 < rListY || ry > rListY + rListH) continue;
            HarvestCatalogEntry entry = filteredHarvestCatalog.get(i);
            boolean added = activeSet.contains(entry.ruleId());
            boolean hov = hit(mouseX, mouseY, rListX, ry, rListW, 18);
            if (hov) hovTip = entry.resourceId() + " (" + entry.modNamespace() + ")";
            AstralDraw.drawCard(g, rListX, ry, rListW, 18, added, hov, AstralTheme.ACCENT_CYAN);
            g.renderItem(entry.icon(), rListX + 4, ry + 1);
            g.drawString(font, font.plainSubstrByWidth(entry.displayName(), rListW - 60),
                    rListX + 22, ry + 5, added ? AstralTheme.ACCENT_ICE : AstralTheme.TEXT_PRIMARY, false);
            AstralDraw.drawButton(g, font, rListX + rListW - 36, ry + 2, 34, 14, added ? "Added" : "+ Add",
                    added ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_CYAN,
                    true, added, hov, ItemStack.EMPTY);
        }
        g.disableScissor();
        AstralDraw.drawScrollbar(g, rListX + rListW + 2, rListY, rListH, filteredHarvestCatalog.size() * 20, rListH, secondaryScroll);

        Minecraft mc = Minecraft.getInstance();
        ItemStack held = mc.player != null ? mc.player.getMainHandItem() : ItemStack.EMPTY;
        String heldLabel = held.isEmpty() ? "Hold item/block to add" : ("+ Held: " + held.getHoverName().getString());
        AstralDraw.drawButton(g, font, rightX + 5, y0 + h - 25, rightW - 10, 15, heldLabel,
                held.isEmpty() ? AstralTheme.ACCENT_SLATE : AstralTheme.ACCENT_CYAN,
                !held.isEmpty(), !held.isEmpty(),
                hit(mouseX, mouseY, rightX + 5, y0 + h - 25, rightW - 10, 15), held);

        if (hovTip != null) {
            g.renderTooltip(font, Component.literal(hovTip), mouseX, mouseY);
        }
    }

    private boolean handleHarvestFilterClick(double mx, double my) {
        int x0 = overlayX(), y0 = overlayY(), w = overlayW(), h = overlayH();
        if (hit(mx, my, x0 + w - 40, y0 + 5, 32, 16)) {
            close();
            host.onOverlayUpdated(false);
            return true;
        }
        if (hit(mx, my, x0 + w - 210, y0 + 5, 62, 16)) {
            harvestFilterEnabled = !harvestFilterEnabled;
            host.onOverlayUpdated(true);
            return true;
        }
        if (hit(mx, my, x0 + w - 144, y0 + 5, 58, 16)) {
            if (!harvestFilterRules.contains("tag:c:ores")) {
                harvestFilterRules.add("tag:c:ores");
            }
            refreshActiveRules();
            host.onOverlayUpdated(true);
            return true;
        }
        if (hit(mx, my, x0 + w - 82, y0 + 5, 38, 16)) {
            harvestFilterRules.clear();
            refreshActiveRules();
            host.onOverlayUpdated(true);
            return true;
        }

        int leftW = (w - 22) / 2;
        int listX = x0 + 11, listY = y0 + 63, listW = leftW - 11, listH = h - 74;
        if (hit(mx, my, listX, listY, listW, listH)) {
            int idx = (int) ((my - listY + listScroll) / 20);
            if (idx >= 0 && idx < filteredActiveRules.size()) {
                harvestFilterRules.remove(filteredActiveRules.get(idx));
                refreshActiveRules();
                host.onOverlayUpdated(true);
                return true;
            }
        }

        int rightX = x0 + 14 + leftW;
        int rightW = w - (14 + leftW) - 8;
        CatalogCategory[] cats = CatalogCategory.values();
        int catY = y0 + 63, catGap = 2, catW = (rightW - 10 - (cats.length - 1) * catGap) / cats.length;
        for (int i = 0; i < cats.length; i++) {
            int cx = rightX + 5 + i * (catW + catGap);
            if (hit(mx, my, cx, catY, catW, 14)) {
                harvestCategory = cats[i];
                secondaryScroll = 0;
                refreshHarvestCatalog();
                return true;
            }
        }

        int rListX = rightX + 4, rListY = y0 + 80, rListW = rightW - 13, rListH = h - 110;
        if (hit(mx, my, rListX, rListY, rListW, rListH)) {
            int idx = (int) ((my - rListY + secondaryScroll) / 20);
            if (idx >= 0 && idx < filteredHarvestCatalog.size()) {
                String ruleId = filteredHarvestCatalog.get(idx).ruleId();
                if (harvestFilterRules.contains(ruleId)) {
                    harvestFilterRules.remove(ruleId);
                } else {
                    harvestFilterRules.add(ruleId);
                }
                refreshActiveRules();
                host.onOverlayUpdated(true);
                return true;
            }
        }

        if (hit(mx, my, rightX + 5, y0 + h - 25, rightW - 10, 15)) {
            Minecraft mc = Minecraft.getInstance();
            ItemStack held = mc.player != null ? mc.player.getMainHandItem() : ItemStack.EMPTY;
            if (!held.isEmpty()) {
                String ruleId = buildRuleIdForItem(held.getItem());
                if (ruleId != null && !harvestFilterRules.contains(ruleId)) {
                    harvestFilterRules.add(ruleId);
                    refreshActiveRules();
                    host.onOverlayUpdated(true);
                }
                return true;
            }
        }
        return false;
    }

    // ---- Chest Picker ----

    private int countChestRows() {
        int count = (settlement != null ? settlement.getChestGroupsInDimension(dimension).size() : 0) + linkedChests.size();
        if (settlement != null && settlement.getPickedChestPos() != null && dimension.equals(settlement.getPickedChestDim())) {
            count++;
        }
        return count;
    }

    private void renderChestPicker(GuiGraphics g, int mouseX, int mouseY) {
        int x0 = overlayX(), y0 = overlayY(), w = overlayW(), h = overlayH();
        AstralDraw.drawPanel(g, x0, y0, w, h, AstralTheme.ACCENT_AMBER);
        AstralDraw.drawHeaderStrip(g, x0, y0, w, 22, AstralTheme.ACCENT_AMBER);
        g.drawString(font, "Linked Chests & Groups", x0 + 8, y0 + 7, AstralTheme.TEXT_PRIMARY, false);
        AstralDraw.drawButton(g, font, x0 + w - 42, y0 + 4, 34, 14, "Done",
                AstralTheme.ACCENT_EMERALD, true, true, hit(mouseX, mouseY, x0 + w - 42, y0 + 4, 34, 14), ItemStack.EMPTY);

        int listX = x0 + 6, listY = y0 + 28, listW = w - 16, listH = h - 36;
        AstralDraw.drawWell(g, listX, listY, listW, listH, AstralTheme.BORDER_SUBTLE);
        int totalRows = countChestRows();
        if (totalRows == 0 || settlement == null) {
            g.drawCenteredString(font, "Shift+Right-Click any chest in world", x0 + w / 2, listY + listH / 2 - 8, AstralTheme.TEXT_MUTED);
            g.drawCenteredString(font, "to pick or group chests", x0 + w / 2, listY + listH / 2 + 4, AstralTheme.TEXT_MUTED);
            return;
        }

        g.enableScissor(listX + 1, listY + 1, listX + listW - 1, listY + listH - 1);
        int row = 0;
        BlockPos picked = settlement.getPickedChestPos();
        if (picked != null && dimension.equals(settlement.getPickedChestDim())) {
            int ry = (int) (listY + 1 + row * 20 - listScroll);
            if (ry + 20 >= listY && ry <= listY + listH) {
                boolean linked = linkedChests.contains(picked);
                boolean hov = hit(mouseX, mouseY, listX, ry, listW, 18);
                AstralDraw.drawCard(g, listX + 1, ry, listW - 2, 18, linked, hov, AstralTheme.ACCENT_EMERALD);
                String lbl = (linked ? "[✓] Picked: " : "[+] Picked: ") + picked.getX() + "," + picked.getY() + "," + picked.getZ();
                g.drawString(font, font.plainSubstrByWidth(lbl, listW - 10), listX + 6, ry + 5,
                        linked ? AstralTheme.ACCENT_EMERALD : AstralTheme.TEXT_PRIMARY, false);
            }
            row++;
        }
        for (ChestGroup grp : settlement.getChestGroupsInDimension(dimension)) {
            int ry = (int) (listY + 1 + row * 20 - listScroll);
            if (ry + 20 >= listY && ry <= listY + listH) {
                boolean linked = linkedChestGroups.contains(grp.getId());
                boolean hov = hit(mouseX, mouseY, listX, ry, listW, 18);
                AstralDraw.drawCard(g, listX + 1, ry, listW - 2, 18, linked, hov, AstralTheme.ACCENT_AMBER);
                String lbl = (linked ? "[✓] Grp: " : "[ ] Grp: ") + grp.getName() + " (" + grp.getChestPositions().size() + ")";
                g.drawString(font, font.plainSubstrByWidth(lbl, listW - 10), listX + 6, ry + 5,
                        linked ? AstralTheme.ACCENT_AMBER : AstralTheme.TEXT_PRIMARY, false);
            }
            row++;
        }
        for (BlockPos direct : linkedChests) {
            int ry = (int) (listY + 1 + row * 20 - listScroll);
            if (ry + 20 >= listY && ry <= listY + listH) {
                boolean hov = hit(mouseX, mouseY, listX, ry, listW, 18);
                AstralDraw.drawCard(g, listX + 1, ry, listW - 2, 18, true, hov, AstralTheme.ACCENT_CYAN);
                String lbl = "[×] Chest: " + direct.getX() + ", " + direct.getY() + ", " + direct.getZ();
                g.drawString(font, font.plainSubstrByWidth(lbl, listW - 10), listX + 6, ry + 5, AstralTheme.TEXT_PRIMARY, false);
            }
            row++;
        }
        g.disableScissor();
        AstralDraw.drawScrollbar(g, listX + listW + 2, listY, listH, totalRows * 20, listH, listScroll);
    }

    private boolean handleChestClick(double mx, double my) {
        int x0 = overlayX(), y0 = overlayY(), w = overlayW(), h = overlayH();
        if (hit(mx, my, x0 + w - 42, y0 + 4, 34, 14)) {
            close();
            host.onOverlayUpdated(false);
            return true;
        }
        if (settlement == null) return true;
        int listX = x0 + 6, listY = y0 + 28, listW = w - 16, listH = h - 36;
        if (!hit(mx, my, listX, listY, listW, listH)) return true;
        int idx = (int) ((my - listY + listScroll) / 20);
        int cursor = 0;
        BlockPos picked = settlement.getPickedChestPos();
        if (picked != null && dimension.equals(settlement.getPickedChestDim())) {
            if (idx == cursor) {
                if (!linkedChests.remove(picked)) linkedChests.add(picked);
                host.onOverlayUpdated(true);
                return true;
            }
            cursor++;
        }
        List<ChestGroup> groups = settlement.getChestGroupsInDimension(dimension);
        if (idx >= cursor && idx < cursor + groups.size()) {
            UUID gid = groups.get(idx - cursor).getId();
            if (!linkedChestGroups.remove(gid)) linkedChestGroups.add(gid);
            host.onOverlayUpdated(true);
            return true;
        }
        cursor += groups.size();
        int directIdx = idx - cursor;
        if (directIdx >= 0 && directIdx < linkedChests.size()) {
            linkedChests.remove(directIdx);
            host.onOverlayUpdated(true);
        }
        return true;
    }

    // ---- Seed Picker ----

    private void renderSeedPicker(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x0 = overlayX(), y0 = overlayY(), w = overlayW(), h = overlayH();
        AstralDraw.drawPanel(g, x0, y0, w, h, AstralTheme.ACCENT_EMERALD);
        AstralDraw.drawHeaderStrip(g, x0, y0, w, 22, AstralTheme.ACCENT_EMERALD);
        String title = farmCropFilter.isAny()
                ? "Seed Filter: Any Seed"
                : ("Seed Filter (" + farmCropFilter.getAllowedSeedItemIds().size() + ")");
        g.drawString(font, title, x0 + 8, y0 + 7, AstralTheme.TEXT_PRIMARY, false);

        if (pickerSearchBox != null) pickerSearchBox.render(g, mouseX, mouseY, partialTick);
        AstralDraw.drawButton(g, font, x0 + w - 84, y0 + 25, 24, 14, "Any",
                AstralTheme.ACCENT_CYAN, true, farmCropFilter.isAny(), hit(mouseX, mouseY, x0 + w - 84, y0 + 25, 24, 14), ItemStack.EMPTY);
        AstralDraw.drawButton(g, font, x0 + w - 58, y0 + 25, 32, 14, seedShowAllItems ? "All" : "Seed",
                seedShowAllItems ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_EMERALD, true, seedShowAllItems,
                hit(mouseX, mouseY, x0 + w - 58, y0 + 25, 32, 14), ItemStack.EMPTY);
        AstralDraw.drawButton(g, font, x0 + w - 24, y0 + 25, 20, 14, "OK",
                AstralTheme.ACCENT_EMERALD, true, true, hit(mouseX, mouseY, x0 + w - 24, y0 + 25, 20, 14), ItemStack.EMPTY);

        int listX = x0 + 6, listY = y0 + 42, listW = w - 16, listH = h - 48;
        AstralDraw.drawWell(g, listX, listY, listW, listH, AstralTheme.BORDER_SUBTLE);
        g.enableScissor(listX + 1, listY + 1, listX + listW - 1, listY + listH - 1);
        for (int i = 0; i < seedCatalog.size(); i++) {
            int ry = (int) (listY + 1 + i * 18 - listScroll);
            if (ry + 18 < listY || ry > listY + listH) continue;
            SeedEntry entry = seedCatalog.get(i);
            boolean sel = farmCropFilter.containsSeedId(entry.itemId());
            boolean hov = hit(mouseX, mouseY, listX, ry, listW, 17);
            AstralDraw.drawCard(g, listX + 1, ry, listW - 2, 17, sel, hov, AstralTheme.ACCENT_EMERALD);
            g.pose().pushPose();
            g.pose().translate(listX + 4, ry + 1, 0);
            g.pose().scale(0.85f, 0.85f, 1.0f);
            g.renderItem(entry.stack(), 0, 0);
            g.pose().popPose();
            String rightTag = sel ? "[✓]" : (entry.inBag() ? "[Bag]" : "");
            g.drawString(font, font.plainSubstrByWidth(entry.displayName(), listW - 48),
                    listX + 20, ry + 4, sel ? AstralTheme.ACCENT_EMERALD : AstralTheme.TEXT_PRIMARY, false);
            if (!rightTag.isEmpty()) {
                g.drawString(font, rightTag, listX + listW - font.width(rightTag) - 4, ry + 4,
                        sel ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_CYAN, false);
            }
        }
        g.disableScissor();
        AstralDraw.drawScrollbar(g, listX + listW + 2, listY, listH, seedCatalog.size() * 18, listH, listScroll);
    }

    private boolean handleSeedClick(double mx, double my) {
        int x0 = overlayX(), y0 = overlayY(), w = overlayW(), h = overlayH();
        if (hit(mx, my, x0 + w - 84, y0 + 25, 24, 14)) {
            farmCropFilter = FarmCropFilter.ANY;
            refreshSeedCatalog();
            host.onOverlayUpdated(true);
            return true;
        }
        if (hit(mx, my, x0 + w - 58, y0 + 25, 32, 14)) {
            seedShowAllItems = !seedShowAllItems;
            listScroll = 0;
            refreshSeedCatalog();
            return true;
        }
        if (hit(mx, my, x0 + w - 24, y0 + 25, 20, 14)) {
            close();
            host.onOverlayUpdated(false);
            return true;
        }
        int listX = x0 + 6, listY = y0 + 42, listW = w - 16, listH = h - 48;
        if (hit(mx, my, listX, listY, listW, listH)) {
            int idx = (int) ((my - listY + listScroll) / 18);
            if (idx >= 0 && idx < seedCatalog.size()) {
                farmCropFilter = farmCropFilter.withToggledSeedId(seedCatalog.get(idx).itemId());
                host.onOverlayUpdated(true);
            }
        }
        return true;
    }

    // ---- Cook / Smelt Item Filter Picker ----

    private void renderItemFilterPicker(GuiGraphics g, int mouseX, int mouseY, float partialTick, boolean isSmelt) {
        int x0 = overlayX(), y0 = overlayY(), w = overlayW(), h = overlayH();
        CookItemFilter filter = isSmelt ? smeltItemFilter : cookItemFilter;
        int accent = filter.isBlacklist() ? AstralTheme.ACCENT_ROSE : AstralTheme.ACCENT_AMBER;
        AstralDraw.drawPanel(g, x0, y0, w, h, accent);
        AstralDraw.drawHeaderStrip(g, x0, y0, w, 22, accent);
        String defaultTitle = isSmelt ? "Smelt Filter: Any Ore" : "Cook Filter: Any Dish";
        String title = filter.isAny() ? defaultTitle
                : ((filter.isBlacklist() ? "Deny " : "Allow ") + filter.getItemIds().size() + " selected");
        g.drawString(font, title, x0 + 8, y0 + 7, AstralTheme.TEXT_PRIMARY, false);

        if (pickerSearchBox != null) pickerSearchBox.render(g, mouseX, mouseY, partialTick);
        AstralDraw.drawButton(g, font, x0 + w - 90, y0 + 25, 24, 14, "Any",
                AstralTheme.ACCENT_CYAN, true, filter.isAny(), hit(mouseX, mouseY, x0 + w - 90, y0 + 25, 24, 14), ItemStack.EMPTY);
        AstralDraw.drawButton(g, font, x0 + w - 64, y0 + 25, 38, 14, filter.isBlacklist() ? "Deny" : "Allow",
                filter.isBlacklist() ? AstralTheme.ACCENT_ROSE : AstralTheme.ACCENT_EMERALD, true, true,
                hit(mouseX, mouseY, x0 + w - 64, y0 + 25, 38, 14), ItemStack.EMPTY);
        AstralDraw.drawButton(g, font, x0 + w - 24, y0 + 25, 20, 14, "OK",
                AstralTheme.ACCENT_EMERALD, true, true, hit(mouseX, mouseY, x0 + w - 24, y0 + 25, 20, 14), ItemStack.EMPTY);

        int listX = x0 + 6, listY = y0 + 42, listW = w - 16, listH = h - 48;
        AstralDraw.drawWell(g, listX, listY, listW, listH, AstralTheme.BORDER_SUBTLE);
        g.enableScissor(listX + 1, listY + 1, listX + listW - 1, listY + listH - 1);
        for (int i = 0; i < itemCatalog.size(); i++) {
            int ry = (int) (listY + 1 + i * 18 - listScroll);
            if (ry + 18 < listY || ry > listY + listH) continue;
            CookCatalogHelper.CatalogEntry entry = itemCatalog.get(i);
            boolean sel = filter.containsItemId(entry.itemId());
            boolean hov = hit(mouseX, mouseY, listX, ry, listW, 17);
            AstralDraw.drawCard(g, listX + 1, ry, listW - 2, 17, sel, hov, accent);
            g.pose().pushPose();
            g.pose().translate(listX + 4, ry + 1, 0);
            g.pose().scale(0.85f, 0.85f, 1.0f);
            g.renderItem(entry.stack(), 0, 0);
            g.pose().popPose();
            String rightTag = sel ? (filter.isBlacklist() ? "[×]" : "[✓]") : (entry.isCrafted() ? (isSmelt ? "[Ore]" : "[Craft]") : "");
            g.drawString(font, font.plainSubstrByWidth(entry.displayName(), listW - 52),
                    listX + 20, ry + 4, sel ? accent : AstralTheme.TEXT_PRIMARY, false);
            if (!rightTag.isEmpty()) {
                g.drawString(font, rightTag, listX + listW - font.width(rightTag) - 4, ry + 4,
                        sel ? accent : AstralTheme.TEXT_MUTED, false);
            }
        }
        g.disableScissor();
        AstralDraw.drawScrollbar(g, listX + listW + 2, listY, listH, itemCatalog.size() * 18, listH, listScroll);
    }

    private boolean handleItemFilterClick(double mx, double my, boolean isSmelt) {
        int x0 = overlayX(), y0 = overlayY(), w = overlayW(), h = overlayH();
        if (hit(mx, my, x0 + w - 90, y0 + 25, 24, 14)) {
            if (isSmelt) {
                smeltItemFilter = CookItemFilter.ANY;
                refreshSmeltCatalog();
            } else {
                cookItemFilter = CookItemFilter.ANY;
                refreshCookCatalog();
            }
            host.onOverlayUpdated(true);
            return true;
        }
        if (hit(mx, my, x0 + w - 64, y0 + 25, 38, 14)) {
            if (isSmelt) {
                smeltItemFilter = smeltItemFilter.withMode(smeltItemFilter.isBlacklist() ? CookItemFilter.FilterMode.WHITELIST : CookItemFilter.FilterMode.BLACKLIST);
            } else {
                cookItemFilter = cookItemFilter.withMode(cookItemFilter.isBlacklist() ? CookItemFilter.FilterMode.WHITELIST : CookItemFilter.FilterMode.BLACKLIST);
            }
            host.onOverlayUpdated(true);
            return true;
        }
        if (hit(mx, my, x0 + w - 24, y0 + 25, 20, 14)) {
            close();
            host.onOverlayUpdated(false);
            return true;
        }
        int listX = x0 + 6, listY = y0 + 42, listW = w - 16, listH = h - 48;
        if (hit(mx, my, listX, listY, listW, listH)) {
            int idx = (int) ((my - listY + listScroll) / 18);
            if (idx >= 0 && idx < itemCatalog.size()) {
                String itemId = itemCatalog.get(idx).itemId();
                if (isSmelt) {
                    smeltItemFilter = smeltItemFilter.withToggledItemId(itemId);
                } else {
                    cookItemFilter = cookItemFilter.withToggledItemId(itemId);
                }
                host.onOverlayUpdated(true);
            }
        }
        return true;
    }

    // ---- Material Picker ----

    private void renderMaterialPicker(GuiGraphics g, int mouseX, int mouseY) {
        int x0 = overlayX(), y0 = overlayY(), w = overlayW(), h = 136;
        y0 = (screenH - h) / 2;
        AstralDraw.drawPanel(g, x0, y0, w, h, AstralTheme.ACCENT_CYAN);
        AstralDraw.drawHeaderStrip(g, x0, y0, w, 22, AstralTheme.ACCENT_CYAN);
        g.drawString(font, "Allowed Forge Materials", x0 + 8, y0 + 7, AstralTheme.TEXT_PRIMARY, false);
        AstralDraw.drawButton(g, font, x0 + w - 34, y0 + 4, 26, 14, "OK",
                AstralTheme.ACCENT_EMERALD, true, true, hit(mouseX, mouseY, x0 + w - 34, y0 + 4, 26, 14), ItemStack.EMPTY);

        MaterialTier[] tiers = MaterialTier.values();
        int cols = 2, gap = 4, cardW = (w - 16 - gap) / cols, cardH = 22;
        int startX = x0 + 8, startY = y0 + 28;
        for (int i = 0; i < tiers.length; i++) {
            MaterialTier tier = tiers[i];
            int cx = startX + (i % cols) * (cardW + gap);
            int cy = startY + (i / cols) * (cardH + 3);
            boolean sel = materialFilter.allowsTier(tier);
            boolean hov = hit(mouseX, mouseY, cx, cy, cardW, cardH);
            AstralDraw.drawCard(g, cx, cy, cardW, cardH, sel, hov, AstralTheme.ACCENT_CYAN);
            g.pose().pushPose();
            g.pose().translate(cx + 3, cy + 3, 0);
            g.pose().scale(0.85f, 0.85f, 1.0f);
            g.renderItem(getMaterialTierIcon(tier), 0, 0);
            g.pose().popPose();
            g.drawString(font, tier.getLabel(), cx + 20, cy + 7, sel ? AstralTheme.ACCENT_CYAN : AstralTheme.TEXT_PRIMARY, false);
            if (sel) g.drawString(font, "✓", cx + cardW - 11, cy + 7, AstralTheme.ACCENT_EMERALD, false);
        }
    }

    private boolean handleMaterialClick(double mx, double my) {
        int x0 = overlayX(), w = overlayW(), h = 136;
        int y0 = (screenH - h) / 2;
        if (hit(mx, my, x0 + w - 34, y0 + 4, 26, 14)) {
            close();
            host.onOverlayUpdated(false);
            return true;
        }
        MaterialTier[] tiers = MaterialTier.values();
        int cols = 2, gap = 4, cardW = (w - 16 - gap) / cols, cardH = 22;
        int startX = x0 + 8, startY = y0 + 28;
        for (int i = 0; i < tiers.length; i++) {
            int cx = startX + (i % cols) * (cardW + gap);
            int cy = startY + (i / cols) * (cardH + 3);
            if (hit(mx, my, cx, cy, cardW, cardH)) {
                materialFilter = materialFilter.withToggled(tiers[i]);
                host.onOverlayUpdated(true);
                return true;
            }
        }
        return true;
    }

    // ---- Catalog Builders ----

    private static List<BaseItemEntry> ensureBaseItemCatalog() {
        if (cachedBaseItemEntries != null) return cachedBaseItemEntries;
        List<BaseItemEntry> built = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) continue;
            ResourceLocation rl = BuiltInRegistries.ITEM.getKey(item);
            if (rl == null) continue;
            ItemStack stack = new ItemStack(item);
            built.add(new BaseItemEntry(rl.toString().toLowerCase(Locale.ROOT), stack,
                    stack.getHoverName().getString(), SeedCompatHelper.isCandidateSeedStack(stack)));
        }
        cachedBaseItemEntries = List.copyOf(built);
        return cachedBaseItemEntries;
    }

    private void refreshSeedCatalog() {
        seedCatalog.clear();
        Set<String> bagIds = new HashSet<>();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            var inv = mc.player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack s = inv.getItem(i);
                if (s.isEmpty()) continue;
                ResourceLocation rl = BuiltInRegistries.ITEM.getKey(s.getItem());
                if (rl != null) bagIds.add(rl.toString().toLowerCase(Locale.ROOT));
            }
        }
        String q = searchText.trim().toLowerCase(Locale.ROOT);
        for (BaseItemEntry base : ensureBaseItemCatalog()) {
            boolean isSel = farmCropFilter.containsSeedId(base.itemId());
            if (!seedShowAllItems && !base.isSeed() && !isSel) continue;
            if (!q.isEmpty() && !base.displayName().toLowerCase(Locale.ROOT).contains(q) && !base.itemId().contains(q)) continue;
            seedCatalog.add(new SeedEntry(base.itemId(), base.stack(), base.displayName(), bagIds.contains(base.itemId())));
        }
        seedCatalog.sort(Comparator.comparing((SeedEntry e) -> !farmCropFilter.containsSeedId(e.itemId()))
                .thenComparing(e -> !e.inBag())
                .thenComparing(SeedEntry::displayName, String.CASE_INSENSITIVE_ORDER));
    }

    private void refreshCookCatalog() {
        itemCatalog.clear();
        itemCatalog.addAll(CookCatalogHelper.buildCatalog(searchText, true));
        itemCatalog.sort(Comparator.comparing((CookCatalogHelper.CatalogEntry e) -> !cookItemFilter.containsItemId(e.itemId()))
                .thenComparing(CookCatalogHelper.CatalogEntry::displayName, String.CASE_INSENSITIVE_ORDER));
    }

    private void refreshSmeltCatalog() {
        itemCatalog.clear();
        itemCatalog.addAll(BlacksmithCatalogHelper.buildCatalog(searchText));
        itemCatalog.sort(Comparator.comparing((CookCatalogHelper.CatalogEntry e) -> !smeltItemFilter.containsItemId(e.itemId()))
                .thenComparing(e -> !e.isCrafted())
                .thenComparing(CookCatalogHelper.CatalogEntry::displayName, String.CASE_INSENSITIVE_ORDER));
    }

    private static List<HarvestCatalogEntry> ensureHarvestCatalog() {
        if (cachedHarvestCatalog != null) return cachedHarvestCatalog;
        List<HarvestCatalogEntry> built = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block == null || block == Blocks.AIR) continue;
            ResourceLocation rl = BuiltInRegistries.BLOCK.getKey(block);
            if (rl == null) continue;
            ItemStack icon = new ItemStack(block);
            if (icon.isEmpty()) continue;
            String id = rl.toString();
            String path = rl.getPath().toLowerCase(Locale.ROOT);
            boolean isOre = path.contains("ore") || path.contains("debris") || path.contains("amethyst") || path.contains("gilded_blackstone");
            if (seen.add("block:" + id)) {
                built.add(new HarvestCatalogEntry("block:" + id, id, block.getName().getString(), rl.getNamespace(), icon, isOre, true, false));
            }
        }
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == null || item == Items.AIR || item instanceof BlockItem) continue;
            ResourceLocation rl = BuiltInRegistries.ITEM.getKey(item);
            if (rl == null) continue;
            ItemStack icon = new ItemStack(item);
            if (icon.isEmpty()) continue;
            String id = rl.toString();
            String path = rl.getPath().toLowerCase(Locale.ROOT);
            boolean isOre = path.contains("raw_") || path.contains("ingot") || path.contains("diamond")
                    || path.contains("emerald") || path.contains("lapis") || path.contains("redstone")
                    || path.contains("quartz") || path.contains("coal") || path.contains("amethyst") || path.contains("netherite");
            if (seen.add("item:" + id)) {
                built.add(new HarvestCatalogEntry("item:" + id, id, icon.getHoverName().getString(), rl.getNamespace(), icon, isOre, false, false));
            }
        }
        BuiltInRegistries.BLOCK.getTags().forEach(pair -> {
            TagKey<Block> key = pair.getFirst();
            HolderSet.Named<Block> holders = pair.getSecond();
            ResourceLocation rl = key.location();
            String id = rl.toString();
            ItemStack icon = new ItemStack(Items.NAME_TAG);
            for (Holder<Block> holder : holders) {
                ItemStack cand = new ItemStack(holder.value());
                if (!cand.isEmpty()) { icon = cand; break; }
            }
            boolean isOre = rl.getPath().toLowerCase(Locale.ROOT).contains("ore");
            if (seen.add("tag:" + id)) {
                built.add(new HarvestCatalogEntry("tag:" + id, id, "#" + id, rl.getNamespace(), icon, isOre, false, true));
            }
        });
        built.sort(Comparator.comparing((HarvestCatalogEntry e) -> e.isTag() ? 1 : 0)
                .thenComparing(e -> e.isOre() ? 0 : 1)
                .thenComparing(HarvestCatalogEntry::displayName, String.CASE_INSENSITIVE_ORDER));
        cachedHarvestCatalog = List.copyOf(built);
        return cachedHarvestCatalog;
    }

    private void refreshActiveRules() {
        filteredActiveRules.clear();
        String q = harvestActiveSearchBox != null ? harvestActiveSearchBox.getValue().trim().toLowerCase(Locale.ROOT) : "";
        for (String rule : harvestFilterRules) {
            String lbl = resolveRuleLabel(rule).toLowerCase(Locale.ROOT);
            if (q.isEmpty() || rule.toLowerCase(Locale.ROOT).contains(q) || lbl.contains(q)) {
                filteredActiveRules.add(rule);
            }
        }
    }

    private void refreshHarvestCatalog() {
        filteredHarvestCatalog.clear();
        if (mode != Mode.HARVEST_FILTER) return;
        String q = harvestCatalogSearchBox != null ? harvestCatalogSearchBox.getValue().trim().toLowerCase(Locale.ROOT) : "";
        String cleanQ = q.startsWith("#") ? q.substring(1) : q;
        for (HarvestCatalogEntry entry : ensureHarvestCatalog()) {
            boolean catOk = switch (harvestCategory) {
                case ALL -> true;
                case ORES -> entry.isOre();
                case ITEMS -> !entry.isBlock() && !entry.isTag();
                case TAGS -> entry.isTag();
                case MODDED -> !"minecraft".equals(entry.modNamespace());
            };
            if (!catOk) continue;
            if (!cleanQ.isEmpty() && !entry.displayName().toLowerCase(Locale.ROOT).contains(cleanQ)
                    && !entry.resourceId().toLowerCase(Locale.ROOT).contains(cleanQ)) continue;
            filteredHarvestCatalog.add(entry);
        }
    }

    private static String buildRuleIdForItem(Item item) {
        if (item == null || item == Items.AIR) return null;
        if (item instanceof BlockItem bi) {
            ResourceLocation rl = BuiltInRegistries.BLOCK.getKey(bi.getBlock());
            if (rl != null) return "block:" + rl;
        }
        ResourceLocation rl = BuiltInRegistries.ITEM.getKey(item);
        return rl != null ? "item:" + rl : null;
    }

    private static String resolveRuleLabel(String ruleId) {
        if (ruleId == null || ruleId.isBlank()) return "";
        if (ruleId.startsWith("tag:")) return "#" + ruleId.substring(4);
        if (ruleId.startsWith("item:")) {
            ResourceLocation rl = ResourceLocation.tryParse(ruleId.substring(5));
            if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) {
                Item it = BuiltInRegistries.ITEM.get(rl);
                if (it != null) return new ItemStack(it).getHoverName().getString();
            }
            return ruleId.substring(5);
        }
        String raw = ruleId.startsWith("block:") ? ruleId.substring(6) : ruleId;
        ResourceLocation rl = ResourceLocation.tryParse(raw);
        if (rl != null && BuiltInRegistries.BLOCK.containsKey(rl)) {
            Block b = BuiltInRegistries.BLOCK.get(rl);
            if (b != null && b != Blocks.AIR) return b.getName().getString();
        }
        return raw;
    }

    private static ItemStack resolveRuleIcon(String ruleId) {
        if (ruleId == null || ruleId.isBlank()) return new ItemStack(Items.BARRIER);
        if (ruleId.startsWith("tag:")) {
            ResourceLocation rl = ResourceLocation.tryParse(ruleId.substring(4));
            if (rl != null) {
                for (Holder<Block> h : BuiltInRegistries.BLOCK.getTagOrEmpty(TagKey.create(Registries.BLOCK, rl))) {
                    ItemStack st = new ItemStack(h.value());
                    if (!st.isEmpty()) return st;
                }
            }
            return new ItemStack(Items.NAME_TAG);
        }
        if (ruleId.startsWith("item:")) {
            ResourceLocation rl = ResourceLocation.tryParse(ruleId.substring(5));
            if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) {
                return new ItemStack(BuiltInRegistries.ITEM.get(rl));
            }
            return new ItemStack(Items.BARRIER);
        }
        String raw = ruleId.startsWith("block:") ? ruleId.substring(6) : ruleId;
        ResourceLocation rl = ResourceLocation.tryParse(raw);
        if (rl != null && BuiltInRegistries.BLOCK.containsKey(rl)) {
            return new ItemStack(BuiltInRegistries.BLOCK.get(rl));
        }
        return new ItemStack(Items.COBBLESTONE);
    }

    private static ItemStack getMaterialTierIcon(MaterialTier tier) {
        return switch (tier) {
            case WOOD -> new ItemStack(Items.WOODEN_PICKAXE);
            case STONE -> new ItemStack(Items.STONE_PICKAXE);
            case IRON -> new ItemStack(Items.IRON_PICKAXE);
            case GOLD -> new ItemStack(Items.GOLDEN_PICKAXE);
            case DIAMOND -> new ItemStack(Items.DIAMOND_PICKAXE);
            case NETHERITE -> new ItemStack(Items.NETHERITE_PICKAXE);
            case MODDED -> new ItemStack(Items.ANVIL);
        };
    }

    // ---- Barn Pen & Mob Harvest Config ----

    private void renderBarnPenOverlay(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x0 = overlayX(), y0 = overlayY(), w = overlayW(), h = overlayH();
        int accent = barnHarvestMobs ? AstralTheme.ACCENT_AMBER : AstralTheme.ACCENT_SLATE;
        AstralDraw.drawPanel(g, x0, y0, w, h, accent);
        AstralDraw.drawHeaderStrip(g, x0, y0, w, 24, accent);
        g.drawString(font, "Barn Pen & Mob Harvest", x0 + 8, y0 + 8, AstralTheme.TEXT_PRIMARY, false);

        int btnHarvX = x0 + w - 216;
        int btnCatX = x0 + w - 140;
        int btnSyncX = x0 + w - 76;
        int btnDoneX = x0 + w - 36;
        AstralDraw.drawButton(g, font, btnHarvX, y0 + 4, 72, 16,
                "Harv: " + (barnHarvestMobs ? "ON" : "OFF"),
                barnHarvestMobs ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_ROSE,
                true, barnHarvestMobs, hit(mouseX, mouseY, btnHarvX, y0 + 4, 72, 16), ItemStack.EMPTY);
        AstralDraw.drawButton(g, font, btnCatX, y0 + 4, 60, 16,
                "All: " + (barnShowCatalog ? "ON" : "OFF"),
                barnShowCatalog ? AstralTheme.ACCENT_CYAN : AstralTheme.ACCENT_SLATE,
                true, barnShowCatalog, hit(mouseX, mouseY, btnCatX, y0 + 4, 60, 16), ItemStack.EMPTY);
        AstralDraw.drawButton(g, font, btnSyncX, y0 + 4, 36, 16,
                "Sync", AstralTheme.ACCENT_ICE,
                true, false, hit(mouseX, mouseY, btnSyncX, y0 + 4, 36, 16), ItemStack.EMPTY);
        AstralDraw.drawButton(g, font, btnDoneX, y0 + 4, 30, 16,
                "Done", AstralTheme.ACCENT_EMERALD,
                true, true, hit(mouseX, mouseY, btnDoneX, y0 + 4, 30, 16), ItemStack.EMPTY);

        if (pickerSearchBox != null) pickerSearchBox.render(g, mouseX, mouseY, partialTick);
        String summaryTxt = String.format(Locale.ROOT, "Pen: %d (%dA/%dB)  Rdy:%d  DefCap:%d%s",
                barnPenStats.totalAnimals(), barnPenStats.totalAdults(), barnPenStats.totalBabies(),
                barnPenStats.totalReadyHarvest(), barnDefaultCap,
                barnAutoCull ? "" : "  [Cull:OFF]");
        g.drawString(font, font.plainSubstrByWidth(summaryTxt, w - 154),
                x0 + 150, y0 + 32, AstralTheme.TEXT_SECONDARY, false);

        int listX = x0 + 8, listY = y0 + 60, listW = w - 20, listH = h - 68;
        int colCapX = listX + listW - 40;
        int colCullX = colCapX - 38;
        int colBreedX = colCullX - 38;
        int colHarvX = colBreedX - 42;
        g.drawString(font, "Mob Species & Live Pen Stats", listX + 2, y0 + 49, AstralTheme.TEXT_MUTED, false);
        g.drawString(font, "Harv", colHarvX + 8, y0 + 49, AstralTheme.TEXT_MUTED, false);
        g.drawString(font, "Brd", colBreedX + 8, y0 + 49, AstralTheme.TEXT_MUTED, false);
        g.drawString(font, "Cull", colCullX + 8, y0 + 49, AstralTheme.TEXT_MUTED, false);
        g.drawString(font, "Cap", colCapX + 10, y0 + 49, AstralTheme.TEXT_MUTED, false);

        AstralDraw.drawWell(g, listX, listY, listW, listH, AstralTheme.BORDER_SUBTLE);
        String hoverTip = null;
        if (barnRows.isEmpty()) {
            g.drawCenteredString(font, "No animals detected in Barn Pen", listX + listW / 2, listY + listH / 2 - 10, AstralTheme.TEXT_SECONDARY);
            g.drawCenteredString(font, "Click 'All: ON' above to pre-configure any species", listX + listW / 2, listY + listH / 2 + 4, AstralTheme.TEXT_MUTED);
        } else {
            g.enableScissor(listX + 1, listY + 1, listX + listW - 1, listY + listH - 1);
            for (int i = 0; i < barnRows.size(); i++) {
                int ry = (int) (listY + 2 + i * 22 - listScroll);
                if (ry + 22 < listY || ry > listY + listH) continue;
                BarnRowEntry row = barnRows.get(i);
                BarnMobRule rule = row.rule();
                BarnSpeciesSummary live = row.liveStats();
                int inPen = live != null ? live.totalCount() : 0;
                boolean rowHov = hit(mouseX, mouseY, listX + 1, ry, listW - 2, 20);
                int rowAccent = inPen > 0 ? AstralTheme.ACCENT_CYAN : AstralTheme.ACCENT_SLATE;
                AstralDraw.drawCard(g, listX + 2, ry, listW - 4, 20, inPen > 0, rowHov, rowAccent);

                g.pose().pushPose();
                g.pose().translate(listX + 5, ry + 3, 0);
                g.pose().scale(0.85f, 0.85f, 1.0f);
                g.renderItem(row.icon(), 0, 0);
                g.pose().popPose();

                int nameMaxW = Math.max(40, colHarvX - (listX + 24));
                String nameStr = font.plainSubstrByWidth(row.displayName(), nameMaxW);
                g.drawString(font, nameStr, listX + 23, ry + 2,
                        inPen > 0 ? AstralTheme.TEXT_PRIMARY : AstralTheme.TEXT_SECONDARY, false);

                String statLine;
                int statColor;
                if (live != null && live.totalCount() > 0) {
                    StringBuilder sb = new StringBuilder();
                    sb.append(live.totalCount()).append("/").append(rule.effectiveCap(barnDefaultCap));
                    sb.append(" (").append(live.adultCount()).append("A ").append(live.babyCount()).append("B)");
                    if (live.readyHarvestCount() > 0) sb.append(" R:").append(live.readyHarvestCount());
                    if (live.injuredCount() > 0) sb.append(" !").append(live.injuredCount());
                    statLine = sb.toString();
                    statColor = live.readyHarvestCount() > 0 ? AstralTheme.ACCENT_AMBER : AstralTheme.TEXT_MUTED;
                } else {
                    statLine = "0 in pen";
                    statColor = AstralTheme.TEXT_MUTED;
                }
                g.drawString(font, font.plainSubstrByWidth(statLine, nameMaxW), listX + 23, ry + 11, statColor, false);

                boolean harvEff = BarnLivestockRules.canHarvestSpecies(barnHarvestMobs, rule);
                int harvColor = rule.harvestEnabled()
                        ? (barnHarvestMobs ? AstralTheme.ACCENT_EMERALD : AstralTheme.ACCENT_AMBER)
                        : AstralTheme.ACCENT_ROSE;
                boolean hHov = hit(mouseX, mouseY, colHarvX, ry + 2, 38, 16);
                AstralDraw.drawButton(g, font, colHarvX, ry + 2, 38, 16,
                        rule.harvestEnabled() ? "ON" : "OFF",
                        harvColor, true, harvEff, hHov, ItemStack.EMPTY);

                boolean bHov = hit(mouseX, mouseY, colBreedX, ry + 2, 34, 16);
                AstralDraw.drawButton(g, font, colBreedX, ry + 2, 34, 16,
                        rule.breedEnabled() ? "ON" : "OFF",
                        rule.breedEnabled() ? AstralTheme.ACCENT_CYAN : AstralTheme.ACCENT_SLATE,
                        true, rule.breedEnabled(), bHov, ItemStack.EMPTY);

                boolean cullEff = BarnLivestockRules.canCullSpecies(barnHarvestMobs, barnAutoCull, rule);
                int cullColor = rule.cullEnabled()
                        ? (cullEff ? AstralTheme.ACCENT_ROSE : AstralTheme.ACCENT_AMBER)
                        : AstralTheme.ACCENT_SLATE;
                boolean cHov = hit(mouseX, mouseY, colCullX, ry + 2, 34, 16);
                AstralDraw.drawButton(g, font, colCullX, ry + 2, 34, 16,
                        rule.cullEnabled() ? "ON" : "OFF",
                        cullColor, true, cullEff, cHov, ItemStack.EMPTY);

                String capLabel = rule.maxCapOverride() > 0 ? String.valueOf(rule.maxCapOverride()) : "Def";
                boolean capHov = hit(mouseX, mouseY, colCapX, ry + 2, 36, 16);
                AstralDraw.drawButton(g, font, colCapX, ry + 2, 36, 16,
                        capLabel,
                        rule.maxCapOverride() > 0 ? AstralTheme.ACCENT_AMETHYST : AstralTheme.ACCENT_SLATE,
                        true, rule.maxCapOverride() > 0, capHov, ItemStack.EMPTY);

                if (mouseY >= listY && mouseY <= listY + listH) {
                    if (hHov) {
                        hoverTip = barnHarvestMobs
                                ? "Toggle product harvesting (shear/milk/stew/brush/eggs) for " + row.displayName()
                                : "Species Harvest is " + (rule.harvestEnabled() ? "ON" : "OFF") + " (paused while Master Harv is OFF)";
                    } else if (bHov) {
                        hoverTip = "Toggle adult breeding for " + row.displayName();
                    } else if (cHov) {
                        hoverTip = barnAutoCull
                                ? "Toggle excess adult culling for " + row.displayName()
                                : "Species Cull is " + (rule.cullEnabled() ? "ON" : "OFF") + " (requires Barn Auto-Cull ON)";
                    } else if (capHov) {
                        hoverTip = "Cycle species max cap (" + (rule.maxCapOverride() > 0 ? rule.maxCapOverride() : "Default " + barnDefaultCap) + ")";
                    } else if (rowHov) {
                        hoverTip = row.entityId() + (live != null ? (" | Ready:" + live.readyHarvestCount() + " BreedRdy:" + live.breedReadyCount() + " Inj:" + live.injuredCount()) : "");
                    }
                }
            }
            g.disableScissor();
        }
        AstralDraw.drawScrollbar(g, listX + listW + 2, listY, listH, barnRows.size() * 22, listH, listScroll);
        if (hoverTip != null) {
            g.renderTooltip(font, Component.literal(hoverTip), mouseX, mouseY);
        }
    }

    private boolean handleBarnPenClick(double mx, double my) {
        int x0 = overlayX(), y0 = overlayY(), w = overlayW(), h = overlayH();
        if (hit(mx, my, x0 + w - 216, y0 + 4, 72, 16)) {
            barnHarvestMobs = !barnHarvestMobs;
            host.onOverlayUpdated(true);
            return true;
        }
        if (hit(mx, my, x0 + w - 140, y0 + 4, 60, 16)) {
            barnShowCatalog = !barnShowCatalog;
            listScroll = 0;
            refreshBarnRows();
            return true;
        }
        if (hit(mx, my, x0 + w - 76, y0 + 4, 36, 16)) {
            host.onBarnRefreshRequested();
            return true;
        }
        if (hit(mx, my, x0 + w - 36, y0 + 4, 30, 16)) {
            close();
            host.onOverlayUpdated(false);
            return true;
        }

        int listX = x0 + 8, listY = y0 + 60, listW = w - 20, listH = h - 68;
        if (!hit(mx, my, listX, listY, listW, listH)) return true;

        int colCapX = listX + listW - 40;
        int colCullX = colCapX - 38;
        int colBreedX = colCullX - 38;
        int colHarvX = colBreedX - 42;

        int idx = (int) ((my - listY - 2 + listScroll) / 22);
        if (idx < 0 || idx >= barnRows.size()) return true;
        BarnRowEntry row = barnRows.get(idx);
        BarnMobRule rule = row.rule();
        BarnMobRule updated = null;

        if (mx >= colHarvX && mx <= colHarvX + 38) {
            updated = rule.withHarvestEnabled(!rule.harvestEnabled());
        } else if (mx >= colBreedX && mx <= colBreedX + 34) {
            updated = rule.withBreedEnabled(!rule.breedEnabled());
        } else if (mx >= colCullX && mx <= colCullX + 34) {
            updated = rule.withCullEnabled(!rule.cullEnabled());
        } else if (mx >= colCapX && mx <= colCapX + 36) {
            updated = rule.withMaxCapOverride(nextBarnCapOverride(rule.maxCapOverride()));
        }

        if (updated != null) {
            if (updated.isDefault()) {
                barnMobRules.remove(row.entityId());
            } else {
                barnMobRules.put(row.entityId(), updated);
            }
            refreshBarnRows();
            host.onOverlayUpdated(true);
        }
        return true;
    }

    private static int nextBarnCapOverride(int current) {
        int[] options = {0, 2, 4, 6, 8, 12, 16, 24};
        for (int i = 0; i < options.length; i++) {
            if (options[i] == current) return options[(i + 1) % options.length];
        }
        return 0;
    }

    private void refreshBarnRows() {
        barnRows.clear();
        Map<String, BarnSpeciesSummary> liveById = new HashMap<>();
        for (BarnSpeciesSummary s : barnPenStats.species()) {
            liveById.put(s.entityId(), s);
        }
        Map<String, BarnCatalogEntry> catalogById = new LinkedHashMap<>();
        for (BarnCatalogEntry c : ensureAnimalCatalog()) {
            catalogById.put(c.entityId(), c);
        }

        Set<String> allIds = new LinkedHashSet<>();
        allIds.addAll(liveById.keySet());
        allIds.addAll(barnMobRules.keySet());
        if (barnShowCatalog) {
            allIds.addAll(catalogById.keySet());
        }

        String q = searchText.trim().toLowerCase(Locale.ROOT);
        for (String id : allIds) {
            BarnSpeciesSummary live = liveById.get(id);
            BarnCatalogEntry cat = catalogById.get(id);
            String displayName = live != null ? live.displayName()
                    : (cat != null ? cat.displayName() : resolveEntityDisplayName(id));
            if (!q.isEmpty() && !displayName.toLowerCase(Locale.ROOT).contains(q) && !id.contains(q)) {
                continue;
            }
            ItemStack icon = cat != null ? cat.icon() : resolveEntityIcon(id);
            BarnMobRule rule = barnMobRules.getOrDefault(id, BarnMobRule.DEFAULT);
            barnRows.add(new BarnRowEntry(id, displayName, icon, live, rule));
        }

        barnRows.sort(Comparator.comparingInt((BarnRowEntry r) -> r.liveStats() != null ? -r.liveStats().totalCount() : 0)
                .thenComparing((BarnRowEntry r) -> r.rule().isDefault() ? 1 : 0)
                .thenComparing(BarnRowEntry::displayName, String.CASE_INSENSITIVE_ORDER));
    }

    private static List<BarnCatalogEntry> ensureAnimalCatalog() {
        if (cachedAnimalCatalog != null) return cachedAnimalCatalog;
        List<BarnCatalogEntry> built = new ArrayList<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (type == null) continue;
            MobCategory cat = type.getCategory();
            boolean isCandidate = cat == MobCategory.CREATURE
                    || type == EntityType.BEE
                    || type == EntityType.AXOLOTL
                    || type == EntityType.TURTLE;
            if (!isCandidate) continue;
            ResourceLocation rl = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (rl == null) continue;
            String id = BarnLivestockRules.normalizeEntityId(rl.toString());
            if ("hearthling:earthling".equals(id)) continue;
            built.add(new BarnCatalogEntry(id, type.getDescription().getString(), resolveEntityIcon(id)));
        }
        built.sort(Comparator.comparing(BarnCatalogEntry::displayName, String.CASE_INSENSITIVE_ORDER));
        cachedAnimalCatalog = List.copyOf(built);
        return cachedAnimalCatalog;
    }

    private static String resolveEntityDisplayName(String entityId) {
        ResourceLocation rl = ResourceLocation.tryParse(entityId);
        if (rl != null && BuiltInRegistries.ENTITY_TYPE.containsKey(rl)) {
            return BuiltInRegistries.ENTITY_TYPE.get(rl).getDescription().getString();
        }
        return entityId;
    }

    private static ItemStack resolveEntityIcon(String entityId) {
        if (entityId == null) return new ItemStack(Items.WHEAT);
        return switch (entityId) {
            case "minecraft:cow" -> new ItemStack(Items.MILK_BUCKET);
            case "minecraft:sheep" -> new ItemStack(Items.WHITE_WOOL);
            case "minecraft:chicken" -> new ItemStack(Items.EGG);
            case "minecraft:pig" -> new ItemStack(Items.PORKCHOP);
            case "minecraft:mooshroom" -> new ItemStack(Items.RED_MUSHROOM);
            case "minecraft:goat" -> new ItemStack(Items.GOAT_HORN);
            case "minecraft:armadillo" -> new ItemStack(Items.ARMADILLO_SCUTE);
            case "minecraft:bee" -> new ItemStack(Items.HONEYCOMB);
            case "minecraft:rabbit" -> new ItemStack(Items.RABBIT_FOOT);
            case "minecraft:horse", "minecraft:donkey", "minecraft:mule" -> new ItemStack(Items.SADDLE);
            case "minecraft:wolf" -> new ItemStack(Items.BONE);
            case "minecraft:turtle" -> new ItemStack(Items.TURTLE_SCUTE);
            case "minecraft:sniffer" -> new ItemStack(Items.TORCHFLOWER_SEEDS);
            case "minecraft:fox" -> new ItemStack(Items.SWEET_BERRIES);
            case "minecraft:camel" -> new ItemStack(Items.CACTUS);
            case "minecraft:llama", "minecraft:trader_llama" -> new ItemStack(Items.LEAD);
            default -> {
                ResourceLocation rl = ResourceLocation.tryParse(entityId);
                if (rl != null && BuiltInRegistries.ENTITY_TYPE.containsKey(rl)) {
                    SpawnEggItem egg = SpawnEggItem.byId(BuiltInRegistries.ENTITY_TYPE.get(rl));
                    if (egg != null) yield new ItemStack(egg);
                }
                yield new ItemStack(Items.HAY_BLOCK);
            }
        };
    }

    private static boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
