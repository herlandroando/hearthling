package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.entity.enemy.HollowMysticEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;

/**
 * Renderer for the Hollow Mystic mini-boss: uses the sculpted Hollow Husk rig at 1.22x scale
 * with glowing floating amethyst crown shards and held Mystic Staff.
 */
public final class HollowMysticRenderer extends HollowHuskRenderer<HollowMysticEntity> {
    public HollowMysticRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, 0.305F, 0.52F);
    }
}
