package com.solyanka.multipliers;

import com.solyanka.api.ModuleRegistry;
import com.solyanka.api.SolyankaModule;
import com.solyanka.registry.Mechanic;
import com.solyanka.mechanics.BlockDropMechanic;
import com.solyanka.mechanics.BoneMealMechanic;
import com.solyanka.mechanics.BreedingMechanic;
import com.solyanka.mechanics.BucketMechanic;
import com.solyanka.mechanics.CombatMechanic;
import com.solyanka.mechanics.CraftingMechanic;
import com.solyanka.mechanics.CritMechanic;
import com.solyanka.mechanics.ElytraMechanic;
import com.solyanka.mechanics.ExperienceMechanic;
import com.solyanka.mechanics.ExplosionMechanic;
import com.solyanka.mechanics.FallMechanic;
import com.solyanka.mechanics.FishingMechanic;
import com.solyanka.mechanics.FoodMechanic;
import com.solyanka.mechanics.FurnaceMechanic;
import com.solyanka.mechanics.HealingMechanic;
import com.solyanka.mechanics.IncomingDamageMechanic;
import com.solyanka.mechanics.JumpMechanic;
import com.solyanka.mechanics.MiningMechanic;
import com.solyanka.mechanics.MiningSpeedMechanic;
import com.solyanka.mechanics.MobLootMechanic;
import com.solyanka.mechanics.MovementMechanic;
import com.solyanka.mechanics.PlaceMechanic;
import com.solyanka.mechanics.PlantGrowthMechanic;
import com.solyanka.mechanics.PotionMechanic;
import com.solyanka.mechanics.ShearingMechanic;
import com.solyanka.mechanics.ShootingMechanic;
import com.solyanka.mechanics.ShieldMechanic;
import com.solyanka.mechanics.SleepMechanic;
import com.solyanka.mechanics.SwimMechanic;
import com.solyanka.mechanics.TamingMechanic;
import com.solyanka.mechanics.TeleportMechanic;
import com.solyanka.mechanics.TradingMechanic;

import java.util.List;

/**
 * Модуль «Множители»: механики C-01…C-35 (кроме зачарования, стрел и умных мобов).
 *
 * <p>Ставится поверх ядра Solyanka. Свои миксины модуль подключает сам
 * (см. {@code solyanka_multipliers.mixins.json}), поэтому без этого мода игра
 * не получает ни одной лишней правки ванильных классов.
 */
public final class MultipliersModule implements SolyankaModule {

    @Override
    public String id() {
        return "multipliers";
    }

    @Override
    public String displayName() {
        return "Множители";
    }

    @Override
    public void onInitialize() {
        ModuleRegistry.register(this, List.<Mechanic>of(
                new BlockDropMechanic(),
                new BoneMealMechanic(),
                new BreedingMechanic(),
                new BucketMechanic(),
                new CombatMechanic(),
                new CraftingMechanic(),
                new CritMechanic(),
                new ElytraMechanic(),
                new ExperienceMechanic(),
                new ExplosionMechanic(),
                new FallMechanic(),
                new FishingMechanic(),
                new FoodMechanic(),
                new FurnaceMechanic(),
                new HealingMechanic(),
                new IncomingDamageMechanic(),
                new JumpMechanic(),
                new MiningMechanic(),
                new MiningSpeedMechanic(),
                new MobLootMechanic(),
                new MovementMechanic(),
                new PlaceMechanic(),
                new PlantGrowthMechanic(),
                new PotionMechanic(),
                new ShearingMechanic(),
                new ShieldMechanic(),
                new ShootingMechanic(),
                new SleepMechanic(),
                new SwimMechanic(),
                new TamingMechanic(),
                new TeleportMechanic(),
                new TradingMechanic()
        ));
    }
}
