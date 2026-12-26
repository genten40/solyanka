package com.solyanka.enchant;

import com.solyanka.api.ModuleRegistry;
import com.solyanka.api.SolyankaModule;
import com.solyanka.mechanics.AnvilRepairMechanic;
import com.solyanka.mechanics.EnchantingMechanic;
import com.solyanka.mechanics.GrindstoneMechanic;
import com.solyanka.registry.Mechanic;

import java.util.List;

/**
 * Модуль «Зачарования»: модуль A целиком (снятие лимитов, наковальня, repair_cost,
 * sum-объединение, арабские цифры, капы Lure/Quick Charge) и механики C-24, C-25, C-33.
 */
public final class EnchantModule implements SolyankaModule {

    @Override
    public String id() {
        return "enchant";
    }

    @Override
    public String displayName() {
        return "Зачарования";
    }

    @Override
    public void onInitialize() {
        ModuleRegistry.register(this, List.<Mechanic>of(
                new EnchantingMechanic(),
                new AnvilRepairMechanic(),
                new GrindstoneMechanic()
        ));
    }
}
