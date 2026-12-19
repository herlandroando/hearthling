package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.config.EarthlingServerConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Shared helper applying server-config HP & damage multipliers to Hearthling Umbral mobs
 * without double-stacking across saves or overriding base attribute curves.
 */
public final class UmbralMobBalanceHelper {
    private static final ResourceLocation CONFIG_HEALTH_MOD_ID =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "umbral_config_health_scale");
    private static final ResourceLocation CONFIG_DAMAGE_MOD_ID =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "umbral_config_damage_scale");

    private UmbralMobBalanceHelper() {}

    public static void applyConfigAttributeMultipliers(LivingEntity entity, boolean healToFull) {
        if (entity == null) return;
        double hpMult = EarthlingServerConfig.getUmbralMobHealthMultiplier();
        double dmgMult = EarthlingServerConfig.getUmbralMobDamageMultiplier();

        AttributeInstance hpAttr = entity.getAttribute(Attributes.MAX_HEALTH);
        if (hpAttr != null) {
            applyMultiplierModifier(hpAttr, CONFIG_HEALTH_MOD_ID, hpMult);
            float maxHp = entity.getMaxHealth();
            if (healToFull || entity.getHealth() > maxHp) {
                entity.setHealth(maxHp);
            }
        }

        AttributeInstance dmgAttr = entity.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmgAttr != null) {
            applyMultiplierModifier(dmgAttr, CONFIG_DAMAGE_MOD_ID, dmgMult);
        }
    }

    public static float scaleDamage(float baseDamage) {
        return (float) (baseDamage * EarthlingServerConfig.getUmbralMobDamageMultiplier());
    }

    public static double scaleDamage(double baseDamage) {
        return baseDamage * EarthlingServerConfig.getUmbralMobDamageMultiplier();
    }

    private static void applyMultiplierModifier(AttributeInstance attr, ResourceLocation id, double multiplier) {
        attr.removeModifier(id);
        double delta = multiplier - 1.0D;
        if (Math.abs(delta) > 1.0E-4D) {
            attr.addPermanentModifier(new AttributeModifier(id, delta, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }
}
