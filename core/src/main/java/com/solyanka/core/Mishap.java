package com.solyanka.core;

import com.solyanka.config.ConfigManager;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.Comparator;
import java.util.List;

/**
 * Провал механики — свой у каждой механики.
 *
 * <p>Раньше все неудачи сводились к одному «кармическому» разряду урона.
 * Это было неправильно: провал обязан быть <b>продолжением действия</b>.
 * Копал — затупилась кирка и блок устоял; стрелял — стрела вернулась в тебя;
 * лечился — зелье отравило; летел на элитрах — крыло порвалось; топил печь —
 * сгорел предмет; стриг овцу — затупились ножницы.
 *
 * <p>Класс даёт только «кирпичи» для таких провалов. Саму комбинацию собирает
 * каждая механика у себя — поэтому у C-01, C-16 и C-29 провалы разные, хотя
 * все три «портят инструмент».
 *
 * <p>Общий выключатель — {@code balance.mishaps}. Сила урона считается той же
 * формулой, что и «карма» ({@link Karma#damage}), но применяется только там,
 * где урон уместен по смыслу действия (падение, взрыв, укус, утопление).
 */
public final class Mishap {

    /**
     * Ступень провала — единый закон для всех механик.
     *
     * <p>Глубина провала измеряется порядками: {@code severity = −log10(m)}.
     * Ступени:
     * <ul>
     *   <li>{@link #SOFT} — 0.5…1: действие не удалось, потеря мелкая
     *       (единицы прочности, 1–2 HP, короткий эффект);</li>
     *   <li>{@link #MEDIUM} — 0.2…0.5: ощутимая потеря (предмет, 3–5 HP,
     *       эффект на 10–20 с, потеря полёта);</li>
     *   <li>{@link #HARD} — 0.01…0.2: серьёзный вред (10–20 HP, яд, слепота,
     *       поломка инструмента);</li>
     *   <li>{@link #CATASTROPHE} — 0.01 и ниже: разрушительно (20–40 HP —
     *       смерть без брони, инструмент в хлам, тьма).</li>
     * </ul>
     *
     * <p>Правило: <b>чем глубже ступень, тем больше позволено</b>. Механика
     * обязана спрашивать {@link #atLeast(double, Tier)}, а не сравнивать
     * числа сама — тогда «яд при 0.9» и «слепота при 0.95» невозможны.
     */
    public enum Tier {
        NONE,
        SOFT,
        MEDIUM,
        HARD,
        CATASTROPHE
    }

    /** Ступень провала для множителя. */
    public static Tier tier(double m) {
        if (m >= 1.0) {
            return Tier.NONE;
        }
        if (m >= 0.5) {
            return Tier.SOFT;
        }
        if (m >= 0.2) {
            return Tier.MEDIUM;
        }
        if (m > 0.01) {
            return Tier.HARD;
        }
        return Tier.CATASTROPHE;
    }

    /** Достиг ли провал указанной ступени. */
    public static boolean atLeast(double m, Tier wanted) {
        return tier(m).ordinal() >= wanted.ordinal();
    }

    /**
     * Защита от «двойного наказания»: одна и та же категория вреда
     * (износ, опыт, урон, эффект, предмет) применяется не чаще раза в тик.
     *
     * <p>Зачем: добыча с множителем дропа вызывала {@code scaleDrop} на каждый
     * предмет — 64 вызова за тик, и кирка сгорала мгновенно. Теперь на тик
     * приходится по одному наказанию каждой категории, а разные категории
     * (износ + слепота) по-прежнему работают вместе.
     */
    private static final java.util.Map<java.util.UUID, long[]> GATE_TICK = new java.util.HashMap<>();
    private static final java.util.Map<java.util.UUID, java.util.Set<String>> GATE_USED = new java.util.HashMap<>();

    private static boolean gate(ServerPlayerEntity player, String category) {
        long tick = player.getWorld().getTime();
        java.util.UUID uuid = player.getUuid();
        long[] last = GATE_TICK.get(uuid);
        if (last == null || last[0] != tick) {
            GATE_TICK.put(uuid, new long[]{tick});
            GATE_USED.put(uuid, new java.util.HashSet<>());
        }
        java.util.Set<String> used = GATE_USED.computeIfAbsent(uuid, key -> new java.util.HashSet<>());
        if (!used.add(category)) {
            return false;
        }
        if (GATE_TICK.size() > 512) {
            GATE_TICK.clear();
            GATE_USED.clear();
        }
        return true;
    }

    /** Забыть состояние защиты (выход игрока). */
    public static void forget(java.util.UUID uuid) {
        if (uuid != null) {
            GATE_TICK.remove(uuid);
            GATE_USED.remove(uuid);
        }
    }

