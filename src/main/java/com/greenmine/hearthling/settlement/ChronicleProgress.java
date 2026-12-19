package com.greenmine.hearthling.settlement;

import net.minecraft.nbt.CompoundTag;

import java.util.Locale;

/**
 * Pure-logic settlement Chronicle progression tracking unlocked Hollow Eclipse chapters,
 * thematic enemy encounters, Eclipse Sigils, Void Cracks, and Totem Awakening state.
 */
public final class ChronicleProgress {
    public enum Chapter {
        CH1_AWAKENED_PROMISE(0, "ch1_awakened_promise", "I"),
        CH2_ASHES_OF_LIGHT(1, "ch2_ashes_of_light", "II"),
        CH3_FALLEN_BROTHERS(2, "ch3_fallen_brothers", "III"),
        CH4_THE_ECLIPSE_VEIL(3, "ch4_the_eclipse_veil", "IV"),
        CH5_SKY_TORN_OPEN(4, "ch5_sky_torn_open", "V"),
        CH6_HEART_OF_THE_WEAVER(5, "ch6_heart_of_the_weaver", "VI"),
        CH7_INNER_HEARTH(6, "ch7_inner_hearth", "VII");

        private final int bitIndex;
        private final String key;
        private final String romanNumeral;

        Chapter(int bitIndex, String key, String romanNumeral) {
            this.bitIndex = bitIndex;
            this.key = key;
            this.romanNumeral = romanNumeral;
        }

        public int getBitIndex() {
            return bitIndex;
        }

        public String getKey() {
            return key;
        }

        public String getRomanNumeral() {
            return romanNumeral;
        }

        public String getTitleTranslationKey() {
            return "chronicle.hearthling." + key + ".title";
        }

        public String getHintTranslationKey() {
            return "chronicle.hearthling." + key + ".hint";
        }

        public String getBodyTranslationKey() {
            return "chronicle.hearthling." + key + ".body";
        }
    }

    private int unlockedMask = 0;
    private int shadowSurgesWitnessed = 0;
    private int umbralWispsDefeated = 0;
    private int hollowHusksDefeated = 0;
    private int eclipseWardensDefeated = 0;
    private int eclipseSigilsCollected = 0;
    private int voidCracksOpened = 0;
    private int voidWeaversDefeated = 0;
    private boolean totemAwakened = false;

    public boolean isUnlocked(Chapter chapter) {
        if (chapter == null) return false;
        return (unlockedMask & (1 << chapter.getBitIndex())) != 0;
    }

    /**
     * Marks a chapter as unlocked. Returns true only on the first unlock.
     */
    public boolean unlockChapter(Chapter chapter) {
        if (chapter == null) return false;
        int bit = 1 << chapter.getBitIndex();
        if ((unlockedMask & bit) != 0) {
            return false;
        }
        unlockedMask |= bit;
        return true;
    }

    public int getUnlockedCount() {
        int count = 0;
        for (Chapter ch : Chapter.values()) {
            if (isUnlocked(ch)) {
                count++;
            }
        }
        return count;
    }

    public int getTotalChapters() {
        return Chapter.values().length;
    }

    public Chapter getLatestUnlocked() {
        Chapter[] all = Chapter.values();
        for (int i = all.length - 1; i >= 0; i--) {
            if (isUnlocked(all[i])) {
                return all[i];
            }
        }
        return null;
    }

    public boolean recordTotemPlaced() {
        return unlockChapter(Chapter.CH1_AWAKENED_PROMISE);
    }

    public boolean recordEarthlingSummoned() {
        return unlockChapter(Chapter.CH1_AWAKENED_PROMISE);
    }

    public boolean recordShadowSurge() {
        shadowSurgesWitnessed++;
        return unlockChapter(Chapter.CH2_ASHES_OF_LIGHT);
    }

