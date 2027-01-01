package com.solyanka.registry.trigger;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Триггер «формируется дроп» (C-02, C-08, C-16, C-29).
 *
 * Возвращает дополнительный коэффициент к количеству предметов. Итоговый
 * коэффициент всех механик применяется через {@code LootScale}.
 */
public interface DropListener {

    /** Источник дропа. */
    enum Source {
        BLOCK,
        MOB,
        FISHING,
        SHEARING
    }

    /**
     * @return коэффициент (1.0 — не вмешиваться)
     */
    double scaleDrop(ServerPlayerEntity player, Source source, double m);

    /**
     * Касается ли механику этот источник дропа. Если нет — бросок кубика
     * НЕ делается, иначе игрок видел «иксы рыбалки», ломая блок.
     */
    default boolean supports(Source source) {
        return true;
    }
}
