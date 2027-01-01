package com.solyanka.mechanics;

import com.solyanka.core.MultiplierRoll;
import com.solyanka.core.PlayerState;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.PlayerTickListener;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.UUID;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-28 «Передвижение»: скорость бега/ходьбы умножается на выпавший множитель.
 *
 * <p>Правила 1.7.0 (по замечаниям игрока):
 * <ul>
 *   <li>бросок идёт <b>по таймеру</b>, а не «когда игрок двинулся»: раз в
 *       {@code mechanics.C28_cooldownTicks} тиков (по умолчанию 1200 = 60 с).
 *       Раньше пришлось бы двигаться, чтобы получить новый бросок — и при
 *       сильном провале игрок «замерзал» навсегда, потому что не мог сдвинуться;</li>
 *   <li>выпавшая скорость <b>держится до следующего броска</b>: модификатор
 *       живёт с запасом и заменяется только новым значением;</li>
 *   <li>величина — <b>ровно множитель</b>: 10× — вдесятеро быстрее, 10000× —
 *       в десять тысяч раз, 0.001× — в тысячу раз медленнее. Нижних и верхних
 *       «полов» больше нет (кроме технической защиты от нуля в атрибуте:
 *       скорость не может быть буквально нулевой, иначе игрок не сдвинется
 *       и не сможет получить следующий бросок).</li>
 * </ul>
 */
public final class MovementMechanic extends AbstractMechanic implements PlayerTickListener {

    private static final UUID SPEED_MODIFIER = UUID.fromString("2b1d7f3a-3c58-4e59-9c4f-2f6d0f5a7d01");

    /** Технический предел атрибута: ниже — игрок не сдвинется, выше — NaN в физике. */
    private static final double MIN_FACTOR = 1.0e-3;
    private static final double MAX_FACTOR = 1.0e4;

    public MovementMechanic() {
        super("C-28", "C28_movement");
    }

    /** Множитель скорости: ровно выпавшее значение, зажатое только техническими пределами. */
    public static double speedFactor(double m) {
        return Math.max(MIN_FACTOR, Math.min(m, MAX_FACTOR));
    }

    @Override
    public void onPlayerTick(ServerPlayerEntity player) {
        int period = Math.max(40, cfgInt("mechanics.C28_cooldownTicks"));
        if (!PlayerState.tryCooldown(player, "C28", period)) {
            return;
        }
        double m = roll(player);
        double factor = 1.0;
        if (m < 1.0) {
            if (penaltiesOn()) {
                // СВОЙ провал ходьбы: замедление — это и есть множитель,
                // а рывок в сторону и пыль — со средней ступени.
                if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                    Mishap.stumble(player, 0.12 + 0.05 * Karma.severity(m));
                    Mishap.dust(player);
                }
                factor = speedFactor(m);
            }
        } else {
            factor = speedFactor(m);
        }
        // Держим до следующего броска: запас втрое, чтобы скорость не пропала,
        // если игрок на секунду застрял в загрузке чанков.
        int hold = period * 3;
        PlayerState.applyTemporaryAttributeModifier(player,
                net.minecraft.entity.attribute.EntityAttributes.GENERIC_MOVEMENT_SPEED,
                SPEED_MODIFIER, "solyanka_movement", factor - 1.0,
                EntityAttributeModifier.Operation.MULTIPLY_TOTAL, hold);
        PlayerState.set(player, "C28_boost", factor, hold);
        // Скорость меняется редко — значит, об этом надо сообщать, иначе игрок
        // не поймёт, почему он вдруг летит или еле идёт.
        player.sendMessage(Text.translatable("solyanka.speed.change", MultiplierRoll.format(m))
                .formatted(factor >= 1.0 ? net.minecraft.util.Formatting.AQUA
                        : net.minecraft.util.Formatting.RED), true);
    }
}
