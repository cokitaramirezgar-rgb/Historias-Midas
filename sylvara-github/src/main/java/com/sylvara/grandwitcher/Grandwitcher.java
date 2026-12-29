package com.sylvara.grandwitcher;

import com.sylvara.grandwitcher.compat.IronsCompat;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

@Mod(Grandwitcher.ID)
public class Grandwitcher {
    public static final String ID = "grandwitcher";

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, ID);
    public static final Supplier<AttachmentType<SylvaraData>> DATA = ATTACHMENTS.register("data",
            () -> AttachmentType.serializable(SylvaraData::new).copyOnDeath().build());

    public Grandwitcher(IEventBus bus) {
        ATTACHMENTS.register(bus);
        bus.addListener(Net::register);
        NeoForge.EVENT_BUS.register(Powers.class);
        NeoForge.EVENT_BUS.register(Undead.class);
        NeoForge.EVENT_BUS.register(Story.class);
        if (ModList.get().isLoaded("irons_spellbooks")) IronsCompat.register(bus);
    }
}
