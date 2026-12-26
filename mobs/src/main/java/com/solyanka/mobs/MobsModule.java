package com.solyanka.mobs;

import com.solyanka.api.ModuleRegistry;
import com.solyanka.api.SolyankaModule;
import com.solyanka.registry.Mechanic;
import com.solyanka.smart.SmartBrain;
import net.minecraft.server.world.ServerWorld;

import java.util.List;

/**
 * Модуль «Умные мобы»: модуль E (память цели, упреждение, тактики, варианты зомби,
 * паутина, кража кровати, эндермен в лодке, крипер-подкрадывание, ведьма-лекарь).
 *
 * <p>Своих механик реестра не имеет — вся логика в тике «мозга» и миксинах мобов.
 */
public final class MobsModule implements SolyankaModule {

    @Override
    public String id() {
        return "mobs";
    }

    @Override
    public String displayName() {
        return "Умные мобы";
    }

    @Override
    public void onInitialize() {
        ModuleRegistry.register(this, List.<Mechanic>of());
    }

    @Override
    public void onServerTick(ServerWorld world) {
        if (SmartBrain.enabled()) {
            SmartBrain.tick(world);
        }
    }

    @Override
    public void onServerStopped() {
        SmartBrain.reset();
    }
}
