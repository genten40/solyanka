package com.solyanka.arrows;

import com.solyanka.api.ModuleRegistry;
import com.solyanka.api.SolyankaModule;
import com.solyanka.mechanics.ShootingMechanic;
import com.solyanka.registry.Mechanic;

import java.util.List;

/**
 * Модуль «Особые стрелы»: модуль F (самонаведение, взрыв, без новых предметов —
 * только флаги в данных сущности) и механика C-18 (залп веером).
 */
public final class ArrowsModule implements SolyankaModule {

    @Override
    public String id() {
        return "arrows";
    }

    @Override
    public String displayName() {
        return "Особые стрелы";
    }

    @Override
    public void onInitialize() {
        ModuleRegistry.register(this, List.<Mechanic>of(new ShootingMechanic()));
    }
}
