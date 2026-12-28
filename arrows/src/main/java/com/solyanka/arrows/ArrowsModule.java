package com.solyanka.arrows;

import com.solyanka.api.ModuleRegistry;
import com.solyanka.api.SolyankaModule;
import com.solyanka.registry.Mechanic;

import java.util.List;

/**
 * Модуль «Стрелы» — новые ТИПЫ стрел (предметы): взрывная, самонаводящаяся,
 * мультистрел, с крафтом и объединением свойств.
 *
 * <p>Важно про границы модов:
 * <ul>
 *   <li><b>Иксы</b> (мод multipliers) — меняют поведение обычной ванильной
 *       стрельбы игрока: урон и веер по множителю (C-18). Живёт там же.</li>
 *   <li><b>Стрелы</b> (этот мод) — добавляют новые предметы-стрелы. Их поведение
 *       не зависит от множителей.</li>
 *   <li><b>Мобы</b> (мод mobs) — меняют стрельбу скелетов.</li>
 * </ul>
 *
 * <p>Сейчас модуль пустой (механик 0): предметы и крафт — задача GEN-7.
 * Модуль уже существует отдельным jar, чтобы состав модов не менялся.
 */
public final class ArrowsModule implements SolyankaModule {

    @Override
    public String id() {
        return "arrows";
    }

    @Override
    public String displayName() {
        return "Стрелы (новые типы)";
    }

    @Override
    public void onInitialize() {
        ModuleRegistry.register(this, List.<Mechanic>of());
    }
}