    private Mishap() {
    }

    /** Включены ли уникальные провалы механик. */
    public static boolean on() {
        return ConfigManager.get().getBool("balance.mishaps");
    }

    /** Игрок вообще может пострадать (жив, не креатив/наблюдатель). */
    public static boolean vulnerable(ServerPlayerEntity player) {
        return player != null && player.isAlive()
                && !player.isCreative() && !player.isSpectator();
    }

    // ------------------------------------------------------------------
    // Урон из конкретного источника
    // ------------------------------------------------------------------

    /** Урон от конкретного источника (падение, взрыв, укус, утопление…). */
    public static float damage(ServerPlayerEntity player, double m, double base, DamageSource source) {
        if (!on() || !vulnerable(player) || source == null) {
            return 0.0f;
        }
        if (!gate(player, "damage")) {
            return 0.0f;
        }
        float amount = Karma.damage(m, base);
        if (amount < 0.5f) {
            return 0.0f;
        }
        RollContext.runInternal(() -> player.damage(source, amount));
        return amount;
    }

    /** Урон «магией» — когда источник по смыслу не важен (порез, ожог искрой). */
    public static float damage(ServerPlayerEntity player, double m, double base) {
        if (!(player.getWorld() instanceof ServerWorld world)) {
            return 0.0f;
        }
        return damage(player, m, base, world.getDamageSources().magic());
    }

    /** Укус/удар существа: урон помечается как атака этого моба. */
    public static float bite(ServerPlayerEntity player, LivingEntity attacker, double m, double base) {
        if (!(player.getWorld() instanceof ServerWorld world) || attacker == null) {
            return 0.0f;
        }
        return damage(player, m, base, world.getDamageSources().mobAttack(attacker));
    }

    /** Огонь на N секунд (2 → 8 в зависимости от глубины провала). */
    public static void setOnFire(ServerPlayerEntity player, double m) {
        if (!on() || !vulnerable(player) || !gate(player, "fire")) {
            return;
        }
        int seconds = (int) Math.min(8, 2 + Math.round(Karma.severity(m) * 2.0));
        player.setOnFireFor(seconds);
    }

    // ------------------------------------------------------------------
    // Инструмент и предметы
    // ------------------------------------------------------------------

    /**
     * Износ инструмента в руке. Чем глубже провал, тем больше прочности
     * съедает неудача. Предмет может сломаться — это нормальный исход.
     */
    public static void wearMainHand(ServerPlayerEntity player, double m, double base) {
        if (!on() || !vulnerable(player) || !gate(player, "wear:mainhand")) {
            return;
        }
        wearStack(player, player.getMainHandStack(), m, base);
    }

    /** Износ предмета в конкретном слоте (элитра — CHEST). */
    public static void wear(ServerPlayerEntity player, EquipmentSlot slot, double m, double base) {
        if (!on() || !vulnerable(player) || !gate(player, "wear:" + slot.getName())) {
            return;
        }
        wearStack(player, player.getEquippedStack(slot), m, base);
    }

    private static void wearStack(ServerPlayerEntity player, ItemStack stack, double m, double base) {
        if (stack == null || stack.isEmpty() || !stack.isDamageable()) {
            return;
        }
        double severity = Karma.severity(m);
        int wear = (int) Math.max(1, Math.round(base * (1.0 + severity * 2.0)));
        int max = stack.getMaxDamage();
        int damage = stack.getDamage() + wear;
        if (damage >= max - 1) {
            // Инструмент не выдержал.
            if (!player.getAbilities().creativeMode) {
                stack.decrement(1);
            }
            player.getInventory().markDirty();
            sound(player, SoundEvents.ENTITY_ITEM_BREAK, 0.9f, 1.0f);
            return;
        }
        stack.setDamage(damage);
        player.getInventory().markDirty();
        sound(player, SoundEvents.ENTITY_ITEM_BREAK, 0.35f, 1.6f);
    }

    /** Инструмент в руке разлетается в хлам (катастрофа у копания). */
    public static void breakMainHand(ServerPlayerEntity player) {
        if (!on() || !vulnerable(player) || !gate(player, "break")) {
            return;
        }
        ItemStack stack = player.getMainHandStack();
        if (stack == null || stack.isEmpty() || !stack.isDamageable()) {
            return;
        }
        if (!player.getAbilities().creativeMode) {
            stack.decrement(1);
        }
        player.getInventory().markDirty();
        sound(player, SoundEvents.ENTITY_ITEM_BREAK, 1.0f, 0.8f);
    }

