package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.earthling.task.EarthlingTaskMode;
import com.greenmine.hearthling.settlement.BlacksmithMaterialFilter;
import com.greenmine.hearthling.settlement.BlacksmithMaterialFilter.MaterialTier;
import com.greenmine.hearthling.settlement.WorkAreaType;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure demand-driven crafting & repair-tier planner for Blacksmith Earthlings.
 * Determines what tools, weapons, or torches an Earthling requires from its active role/task
 * and maps those needs to candidate item IDs permitted by {@link BlacksmithMaterialFilter}.
 */
public final class BlacksmithNeedPlanner {
    public enum NeedKind {
        PICKAXE,
        AXE,
        HOE,
        SHEARS,
        BUCKET,
        SWORD,
        BOW,
        TORCH,
        FISHING_ROD
    }

    private static final List<MaterialTier> TOOL_TIER_PRIORITY = List.of(
            MaterialTier.DIAMOND, MaterialTier.IRON, MaterialTier.GOLD, MaterialTier.STONE, MaterialTier.WOOD
    );

    private BlacksmithNeedPlanner() {}

    /**
     * Computes ordered gear/supply needs for a single settlement Earthling based on its active
     * Work Area role, Mine Gate assignment, Guard Duty flag, and manual task mode.
     */
    public static List<NeedKind> computeRoleNeeds(
            WorkAreaType activeRole,
            EarthlingTaskMode taskMode,
            boolean hasMineGate,
            boolean guardDutyActive,
            boolean placeTorchesEnabled
    ) {
        Set<NeedKind> needs = new LinkedHashSet<>();

        boolean isGuard = activeRole == WorkAreaType.GUARD || guardDutyActive;
        if (isGuard) {
            needs.add(NeedKind.SWORD);
            needs.add(NeedKind.BOW);
        }

        boolean isMiner = hasMineGate
                || taskMode == EarthlingTaskMode.MINE
                || taskMode == EarthlingTaskMode.MAKE_WAY
                || taskMode == EarthlingTaskMode.MAKE_STAIR;
        if (isMiner) {
            needs.add(NeedKind.PICKAXE);
            if (hasMineGate || placeTorchesEnabled) {
                needs.add(NeedKind.TORCH);
            }
        }

        if (activeRole == WorkAreaType.FORESTRY || taskMode == EarthlingTaskMode.FORESTRY) {
            needs.add(NeedKind.AXE);
        }
        if (activeRole == WorkAreaType.FARM || taskMode == EarthlingTaskMode.FARM) {
            needs.add(NeedKind.HOE);
        }
        if (activeRole == WorkAreaType.BARN || taskMode == EarthlingTaskMode.LIVESTOCK) {
            needs.add(NeedKind.SHEARS);
            needs.add(NeedKind.BUCKET);
        }
        if (activeRole == WorkAreaType.BUILDING || taskMode == EarthlingTaskMode.BUILD) {
            needs.add(NeedKind.PICKAXE);
            needs.add(NeedKind.TORCH);
        }
        if (activeRole == WorkAreaType.FISHING || taskMode == EarthlingTaskMode.FISH) {
            needs.add(NeedKind.FISHING_ROD);
        }

        return new ArrayList<>(needs);
    }

    /**
     * Returns candidate output item IDs for {@code need}, ordered from highest to lowest
     * material tier permitted by {@code filter}.
     */
    public static List<String> candidateOutputIdsFor(NeedKind need, BlacksmithMaterialFilter filter) {
        if (need == null) return List.of();
        if (need == NeedKind.TORCH) {
            return List.of("minecraft:torch");
        }
        BlacksmithMaterialFilter effective = filter != null ? filter : BlacksmithMaterialFilter.DEFAULT;
        if (effective.isEmpty()) {
            return List.of();
        }
        return switch (need) {
            case SHEARS -> effective.allowsTier(MaterialTier.IRON) ? List.of("minecraft:shears") : List.of();
            case BUCKET -> effective.allowsTier(MaterialTier.IRON) ? List.of("minecraft:bucket") : List.of();
            case BOW -> effective.allowsTier(MaterialTier.WOOD) ? List.of("minecraft:bow") : List.of();
            case FISHING_ROD -> effective.allowsTier(MaterialTier.WOOD) ? List.of("minecraft:fishing_rod") : List.of();
            case PICKAXE, AXE, HOE, SWORD -> {
                String suffix = switch (need) {
                    case PICKAXE -> "_pickaxe";
                    case AXE -> "_axe";
                    case HOE -> "_hoe";
                    case SWORD -> "_sword";
                    default -> "";
                };
                List<String> out = new ArrayList<>();
                for (MaterialTier tier : TOOL_TIER_PRIORITY) {
                    if (effective.allowsTier(tier)) {
                        out.add("minecraft:" + tierPrefix(tier) + suffix);
                    }
                }
                yield out;
            }
            case TORCH -> List.of("minecraft:torch");
        };
    }

    /**
     * Resolves the {@link MaterialTier} of a damageable item ID for Anvil repair filtering.
     */
    public static MaterialTier resolveMaterialTier(String itemId) {
        if (itemId == null || itemId.isBlank()) return MaterialTier.MODDED;
        String norm = itemId.trim().toLowerCase(Locale.ROOT);
        int colon = norm.indexOf(':');
        String ns = colon >= 0 ? norm.substring(0, colon) : "minecraft";
        String path = colon >= 0 ? norm.substring(colon + 1) : norm;

        if (!"minecraft".equals(ns)) {
            return MaterialTier.MODDED;
        }
        if (path.startsWith("wooden_")) return MaterialTier.WOOD;
        if (path.startsWith("stone_")) return MaterialTier.STONE;
        if (path.startsWith("iron_") || path.equals("shears") || path.equals("shield") || path.equals("flint_and_steel")) {
            return MaterialTier.IRON;
        }
        if (path.startsWith("golden_")) return MaterialTier.GOLD;
        if (path.startsWith("diamond_")) return MaterialTier.DIAMOND;
        if (path.startsWith("netherite_")) return MaterialTier.NETHERITE;
        if (path.equals("bow") || path.equals("crossbow") || path.equals("fishing_rod")) {
            return MaterialTier.WOOD;
        }
        return MaterialTier.MODDED;
    }

    private static String tierPrefix(MaterialTier tier) {
        return switch (tier) {
            case WOOD -> "wooden";
            case STONE -> "stone";
            case IRON -> "iron";
            case GOLD -> "golden";
            case DIAMOND -> "diamond";
            case NETHERITE -> "netherite";
            case MODDED -> "modded";
        };
    }
}
