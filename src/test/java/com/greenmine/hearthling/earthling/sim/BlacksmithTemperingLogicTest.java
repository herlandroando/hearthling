package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BlacksmithTemperingLogicTest {

    @Test
    void anvilTrayActionRequiresRepairMaterialOrFuelAndCatalyst() {
        // Damaged gear without repair material must not trigger Anvil tray work (prevents stuck loop)
        assertFalse(BlacksmithTemperingLogic.canPerformAnvilTrayAction(
                true, false, true, false, false, false, false));
        assertTrue(BlacksmithTemperingLogic.canPerformAnvilTrayAction(
                true, false, true, true, false, false, false));

        // Untempered gear missing fuel or catalyst must not trigger Anvil tray work
        assertFalse(BlacksmithTemperingLogic.canPerformAnvilTrayAction(
                false, true, false, false, true, false, true));
        assertFalse(BlacksmithTemperingLogic.canPerformAnvilTrayAction(
                false, true, false, false, true, true, false));
        assertTrue(BlacksmithTemperingLogic.canPerformAnvilTrayAction(
                false, true, false, false, true, true, true));

        // Disabled toggles never trigger work
        assertFalse(BlacksmithTemperingLogic.canPerformAnvilTrayAction(
                false, false, true, true, true, true, true));
    }

    @Test
    void workAreaAutoCraftQuotasTogglePersistsInNbt() {
        WorkArea area = new WorkArea(UUID.randomUUID(), "Forge", WorkAreaType.BLACKSMITH,
                "minecraft:overworld", BlockPos.ZERO, new BlockPos(4, 4, 4));
        assertTrue(area.isAutoCraftQuotasEnabled());

        area.setAutoCraftQuotasEnabled(false);
        WorkArea reloaded = WorkArea.fromNbt(area.toNbt());
        assertFalse(reloaded.isAutoCraftQuotasEnabled());
    }
}
