package com.solyanka.arrows;

import com.solyanka.config.ConfigManager;
import com.solyanka.core.SolyankaEntityData;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;

/** Общие эффекты особых стрел (взрыв). Используется миксинами модуля стрел. */
public final class ArrowEffects {

    private ArrowEffects() {
    }

    /** Взорвать стрелу, если у неё стоит флаг «explosive». */
    public static void explodeIfMarked(ArrowEntity arrow, ServerWorld world) {
        SolyankaEntityData data = (SolyankaEntityData) arrow;
        if (!data.solyanka$getBool("explosive")) {
            return;
        }
        if (!ConfigManager.get().getBool("arrows.enabled")
                || !ConfigManager.get().getBool("mechanics.C18_shooting")) {
            return;
        }
        // Флаг снимаем сразу: взрыв не должен повторяться.
        data.solyanka$setBool("explosive", false);
        float radius = (float) ConfigManager.get().getDouble("arrows.explosiveRadius");
        if (radius <= 0.0f) {
            radius = 3.0f;
        }
        boolean breakBlocks = ConfigManager.get().getBool("arrows.explosiveBreakBlocks");
        world.createExplosion(arrow, arrow.getX(), arrow.getBodyY(0.5), arrow.getZ(), radius,
                breakBlocks ? World.ExplosionSourceType.TNT : World.ExplosionSourceType.NONE);
        arrow.discard();
    }
}
