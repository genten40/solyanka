package com.solyanka.core;

import com.solyanka.config.ConfigManager;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * «Карма» — общий закон расплаты за множители меньше единицы.
 *
 * <p>Главный принцип (требование игрока): <b>икс меньше 1 не «просто не даёт
 * бонуса», а прямо вредит игроку</b>. Чем глубже провал, тем больнее:
 * <ul>
 *   <li>0.5 — «щипнуло» на полсердца;</li>
 *   <li>0.2 — ощутимый удар;</li>
 *   <li>0.05 — уже опасно, без брони можно погибнуть;</li>
 *   <li>0.01 и ниже — «смертельно»: полное здоровье не спасает.</li>
 * </ul>
 *
 * <p>Формула урона: {@code base · severity^1.5 · 2}, где
 * {@code severity = min(4, −log10(m))}. То есть:
 * 0.5 → 0.32·base, 0.2 → 1.18·base, 0.05 → 2.96·base,
 * 0.01 → 5.66·base, 0.001 → 10.4·base, 0.0001 → 16·base.
 *
 * <p>Верхняя граница — {@code balance.mishapCap} (по умолчанию 40 = две полоски
 * здоровья): даже самое глубокое падение не наносит абсурдный урон, но
 * незащищённого игрока убивает. Множитель силы — {@code balance.mishapScale}.
 * Полный выключатель — {@code balance.mishaps = false}.
 *
 * <p><b>Важно:</b> сам по себе «кармический разряд» — не универсальное
 * наказание. У каждой механики свой провал (см. {@link Mishap}): у одной
 * тупится кирка, у другой рвётся крыло, у третьей зелье травит. Здесь живёт
 * только <i>арифметика</i> урона, когда урон уместен по смыслу действия.
 *
 * <p>Класс также отвечает за «событийность» крайних значений:
 * {@link #react(ServerPlayerEntity, double)} вызывается на каждый свежий бросок
 * и добавляет вспышку на 100×, «легендарный дар» на 1000×, «очень плохо»
 * на 0.01× и «карму» на 0.001× и ниже.
 */
public final class Karma {

    /** Максимальная «глубина» провала в логарифмах (0.0001 → 4.0). */
    private static final double MAX_SEVERITY = 4.0;

    /**
     * Последний тик кармического урона по игроку: одна неудача — один удар,
     * сколько бы раз механика ни спросила о наказании за тот же тик.
     */
    private static final java.util.Map<java.util.UUID, Long> LAST_HIT_TICK = new java.util.HashMap<>();

    private Karma() {
    }

    /** Включены ли последствия провала (уникальные провалы + урон). */
    public static boolean enabled() {
        return ConfigManager.get().getBool("balance.mishaps");
    }

    // ------------------------------------------------------------------
    // Урон
    // ------------------------------------------------------------------

    /**
     * Насколько глубок провал: 0 для m ≥ 1, до 4 на самом дне таблицы.
     * Это «количество порядков», на которые игроку не повезло.
     */
    public static double severity(double m) {
        if (m >= 1.0) {
            return 0.0;
        }
        double s = -Math.log10(Math.max(m, MultiplierRoll.MIN));
        return Math.min(MAX_SEVERITY, Math.max(0.0, s));
    }

    /**
     * Урон за неудачу без применения.
     *
     * @param m    выпавший множитель (&lt; 1)
     * @param base «вес» наказания конкретной механики (1 — царапина, 8 — взрыв)
     */
    public static float damage(double m, double base) {
        if (base <= 0.0) {
            return 0.0f;
        }
        double sev = severity(m);
        if (sev <= 0.0) {
            return 0.0f;
        }
        double scale = Math.max(0.0, cfgAny(new String[]{"balance.mishapScale", "balance.karmaScale"}, 1.0));
        double cap = Math.max(1.0, cfgAny(new String[]{"balance.mishapCap", "balance.karmaCap"}, 40.0));
        double dmg = base * Math.pow(sev, 1.5) * 2.0 * scale;
        return (float) Math.min(cap, dmg);
    }

    /**
     * Наносит «кармический» урон. Тип урона — {@code magic}: броня его не
     * гасит, зато спасают чары Защиты и сопротивление, поэтому наказание
     * предсказуемо и не зависит от того, в чём игрок пошёл копать.
     *
     * @return фактически нанесённый урон (0, если наказание выключено
     *         или игрок в креативе/наблюдателе)
     */
    public static float hurt(ServerPlayerEntity player, double m, double base) {
        if (player == null || !player.isAlive()) {
            return 0.0f;
        }
        if (player.isCreative() || player.isSpectator()) {
            return 0.0f;
        }
        float dmg = damage(m, base);
        if (dmg < 0.5f) {
            return 0.0f;
        }
        if (!(player.getWorld() instanceof ServerWorld world)) {
            return 0.0f;
        }
        long tick = world.getTime();
        Long last = LAST_HIT_TICK.get(player.getUuid());
        if (last != null && last == tick) {
            return 0.0f;
        }
        LAST_HIT_TICK.put(player.getUuid(), tick);
        if (LAST_HIT_TICK.size() > 512) {
            LAST_HIT_TICK.clear();
        }
        // Внутренняя обработка: кармический урон не порождает новый бросок
        // (иначе неудача могла бы «раскрутить» сама себя).
        RollContext.runInternal(() -> player.damage(world.getDamageSources().magic(), dmg));
        return dmg;
    }

    /** Урон через «карму» из другого тика (без вложенной обработки). */
    public static void hurtLater(ServerPlayerEntity player, double m, double base) {
        if (player == null) {
            return;
        }
        TickQueue.submit(() -> RollContext.runInternal(() -> hurt(player, m, base)));
    }

    /** Забыть состояние кармы (выход игрока/остановка сервера). */
    public static void forget(java.util.UUID uuid) {
        if (uuid != null) {
            LAST_HIT_TICK.remove(uuid);
        }
    }

    /** Небольшой толчок (отдача, оплеуха моба). */
    public static void knock(ServerPlayerEntity player, double strength) {
        if (player == null || strength <= 0.0) {
            return;
        }
        player.addVelocity(0.0, Math.min(strength, 1.2), 0.0);
        player.velocityModified = true;
    }

    // ------------------------------------------------------------------
    // Крайние значения: «очень круто» и «очень плохо»
    // ------------------------------------------------------------------

    /**
     * Реакция мира на свежий бросок. Вызывается ровно один раз на бросок
     * (а не на каждое применение).
     *
     * <ul>
     *   <li>m ≥ 100 — вспышка «очень круто» (фейерверк и звон);</li>
     *   <li>m ≥ 1000 — «Дар Солянки»: титул + Регенерация II, Скорость II,
     *       Спешка II, Поглощение III на 30 секунд;</li>
     *   <li>m ≤ 0.01 — «очень плохо»: дым, хрип, титул;</li>
     *   <li>m ≤ 0.001 — «Карма»: титул, тьма, тошнота, слабость и урон,
     *       который убивает незащищённого игрока.</li>
     * </ul>
     */
    public static void react(ServerPlayerEntity player, double m) {
        if (player == null || m == 1.0) {
            return;
        }
        if (!ConfigManager.get().getBool("balance.events")) {
            return;
        }
        if (m >= MultiplierRoll.MYTHIC) {
            bless(player, m);
            return;
        }
        if (m >= MultiplierRoll.SPECTACULAR) {
            spectacle(player, m);
            return;
        }
        if (m <= MultiplierRoll.CURSE) {
            curse(player, m);
            return;
        }
        if (m <= MultiplierRoll.DISASTER) {
            doom(player, m);
        }
    }

    /** 100× и выше: яркая вспышка, «это уже что-то очень крутое». */
    private static void spectacle(ServerPlayerEntity player, double m) {
        player.sendMessage(Text.translatable("solyanka.karma.spectacular.chat", format(m))
                .formatted(Formatting.GOLD), false);
        playSound(player, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 0.6f, 1.0f);
        particles(player, ParticleTypes.FIREWORK, 40, 0.6, 0.1);
        title(player, Text.translatable("solyanka.karma.spectacular", format(m))
                        .formatted(Formatting.GOLD, Formatting.BOLD),
                Text.translatable("solyanka.karma.spectacular.sub").formatted(Formatting.YELLOW),
                4, 30, 12);
    }

    /** 1000× и выше: «Дар Солянки» — уникальное событие, а не просто число. */
    private static void bless(ServerPlayerEntity player, double m) {
        // ВАЖНО: здесь больше нет Регенерации/Скорости/Спешки. Множитель обязан
        // менять параметры СВОЕГО действия, а не навешивать посторонние эффекты:
        // при стрельбе на 10000x должны меняться стрелы, а не игрок.
        // Остаются только признаки события — титул, звук, частицы, строка в чате.
        // Вернуть прежние бафы можно ключом balance.extremeEffects = true.
        if (ConfigManager.get().getBool("balance.extremeEffects")) {
            int ticks = 30 * 20;
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, ticks, 1, false, true, true));
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, ticks, 1, false, true, true));
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.HASTE, ticks, 1, false, true, true));
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, ticks, 2, false, true, true));
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, ticks, 0, false, true, true));
        }
        // Редкое событие остаётся в чате — титул исчезает, а это можно перечитать.
        player.sendMessage(Text.translatable("solyanka.karma.mythic.chat", format(m))
                .formatted(Formatting.LIGHT_PURPLE), false);
        playSound(player, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.0f);
        playSound(player, SoundEvents.ITEM_TOTEM_USE, 0.5f, 1.2f);
        particles(player, ParticleTypes.TOTEM_OF_UNDYING, 80, 1.0, 0.4);
        particles(player, ParticleTypes.END_ROD, 40, 0.7, 0.05);
        title(player, Text.translatable("solyanka.karma.mythic", format(m))
                        .formatted(Formatting.LIGHT_PURPLE, Formatting.BOLD),
                Text.translatable("solyanka.karma.mythic.sub").formatted(Formatting.AQUA),
                6, 60, 20);
    }

    /** 0.01× и ниже: «очень плохо» — тёмная вспышка и хрип. */
    private static void doom(ServerPlayerEntity player, double m) {
        player.sendMessage(Text.translatable("solyanka.karma.doom.chat", format(m))
                .formatted(Formatting.RED), false);
        playSound(player, SoundEvents.ENTITY_WITHER_HURT, 0.4f, 0.6f);
        particles(player, ParticleTypes.LARGE_SMOKE, 30, 0.5, 0.02);
        title(player, Text.translatable("solyanka.karma.doom", format(m))
                        .formatted(Formatting.DARK_RED, Formatting.BOLD),
                Text.translatable("solyanka.karma.doom.sub").formatted(Formatting.RED),
                4, 30, 12);
    }

    /** 0.001× и ниже: «Карма» — самое худшее, что бывает в моде. */
    private static void curse(ServerPlayerEntity player, double m) {
        // То же правило в обратную сторону: на 0.001x наказывает механика
        // (своим провалом), а не общий «кармический» набор эффектов поверх неё.
        if (ConfigManager.get().getBool("balance.extremeEffects")) {
            hurtLater(player, m, 5.0);
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 15 * 20, 1, false, true, true));
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA, 12 * 20, 0, false, true, true));
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 20 * 20, 0, false, true, true));
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 10 * 20, 0, false, true, true));
        }
        player.sendMessage(Text.translatable("solyanka.karma.curse.chat", format(m))
                .formatted(Formatting.DARK_RED), false);
        playSound(player, SoundEvents.ENTITY_WITHER_HURT, 0.7f, 0.5f);
        particles(player, ParticleTypes.SOUL, 50, 0.8, 0.03);
        particles(player, ParticleTypes.ASH, 40, 0.9, 0.02);
        title(player, Text.translatable("solyanka.karma.curse", format(m))
                        .formatted(Formatting.DARK_RED, Formatting.BOLD, Formatting.OBFUSCATED),
                Text.translatable("solyanka.karma.curse.sub").formatted(Formatting.DARK_RED),
                6, 60, 20);
    }

    // ------------------------------------------------------------------
    // Вспомогательное
    // ------------------------------------------------------------------

    private static void playSound(ServerPlayerEntity player, SoundEvent sound, float volume, float pitch) {
        if (sound == null) {
            return;
        }
        player.playSound(sound, SoundCategory.PLAYERS, volume, pitch);
    }

    private static void particles(ServerPlayerEntity player, ParticleEffect effect,
                                  int count, double spread, double speed) {
        if (!(player.getWorld() instanceof ServerWorld world)) {
            return;
        }
        world.spawnParticles(effect, player.getX(), player.getY() + 1.0, player.getZ(),
                count, spread, spread, spread, speed);
    }

    private static void title(ServerPlayerEntity player, Text main, Text sub,
                              int fadeIn, int stay, int fadeOut) {
        if (player.networkHandler == null) {
            return;
        }
        player.networkHandler.sendPacket(new TitleFadeS2CPacket(fadeIn, stay, fadeOut));
        player.networkHandler.sendPacket(new SubtitleS2CPacket(sub));
        player.networkHandler.sendPacket(new TitleS2CPacket(main));
    }

    private static String format(double m) {
        return MultiplierRoll.format(m);
    }

    private static double cfgDouble(String key, double fallback) {
        return cfgAny(new String[]{key}, fallback);
    }

    /** Первый существующий ключ из списка (новое имя, затем старое). */
    private static double cfgAny(String[] keys, double fallback) {
        for (String key : keys) {
            if (ConfigManager.get().has(key)) {
                return ConfigManager.get().getDouble(key);
            }
        }
        return fallback;
    }
}
