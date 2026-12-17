package com.solyanka.registry;

import com.solyanka.mechanics.AnvilRepairMechanic;
import com.solyanka.mechanics.BlockDropMechanic;
import com.solyanka.mechanics.BoneMealMechanic;
import com.solyanka.mechanics.BreedingMechanic;
import com.solyanka.mechanics.BucketMechanic;
import com.solyanka.mechanics.CombatMechanic;
import com.solyanka.mechanics.CraftingMechanic;
import com.solyanka.mechanics.CritMechanic;
import com.solyanka.mechanics.ElytraMechanic;
import com.solyanka.mechanics.EnchantingMechanic;
import com.solyanka.mechanics.ExperienceMechanic;
import com.solyanka.mechanics.ExplosionMechanic;
import com.solyanka.mechanics.FallMechanic;
import com.solyanka.mechanics.FishingMechanic;
import com.solyanka.mechanics.FoodMechanic;
import com.solyanka.mechanics.FurnaceMechanic;
import com.solyanka.mechanics.GrindstoneMechanic;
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
import com.solyanka.mechanics.ShieldMechanic;
import com.solyanka.mechanics.ShootingMechanic;
import com.solyanka.mechanics.SleepMechanic;
import com.solyanka.mechanics.SwimMechanic;
import com.solyanka.mechanics.TamingMechanic;
import com.solyanka.mechanics.TeleportMechanic;
import com.solyanka.mechanics.TradingMechanic;

/**
 * Регистрация всех 35 механик модуля C.
 *
 * Единственное место, которое нужно править при добавлении новой механики
 * (ТЗ: «Реестр механик должен позволять добавлять новые функции путем
 * создания одного нового класса»).
 */
public final class MechanicBootstrap {

    private MechanicBootstrap() {
    }

    /** Зарегистрировать все механики (вызывается из {@code SolyankaMod}). */
    public static void registerAll() {
        MechanicRegistry.clearRuntimeOverrides();
        MechanicRegistry.register(new MiningMechanic());
        MechanicRegistry.register(new BlockDropMechanic());
        MechanicRegistry.register(new CombatMechanic());
        MechanicRegistry.register(new FallMechanic());
        MechanicRegistry.register(new PlaceMechanic());
        MechanicRegistry.register(new SwimMechanic());
        MechanicRegistry.register(new ExperienceMechanic());
        MechanicRegistry.register(new MobLootMechanic());
        MechanicRegistry.register(new PlantGrowthMechanic());
        MechanicRegistry.register(new BreedingMechanic());
        MechanicRegistry.register(new PotionMechanic());
        MechanicRegistry.register(new MiningSpeedMechanic());
        MechanicRegistry.register(new CritMechanic());
        MechanicRegistry.register(new CraftingMechanic());
        MechanicRegistry.register(new FurnaceMechanic());
        MechanicRegistry.register(new FishingMechanic());
        MechanicRegistry.register(new FoodMechanic());
        MechanicRegistry.register(new ShootingMechanic());
        MechanicRegistry.register(new ExplosionMechanic());
        MechanicRegistry.register(new ShieldMechanic());
        MechanicRegistry.register(new HealingMechanic());
        MechanicRegistry.register(new TradingMechanic());
        MechanicRegistry.register(new TeleportMechanic());
        MechanicRegistry.register(new EnchantingMechanic());
        MechanicRegistry.register(new AnvilRepairMechanic());
        MechanicRegistry.register(new ElytraMechanic());
        MechanicRegistry.register(new JumpMechanic());
        MechanicRegistry.register(new MovementMechanic());
        MechanicRegistry.register(new ShearingMechanic());
        MechanicRegistry.register(new BoneMealMechanic());
        MechanicRegistry.register(new BucketMechanic());
        MechanicRegistry.register(new TamingMechanic());
        MechanicRegistry.register(new GrindstoneMechanic());
        MechanicRegistry.register(new IncomingDamageMechanic());
        MechanicRegistry.register(new SleepMechanic());
    }
}
