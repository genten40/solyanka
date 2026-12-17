package com.solyanka.net;

import com.solyanka.SolyankaMod;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/**
 * Сетевая синхронизация сервер → клиент (ТЗ, раздел «Сетевая синхронизация»).
 *
 * Канал {@code solyanka:multiplier} передаёт клиенту информацию о выпавшем
 * множителе, чтобы модифицированный клиент мог отрисовать цветной HUD-эффект.
 *
 * Важно: вся игровая логика выполняется на сервере. Если у клиента нет мода
 * (ванильный клиент или клиент без Solyanka), сервер автоматически откатывается
 * на штатный Actionbar через {@code ServerPlayerEntity.sendMessage(text, true)},
 * поэтому мод полностью работоспособен и без клиентской части.
 */
public final class SolyankaNetworking {

    /** Канал S2C с информацией о множителе. */
    public static final Identifier MULTIPLIER_CHANNEL = new Identifier("solyanka", "multiplier");

    private SolyankaNetworking() {
    }

    /** Регистрация серверных обработчиков (вызывается из SolyankaMod#onInitialize). */
    public static void initServer() {
        // Входящих C2S-пакетов мод не использует: логика целиком на сервере.
        SolyankaMod.LOGGER.debug("[Solyanka] Сетевой канал {} зарегистрирован (S2C)", MULTIPLIER_CHANNEL);
    }

    /**
     * Отправить клиенту информацию о множителе.
     *
     * @return true, если пакет был отправлен (клиент поддерживает канал)
     */
    public static boolean sendMultiplier(ServerPlayerEntity player, double multiplier, String mechanicId) {
        if (player == null || player.networkHandler == null) {
            return false;
        }
        if (!ServerPlayNetworking.canSend(player, MULTIPLIER_CHANNEL)) {
            return false;
        }
        PacketByteBuf buf = new PacketByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            buf.writeDouble(multiplier);
            buf.writeString(mechanicId, 64);
            ServerPlayNetworking.send(player, MULTIPLIER_CHANNEL, buf);
            return true;
        } catch (RuntimeException ex) {
            SolyankaMod.LOGGER.warn("[Solyanka] Не удалось отправить пакет множителя: {}", ex.toString());
            return false;
        }
    }
}
