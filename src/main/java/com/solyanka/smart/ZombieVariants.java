package com.solyanka.smart;

import com.solyanka.config.ConfigManager;
import com.solyanka.core.SolyankaEntityData;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.ZombieEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Модуль E3: варианты зомби.
 *
 * Вариант выбирается один раз при появлении сущности и хранится в её данных:
 *  - {@code miner}  — прокапывает туннель к цели (логика в {@link SmartBrain});
 *  - {@code runner} — скорость детёныша при хитбоксе и уроне взрослого;
 *  - {@code jumper} — активно прыгает через разрывы и на уступы;
 *  - {@code looter} — подбирает лучшую экипировку с земли.
 *
 * Никаких новых сущностей не создаётся — только данные на ванильном зомби.
 */
public final class ZombieVariants {

    public static final String MINER = "miner";
    public static final String RUNNER = "runner";
    public static final String JUMPER = "jumper";
    public static final String LOOTER = "looter";
    public static final String NONE = "none";

    private static final UUID RUNNER_SPEED = UUID.fromString("6d1d3a3f-9d1e-4b0b-9a51-3a2f5c7e0b21");

    private ZombieVariants() {
    }

    /** Назначить вариант зомби (идемпотентно). */
    public static void assign(ZombieEntity zombie) {
        if ("off".equalsIgnoreCase(ConfigManager.get().getStr("smartMobs.mode"))) {
            return;
        }
        SolyankaEntityData data = (SolyankaEntityData) zombie;
        if (data.solyanka$has("variant")) {
            return;
        }
        List<String> pool = new ArrayList<>(4);
        if (ConfigManager.get().getBool("smartMobs.zombieMiner")) {
            pool.add(MINER);
        }
        if (ConfigManager.get().getBool("smartMobs.zombieRunner")) {
            pool.add(RUNNER);
        }
        if (ConfigManager.get().getBool("smartMobs.zombieJumper")) {
            pool.add(JUMPER);
        }
        if (ConfigManager.get().getBool("smartMobs.zombieLoot")) {
            pool.add(LOOTER);
        }
        if (pool.isEmpty()) {
            data.solyanka$setString("variant", NONE);
            return;
        }
        // Не все зомби получают вариант: примерно половина остаётся ванильной.
        if (zombie.getRandom().nextDouble() < 0.5) {
            data.solyanka$setString("variant", NONE);
            return;
        }
        String variant = pool.get(zombie.getRandom().nextInt(pool.size()));
        data.solyanka$setString("variant", variant);
        switch (variant) {
            case RUNNER -> {
                EntityAttributeInstance speed = zombie.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
                if (speed != null) {
                    speed.removeModifier(RUNNER_SPEED);
                    speed.addPersistentModifier(new EntityAttributeModifier(RUNNER_SPEED, "solyanka_runner",
                            0.55, EntityAttributeModifier.Operation.MULTIPLY_TOTAL));
                }
            }
            case LOOTER -> zombie.setCanPickUpLoot(true);
            default -> {
            }
        }
    }

    /** Текущий вариант зомби. */
    public static String of(ZombieEntity zombie) {
        SolyankaEntityData data = (SolyankaEntityData) zombie;
        return data.solyanka$has("variant") ? data.solyanka$getString("variant") : NONE;
    }
}