    /** Выбить воздух из лёгких: доля зависит от глубины провала. */
    public static void stealAir(ServerPlayerEntity player, double m) {
        if (!on() || !vulnerable(player) || !gate(player, "air")) {
            return;
        }
        double severity = Karma.severity(m);
        int loss = (int) Math.round(60 + severity * 60);
        player.setAir(Math.max(0, player.getAir() - loss));
    }

    /** Выбить предмет из рук (щит, оружие). */
    public static void disarm(ServerPlayerEntity player) {
        if (!on() || !vulnerable(player)) {
            return;
        }
        if (!player.getMainHandStack().isEmpty()) {
            player.dropSelectedItem(true);
            sound(player, SoundEvents.ENTITY_ITEM_BREAK, 0.8f, 0.9f);
        }
    }

    /** Потратить/испортить один предмет из инвентаря (материалы крафта, мука). */
    public static void spoilOne(ServerPlayerEntity player, ItemStack stack) {
        if (!on() || stack == null || stack.isEmpty() || player.getAbilities().creativeMode
                || !gate(player, "item")) {
            return;
        }
        stack.decrement(1);
        player.getInventory().markDirty();
    }

    // ------------------------------------------------------------------
    // Опыт
    // ------------------------------------------------------------------

    /** Опыт «утекает»: часть текущего уровня сгорает. */
    public static void loseExperience(ServerPlayerEntity player, double m, double base) {
        if (!on() || !vulnerable(player) || !gate(player, "xp")) {
            return;
        }
        int points = (int) Math.min(base * (1.0 + Karma.severity(m)), player.totalExperience);
        if (points <= 0) {
            return;
        }
        player.addExperience(-points);
        sound(player, SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.4f, 0.5f);
    }

    // ------------------------------------------------------------------
    // Эффекты, движение, вид
    // ------------------------------------------------------------------

    /** Негативный эффект, длительность растёт с глубиной провала. */
    public static void effect(ServerPlayerEntity player, StatusEffect effect, double m,
                              int baseTicks, int amplifier) {
        if (!on() || !vulnerable(player) || effect == null) {
            return;
        }
        // Гейт по конкретному эффекту: голод и тошнота в одном тике — разные
        // наказания, а два раза один и тот же эффект — уже двойное.
        if (!gate(player, "effect:" + effect.getTranslationKey())) {
            return;
        }
        int ticks = (int) Math.min(baseTicks * 4L, Math.round(baseTicks * (1.0 + Karma.severity(m) * 0.6)));
        player.addStatusEffect(new StatusEffectInstance(effect, Math.max(20, ticks), amplifier,
                false, true, true));
    }

    /** Спотыкание/рывок: толчок в случайную сторону. */
    public static void stumble(ServerPlayerEntity player, double strength) {
        if (!on() || !vulnerable(player) || strength <= 0.0) {
            return;
        }
        double angle = player.getRandom().nextDouble() * Math.PI * 2.0;
        Vec3d push = new Vec3d(Math.cos(angle) * strength, 0.15, Math.sin(angle) * strength);
        player.addVelocity(push.x, push.y, push.z);
        player.velocityModified = true;
    }

    /** Частицы у игрока (пыль, дым, души). */
    public static void particles(ServerPlayerEntity player, ParticleEffect effect, int count) {
        if (!(player.getWorld() instanceof ServerWorld world) || effect == null) {
            return;
        }
        world.spawnParticles(effect, player.getX(), player.getY() + 1.0, player.getZ(),
                count, 0.6, 0.6, 0.6, 0.02);
    }

    /** Пыль в лицо — частый провал у «земляных» механик. */
    public static void dust(ServerPlayerEntity player) {
        particles(player, ParticleTypes.ASH, 12);
    }

    /** Звук рядом с игроком. */
    public static void sound(ServerPlayerEntity player, SoundEvent sound, float volume, float pitch) {
        if (sound == null || player == null) {
            return;
        }
        player.playSound(sound, SoundCategory.PLAYERS, volume, pitch);
    }

    // ------------------------------------------------------------------
    // Животные рядом (C-10, C-29, C-32)
    // ------------------------------------------------------------------

    /** Ближайшее живое животное в радиусе (кто и «отвечает» на неудачу). */
    public static <T extends LivingEntity> T nearest(ServerPlayerEntity player, Class<T> type, double radius) {
        if (!(player.getWorld() instanceof ServerWorld world)) {
            return null;
        }
        List<T> found = world.getEntitiesByClass(type, player.getBoundingBox().expand(radius), LivingEntity::isAlive);
        return found.stream()
                .min(Comparator.comparingDouble(entity -> entity.squaredDistanceTo(player)))
                .orElse(null);
    }
}
