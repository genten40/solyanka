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
 * Единственное место, где игрок видит выпавший множитель.
 *
 * <p>Три уровня читаемости:
 * <ol>
 *   <li><b>Ступень.</b> Перед названием механики стоит значок ступени провала
 *       ({@link Mishap#tier(double)}): {@code ·} — мелочь, {@code ▲} — ощутимо,
 *       {@code ▲▲} — тяжело, {@code ☠} — катастрофа. Иначе ×0.5 и ×0.0001
 *       выглядят одинаково «красненько», а это разные вещи.</li>
 *   <li><b>Что именно случилось.</b> Для каждого провала свой текст
 *       ({@code solyanka.fail.<механика>}) — игрок понимает, за что ему это.</li>
 *   <li><b>Ничего не теряется.</b> Если в одном тике сработало несколько
 *       механик, строки склеиваются в одну через «|», а не затирают друг
 *       друга троттлингом. Редкие события (миф/спектакль/проклятие/гибель)
 *       дополнительно уходят в чат — их можно перечитать.</li>
 * </ol>
 *
 * <p>Своего звука у провала нет при m == 1 — там поведение полностью ванильное.
 */
public final class ActionbarNotifier {

    /** Разделитель между событиями одного тика. */
    private static final Text SEP = Text.literal("  |  ").formatted(Formatting.DARK_GRAY);

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    /** События, накопленные в текущем тике (склеиваются перед показом). */
    private static final class Pending {
        private final ServerPlayerEntity player;
        private final long tick;
        private final MutableText text;
        private double primary;
        private String primaryMechanic;
        private int count;

        private Pending(ServerPlayerEntity player, long tick, MutableText text,
                        double primary, String primaryMechanic) {
            this.player = player;
            this.tick = tick;
            this.text = text;
            this.primary = primary;
            this.primaryMechanic = primaryMechanic;
            this.count = 1;
        }
    }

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
        long tick = player.getWorld().getTime();
        MutableText line = compose(mechanicId, m);

        Pending pending = PENDING.get(player.getUuid());
        if (pending != null && pending.tick == tick && !pending.player.isRemoved()) {
            // Один тик — одна строка: не теряем события, а собираем их.
            pending.text.append(SEP).append(line);
            pending.count++;
            if (significance(m) > significance(pending.primary)) {
                pending.primary = m;
                pending.primaryMechanic = mechanicId;
            }
            return;
        }

        Pending fresh = new Pending(player, tick, Text.empty().append(line), m, mechanicId);
        PENDING.put(player.getUuid(), fresh);
        // Показываем в конце этого же тика: к этому моменту все механики
        // действия уже отработали и строка собрана целиком.
        TickQueue.submit(() -> flush(fresh));
    }

    private static void flush(Pending pending) {
        if (pending == null || pending.player.isRemoved()
                || pending.player.networkHandler == null) {
            return;
        }
        if (PENDING.get(pending.player.getUuid()) == pending) {
            PENDING.remove(pending.player.getUuid());
        }
        if (ConfigManager.get().getBool("multiplier.messages")) {
            boolean single = pending.count == 1;
            boolean sent = single && SolyankaNetworking.sendMultiplier(pending.player,
                    pending.primary, pending.primaryMechanic);
            if (!sent) {
                // Несколько событий или ванильный клиент — шлём готовую строку.
                pending.player.sendMessage(pending.text, true);
            }
        }
        if (ConfigManager.get().getBool("multiplier.sounds")) {
            playSound(pending.player, pending.primary);
        }
    }

    /** Строка события: значок ступени + множитель + механика + свой провал. */
    private static MutableText compose(String mechanicId, double m) {
        MutableText text = Text.empty();
        if (m < 1.0) {
            text.append(stepMark(m)).append(tierWord(m));
        }
        text.append(Text.literal(MultiplierRoll.format(m)).formatted(colorFor(m), Formatting.BOLD))
                .append(Text.literal(" "))
                .append(mechanicName(mechanicId).copy().formatted(Formatting.DARK_GRAY));
        if (m < 1.0) {
            text.append(Text.literal(" — ").formatted(Formatting.DARK_GRAY))
                    .append(failureText(mechanicId).copy().formatted(Formatting.DARK_RED));
        }
        return text;
    }

    /** Значок ступени провала: чем тяжелее, тем заметнее. */
    public static MutableText stepMark(double m) {
        if (m >= 1.0) {
            return Text.empty();
        }
        return switch (Mishap.tier(m)) {
            case SOFT -> Text.literal("· ").formatted(Formatting.GRAY);
            case MEDIUM -> Text.literal("▲ ").formatted(Formatting.RED);
            case HARD -> Text.literal("▲▲ ").formatted(Formatting.DARK_RED, Formatting.BOLD);
            case CATASTROPHE, NONE -> Text.literal("☠ ").formatted(Formatting.DARK_RED, Formatting.BOLD);
        };
    }

    /**
     * Слово-ступень на экране. Показывается только там, где последствия
     * серьёзные («тяжело», «катастрофа»): на мелочи хватает значка, иначе
     * строка Actionbar не влезает в экран.
     */
    public static MutableText tierWord(double m) {
        if (m >= 1.0) {
            return Text.empty();
        }
        return switch (Mishap.tier(m)) {
            case HARD -> Text.translatable("solyanka.tier.hard").append(" ")
                    .formatted(Formatting.DARK_RED);
            case CATASTROPHE, NONE -> Text.translatable("solyanka.tier.catastrophe").append(" ")
                    .formatted(Formatting.DARK_PURPLE);
            default -> Text.empty();
        };
    }

    /** Насколько событие «громкое» — используется при склейке строк в один тик. */
    private static double significance(double m) {
        return Math.abs(Math.log10(Math.max(1e-9, m)));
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
            return switch (Mishap.tier(m)) {
                case SOFT -> Formatting.YELLOW;
                case MEDIUM -> Formatting.RED;
                case HARD -> Formatting.DARK_RED;
                case CATASTROPHE, NONE -> Formatting.DARK_PURPLE;
            };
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

    /** Звук по ступени: провал — глухой удар, чем глубже, тем ниже и громче. */
    private static void playSound(ServerPlayerEntity player, double m) {
        SoundEvent sound;
        float pitch;
        float volume = 0.45f;
        if (m < 1.0) {
            switch (Mishap.tier(m)) {
                case SOFT -> {
                    sound = SoundEvents.BLOCK_NOTE_BLOCK_BASS.value();
                    pitch = 0.9f;
                    volume = 0.3f;
                }
                case MEDIUM -> {
                    sound = SoundEvents.BLOCK_NOTE_BLOCK_BASS.value();
                    pitch = 0.7f;
                }
                case HARD -> {
                    sound = SoundEvents.ENTITY_ITEM_BREAK;
                    pitch = 0.9f;
                }
                default -> {
                    sound = SoundEvents.ENTITY_WITHER_HURT;
                    pitch = 0.6f;
                }
            }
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
        PENDING.clear();
    }
}