    /**
     * Records defeating a thematic enemy by registry ID or short name.
     * Returns true if this defeat newly unlocked a Chronicle chapter.
     */
    public boolean recordEnemyDefeat(String enemyTypeId) {
        if (enemyTypeId == null || enemyTypeId.isBlank()) {
            return false;
        }
        String normalized = enemyTypeId.trim().toLowerCase(Locale.ROOT);
        int colonIdx = normalized.indexOf(':');
        if (colonIdx >= 0) {
            normalized = normalized.substring(colonIdx + 1);
        }
        return switch (normalized) {
            case "umbral_wisp" -> {
                umbralWispsDefeated++;
                yield unlockChapter(Chapter.CH2_ASHES_OF_LIGHT);
            }
            case "hollow_husk" -> {
                hollowHusksDefeated++;
                yield unlockChapter(Chapter.CH3_FALLEN_BROTHERS);
            }
            case "eclipse_warden" -> {
                eclipseWardensDefeated++;
                yield unlockChapter(Chapter.CH4_THE_ECLIPSE_VEIL);
            }
            case "void_weaver" -> {
                voidWeaversDefeated++;
                yield unlockChapter(Chapter.CH6_HEART_OF_THE_WEAVER);
            }
            default -> false;
        };
    }

    public boolean recordEclipseSigilCollected(int count) {
        int added = Math.max(0, count);
        if (added <= 0) {
            return false;
        }
        eclipseSigilsCollected += added;
        return unlockChapter(Chapter.CH4_THE_ECLIPSE_VEIL);
    }

    public boolean recordVoidCrackOpened() {
        voidCracksOpened++;
        return unlockChapter(Chapter.CH5_SKY_TORN_OPEN);
    }

    public boolean recordTotemAwakened() {
        totemAwakened = true;
        return unlockChapter(Chapter.CH7_INNER_HEARTH);
    }

    public int getUnlockedMask() {
        return unlockedMask;
    }

    public int getShadowSurgesWitnessed() {
        return shadowSurgesWitnessed;
    }

    public int getUmbralWispsDefeated() {
        return umbralWispsDefeated;
    }

    public int getHollowHusksDefeated() {
        return hollowHusksDefeated;
    }

    public int getEclipseWardensDefeated() {
        return eclipseWardensDefeated;
    }

    public int getEclipseSigilsCollected() {
        return eclipseSigilsCollected;
    }

    public int getVoidCracksOpened() {
        return voidCracksOpened;
    }

    public int getVoidWeaversDefeated() {
        return voidWeaversDefeated;
    }

    public boolean isTotemAwakened() {
        return totemAwakened;
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("UnlockedMask", unlockedMask);
        tag.putInt("ShadowSurges", shadowSurgesWitnessed);
        tag.putInt("UmbralWisps", umbralWispsDefeated);
        tag.putInt("HollowHusks", hollowHusksDefeated);
        tag.putInt("EclipseWardens", eclipseWardensDefeated);
        tag.putInt("EclipseSigils", eclipseSigilsCollected);
        tag.putInt("VoidCracks", voidCracksOpened);
        tag.putInt("VoidWeavers", voidWeaversDefeated);
        tag.putBoolean("TotemAwakened", totemAwakened);
        return tag;
    }

    public static ChronicleProgress fromNbt(CompoundTag tag) {
        ChronicleProgress progress = new ChronicleProgress();
        if (tag == null) {
            return progress;
        }
        int validBitsMask = (1 << Chapter.values().length) - 1;
        progress.unlockedMask = tag.getInt("UnlockedMask") & validBitsMask;
        progress.shadowSurgesWitnessed = Math.max(0, tag.getInt("ShadowSurges"));
        progress.umbralWispsDefeated = Math.max(0, tag.getInt("UmbralWisps"));
        progress.hollowHusksDefeated = Math.max(0, tag.getInt("HollowHusks"));
        progress.eclipseWardensDefeated = Math.max(0, tag.getInt("EclipseWardens"));
        progress.eclipseSigilsCollected = Math.max(0, tag.getInt("EclipseSigils"));
        progress.voidCracksOpened = Math.max(0, tag.getInt("VoidCracks"));
        progress.voidWeaversDefeated = Math.max(0, tag.getInt("VoidWeavers"));
        progress.totemAwakened = tag.getBoolean("TotemAwakened");
        return progress;
    }
}
