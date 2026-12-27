package com.solyanka.enchant;

import com.solyanka.config.ConfigManager;
import com.solyanka.config.SolyankaConfig;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.text.MutableText;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Правила модуля A (безлимитные зачарования).
 *
 * Здесь собраны все обращения к конфигурации, чтобы миксины оставались
 * минимальными и не дублировали проверки.
 */
public final class EnchantLimits {

    /** Жёсткий предел NBT-тега lvl в ванильном формате (short). */
    public static final int VANILLA_NBT_LIMIT = 32767;

    private EnchantLimits() {
    }

    private static SolyankaConfig cfg() {
        return ConfigManager.get();
    }

    // ------------------------------------------------------------------
    // Уровни
    // ------------------------------------------------------------------

    /** Максимальный уровень зачарования согласно конфигу. */
    public static int maxLevel() {
        return Math.max(1, cfg().getInt("enchant.maxEnchantLevel"));
    }

    /** Режим experimental? */
    public static boolean experimental() {
        return "experimental".equalsIgnoreCase(cfg().getStr("enchant.mode"));
    }

    /** Привести уровень к допустимому диапазону. */
    public static int clampLevel(int level) {
        if (level < 0) {
            return 0;
        }
        return Math.min(level, maxLevel());
    }

    /** Уровень, до которого можно поднять значение без потери данных в NBT. */
    public static int nbtSafeLimit() {
        return Math.min(maxLevel(), VANILLA_NBT_LIMIT);
    }

    // ------------------------------------------------------------------
    // Наковальня
    // ------------------------------------------------------------------

    /** Разрешена ли любая стоимость операции в наковальне (A3). */
    public static boolean unlimitedAnvilCost() {
        return cfg().getInt("enchant.maxAnvilCost") >= 40;
    }

    /** Порог, после которого ванильная наковальня пишет «Too Expensive!». */
    public static int vanillaExpensiveThreshold() {
        return 40;
    }

    /** Режим объединения одинаковых чар: vanilla | sum. */
    public static boolean combineSum() {
        return "sum".equalsIgnoreCase(cfg().getStr("enchant.combineMode"));
    }

    /** Режим repair_cost: vanilla | flat | disabled. */
    public static String repairCostMode() {
        return cfg().getStr("enchant.repairCostMode").toLowerCase(java.util.Locale.ROOT);
    }

    /** Значение repair_cost в режиме flat. */
    public static int flatRepairCost() {
        return Math.max(0, cfg().getInt("enchant.repairCostFlatValue"));
    }

    /**
     * Значение repair_cost, которое должно быть у предмета после операции
     * (или -1, если нужно оставить ванильное поведение).
     */
    public static int repairCostOverride() {
        return switch (repairCostMode()) {
            case "flat" -> flatRepairCost();
            case "disabled" -> 0;
            default -> -1;
        };
    }

    // ------------------------------------------------------------------
    // Эффективные капы (A5)
    // ------------------------------------------------------------------

    /** Снятие эффективных капов включено? */
    public static boolean uncapEffects() {
        return cfg().getBool("enchant.uncapEffects");
    }

    /**
     * Предельное значение «очков защиты», которое учитывает формула
     * {@code DamageUtil.getInflictedDamage} (25 очков = 100% снижения).
     * Предохранитель: не более maxDamageReductionPercent (по умолчанию 95%).
     */
    public static float protectionLimit() {
        double percent = cfg().getDouble("enchant.maxDamageReductionPercent");
        if (percent <= 0.0 || percent > 100.0) {
            percent = 95.0;
        }
        return (float) (25.0 * percent / 100.0);
    }

    /** Ванильный предел очков защиты (80% снижения урона). */
    public static float vanillaProtectionLimit() {
        return 20.0f;
    }

    /** Показывать ли уровни > 10 арабскими цифрами (A4). */
    /** Разрешены ли несовместимые чары в наковальне (enchant.allowIncompatible). */
    public static boolean allowIncompatible() {
        return com.solyanka.config.ConfigManager.get().getBool("enchant.allowIncompatible");
    }

    /** Максимум снарядов мульти-выстрела (enchant.multishotMaxArrows). */
    public static int multishotMaxArrows() {
        return Math.max(3, com.solyanka.config.ConfigManager.get().getInt("enchant.multishotMaxArrows"));
    }

    public static boolean arabicNumerals() {
        return cfg().getBool("enchant.arabicNumerals");
    }

    // ------------------------------------------------------------------
    // Отображение (A4)
    // ------------------------------------------------------------------

    /**
     * Имя зачарования с корректным отображением больших уровней.
     *
     * Для уровней ≤ 10 используется ванильная логика (римские цифры),
     * для 11+ — арабские цифры, чтобы не появлялись сырые ключи
     * {@code enchantment.level.127}.
     */
    public static Text getName(Enchantment enchantment, int level) {
        MutableText text = Text.translatable(enchantment.getTranslationKey());
        text.formatted(enchantment.isCursed() ? Formatting.RED : Formatting.GRAY);
        if (level != 1 || enchantment.getMaxLevel() != 1) {
            if (level > 10 && arabicNumerals()) {
                text.append(ScreenTexts.SPACE).append(Text.literal(String.valueOf(level)));
            } else {
                text.append(ScreenTexts.SPACE).append(Text.translatable("enchantment.level." + level));
            }
        }
        return text;
    }
}
