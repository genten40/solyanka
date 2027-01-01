package com.solyanka.core;

import com.solyanka.net.SolyankaNetworking;
import com.solyanka.config.ConfigManager;
import com.solyanka.registry.Mechanic;
import com.solyanka.registry.MechanicRegistry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Уведомление игрока о выпавшем множителе (B2): текст в Actionbar + звук.
 *
 * Цвет и звук зависят от тира множителя (см. {@link MultiplierRoll#tierOf(double)}).
 * При m == 1.0 уведомление не показывается вообще — поведение полностью ванильное.
 *
 * Канал доставки:
 *  - если клиент поддерживает {@code solyanka:multiplier} — отправляется пакет,
 *    клиент рисует сообщение сам (цветной HUD);
 *  - иначе (ванильный клиент) — штатный Actionbar через sendMessage(text, true).
 */
public final class ActionbarNotifier {

    /** Минимальный интервал между двумя сообщениями одному игроку (в тиках). */
    private static final int MIN_INTERVAL_TICKS = 2;

    private static final Map<UUID, Long> LAST_NOTIFY_TICK = new HashMap<>();

    private ActionbarNotifier() {
    }

    public static void notify(ServerPlayerEntity player, String mechanicId, double m) {
        if (player == null || m == 1.0) {
            return;
        }
        if (!ConfigManager.get().getBool("multiplier.messages")
                && !ConfigManager.get().getBool("multiplier.sounds")) {
            return;
        }
        if (isThrottled(player)) {
            return;
        }
        Formatting color = colorFor(m);
        MutableText text = Text.empty()
                .append(Text.literal(MultiplierRoll.format(m)).formatted(color, Formatting.BOLD))
                .append(Text.literal(" "))
                .append(mechanicName(mechanicId).copy().formatted(Formatting.DARK_GRAY));
        if (m < 1.0) {
            // У каждой механики свой провал — игрок видит, что именно случилось.
            text.append(Text.literal(" — ").formatted(Formatting.DARK_GRAY))
                    .append(failureText(mechanicId).copy().formatted(Formatting.DARK_RED));
        }

        boolean sent = false;
        if (ConfigManager.get().getBool("multiplier.messages")) {
            sent = SolyankaNetworking.sendMultiplier(player, m, mechanicId);
            if (!sent) {
                // Клиент без мода — обычный Actionbar, всё равно видит множитель.
                player.sendMessage(text, true);
            }
        }
        if (ConfigManager.get().getBool("multiplier.sounds")) {
            playSound(player, m);
        }
    }

    private static boolean isThrottled(ServerPlayerEntity player) {
        long tick = player.getWorld().getTime();
        Long last = LAST_NOTIFY_TICK.get(player.getUuid());
        if (last != null && tick - last < MIN_INTERVAL_TICKS) {
            return true;
        }
        LAST_NOTIFY_TICK.put(player.getUuid(), tick);
        if (LAST_NOTIFY_TICK.size() > 512) {
            LAST_NOTIFY_TICK.clear();
        }
        return false;
    }

    /** Что случилось при провале именно этой механики (solyanka.fail.<key>). */
    public static Text failureText(String mechanicId) {
        Mechanic mechanic = MechanicRegistry.byId(mechanicId);
        if (mechanic == null) {
            return Text.literal("не повезло");
        }
        return Text.translatable("solyanka.fail." + mechanic.configName());
    }

    /** Название механики из языковых файлов (solyanka.mechanic.<key>). */
    public static Text mechanicName(String mechanicId) {
        Mechanic mechanic = MechanicRegistry.byId(mechanicId);
        if (mechanic == null) {
            return Text.literal(mechanicId);
        }
        return Text.translatable("solyanka.mechanic." + mechanic.configName());
    }

    /** Цвет текста по тиру множителя. */
    public static Formatting colorFor(double m) {
        if (m < 1.0) {
            // Неудача — приглушённо-красный.
            return m < 0.2 ? Formatting.DARK_RED : Formatting.RED;
        }
        return switch (MultiplierRoll.tierOf(m)) {
            case NORMAL -> Formatting.WHITE;
            case MINOR -> Formatting.GRAY;
            case NOTABLE -> Formatting.YELLOW;
            case RARE -> Formatting.GOLD;
            case EPIC -> Formatting.AQUA;
            case LEGENDARY -> Formatting.LIGHT_PURPLE;
            case MYTHIC -> Formatting.DARK_PURPLE;
        };
    }

    /** Звук по тиру: чем выше тир, тем заметнее звук. */
    private static void playSound(ServerPlayerEntity player, double m) {
        SoundEvent sound;
        float pitch;
        float volume = 0.45f;
        if (m < 1.0) {
            sound = m < 0.2 ? SoundEvents.ENTITY_ITEM_BREAK : SoundEvents.BLOCK_NOTE_BLOCK_BASS.value();
            pitch = 0.8f;
        } else {
            switch (MultiplierRoll.tierOf(m)) {
                case MINOR -> {
                    sound = SoundEvents.BLOCK_NOTE_BLOCK_HAT.value();
                    pitch = 1.6f;
                    volume = 0.25f;
                }
                case NOTABLE -> {
                    sound = SoundEvents.BLOCK_NOTE_BLOCK_PLING.value();
                    pitch = 1.2f;
                }
                case RARE -> {
                    sound = SoundEvents.BLOCK_NOTE_BLOCK_BELL.value();
                    pitch = 1.0f;
                }
                case EPIC -> {
                    sound = SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME;
                    pitch = 1.0f;
                }
                case LEGENDARY -> {
                    sound = SoundEvents.ENTITY_PLAYER_LEVELUP;
                    pitch = 1.1f;
                    volume = 0.35f;
                }
                case MYTHIC -> {
                    sound = SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
                    pitch = 1.0f;
                    volume = 0.4f;
                }
                default -> {
                    sound = SoundEvents.BLOCK_NOTE_BLOCK_PLING.value();
                    pitch = 1.0f;
                    volume = 0.2f;
                }
            }
        }
        player.playSound(sound, SoundCategory.PLAYERS, volume, pitch);
    }

    /** Очистка состояния при остановке сервера. */
    public static void reset() {
        LAST_NOTIFY_TICK.clear();
    }
}
