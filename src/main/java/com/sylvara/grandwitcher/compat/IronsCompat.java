package com.sylvara.grandwitcher.compat;

import com.sylvara.grandwitcher.Grandwitcher;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Solo se carga si Iron's Spells está instalado. Añade aquí los hechizos nuevos. */
public class IronsCompat {
    private static final DeferredRegister<AbstractSpell> SPELLS =
            DeferredRegister.create(SpellRegistry.SPELL_REGISTRY_KEY, Grandwitcher.ID);

    static {
        SPELLS.register("silver_flash", SilverFlashSpell::new);
    }

    public static void register(IEventBus bus) {
        SPELLS.register(bus);
    }
}
