package com.solyanka.util;

import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Мелкие помощники для текста с §-кодами: Brigadier и Actionbar требуют
 * {@link Text}, а конфигурируемые сообщения удобнее держать строками.
 */
public final class SolyankaText {

    private SolyankaText() {
    }

    /** Преобразовать строку с §-кодами в {@link Text}. */
    public static MutableText of(String legacy) {
        return Text.literal(legacy).formatted(Formatting.WHITE);
    }

    /** Текст заданного цвета. */
    public static MutableText colored(String value, Formatting formatting) {
        return Text.literal(value).setStyle(Style.EMPTY.withColor(formatting));
    }
}
