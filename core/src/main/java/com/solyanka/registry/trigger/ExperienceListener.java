package com.solyanka.registry.trigger;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Триггер «игрок получает опыт» (C-07 орбы опыта, C-33 точило).
 */
public interface ExperienceListener {

    /** Источник опыта. */
    enum Source {
        ORB,
        GRINDSTONE,
        OTHER
    }

    /** @return новое количество опыта */
    int modifyExperience(ServerPlayerEntity player, Source source, int amount, double m);
}
