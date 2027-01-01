package com.solyanka.mechanics;

import com.solyanka.core.RollContext;
import com.solyanka.core.TickQueue;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.EntityUseListener;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-32 «Приручение»: шанс приручения умножается.
 *
 * Ванильный шанс (1/3 у большинства мобов) не масштабируется напрямую,
 * поэтому при m &gt; 1 выполняются дополнительные попытки приручения
 * (clamp(floor(log2(m)), 0, 3)) в следующем тике, пока моб не приручён.
 * При m &lt; 1 попытки не добавляются — приручение остаётся ванильным.
 */
public final class TamingMechanic extends AbstractMechanic implements EntityUseListener {

    private static final int MAX_EXTRA_ATTEMPTS = 3;

    public TamingMechanic() {
        super("C-32", "C32_taming");
    }

    @Override
    public boolean acceptsItem(net.minecraft.item.ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.isFood();
    }

    @Override
    public ActionResult onUseEntity(ServerPlayerEntity player, Entity target, Hand hand, double m) {
        if (!(target instanceof TameableEntity tameable) || tameable.isTamed()) {
            return ActionResult.PASS;
        }
        if (m < 1.0) {
            // Неудача: животное пугается — еда потрачена, приручения нет.
            if (!penaltiesOn() || player.getRandom().nextDouble() >= 1.0 - m) {
                return ActionResult.PASS;
            }
            ItemStack held = player.getStackInHand(hand);
            if (!player.getAbilities().creativeMode && held != null && !held.isEmpty()) {
                held.decrement(1);
            }
            // СВОЙ провал приручения: еда потеряна всегда, укус — со средней
            // ступени.
            if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                Mishap.bite(player, tameable, m, 1.5);
            }
            Mishap.sound(player, net.minecraft.sound.SoundEvents.ENTITY_WOLF_GROWL, 0.8f, 1.2f);
            return ActionResult.FAIL;
        }
        if (m == 1.0) {
            return ActionResult.PASS;
        }
        int attempts = (int) Math.min(Math.max(0, Math.floor(Math.log(m) / Math.log(2.0))), MAX_EXTRA_ATTEMPTS);
        if (attempts <= 0) {
            return ActionResult.PASS;
        }
        TickQueue.submit(() -> RollContext.runInternal(() -> {
            for (int i = 0; i < attempts; i++) {
                if (tameable.isRemoved() || tameable.isTamed() || !tameable.isAlive()) {
                    return;
                }
                if (tameable.interactMob(player, hand) == ActionResult.FAIL) {
                    return;
                }
            }
        }));
        return ActionResult.PASS;
    }
}
