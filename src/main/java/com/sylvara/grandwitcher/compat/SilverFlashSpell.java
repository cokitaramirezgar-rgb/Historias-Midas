package com.sylvara.grandwitcher.compat;

import com.sylvara.grandwitcher.Grandwitcher;
import com.sylvara.grandwitcher.Powers;
import io.redspace.ironsspellbooks.api.config.DefaultConfig;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SchoolRegistry;
import io.redspace.ironsspellbooks.api.spells.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/** Sirve de plantilla para hechizos futuros. */
@AutoSpellConfig
public class SilverFlashSpell extends AbstractSpell {
    private final ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Grandwitcher.ID, "silver_flash");
    private final DefaultConfig config = new DefaultConfig()
            .setMinRarity(SpellRarity.RARE)
            .setSchoolResource(SchoolRegistry.ENDER_RESOURCE)
            .setMaxLevel(5)
            .setCooldownSeconds(12)
            .build();

    public SilverFlashSpell() {
        this.baseManaCost = 40;
        this.manaCostPerLevel = 10;
        this.baseSpellPower = 10;
        this.spellPowerPerLevel = 3;
        this.castTime = 0;
    }

    @Override public ResourceLocation getSpellResource() { return id; }
    @Override public DefaultConfig getDefaultConfig() { return config; }
    @Override public CastType getCastType() { return CastType.INSTANT; }

    @Override
    public void onCast(Level level, int spellLevel, LivingEntity entity, CastSource source, MagicData data) {
        Powers.beam(entity, getSpellPower(spellLevel, entity));
        super.onCast(level, spellLevel, entity, source, data);
    }
}
