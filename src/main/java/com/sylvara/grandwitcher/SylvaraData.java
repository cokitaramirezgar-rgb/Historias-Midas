package com.sylvara.grandwitcher;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.common.util.INBTSerializable;

import java.util.UUID;

/** Todo lo que se guarda por jugador. */
public class SylvaraData implements INBTSerializable<CompoundTag> {
    public static final int MAIN_ARM = 1, OFF_ARM = 2, RIGHT_LEG = 4, LEFT_LEG = 8;
    public static final int MAX_ENERGY = 100;

    public enum Stage { NEW, LIVING, APPROACH, LEAD, RITUAL, DEAD, DONE }

    public Stage stage = Stage.NEW;
    public boolean undead;
    public int energy = 60, limbs, regrow;
    public long startDay;
    public BlockPos village = BlockPos.ZERO, house = BlockPos.ZERO;
    public UUID guide;

    // Temporales (no se guardan)
    public boolean withering;
    public int brokenArm, beamCooldown, ritualTicks;

    public boolean lacks(int limb) {
        return (limbs & limb) != 0;
    }

    public void addEnergy(int amount) {
        energy = Math.max(0, Math.min(MAX_ENERGY, energy + amount));
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag t = new CompoundTag();
        t.putString("stage", stage.name());
        t.putBoolean("undead", undead);
        t.putInt("energy", energy);
        t.putInt("limbs", limbs);
        t.putInt("regrow", regrow);
        t.putLong("startDay", startDay);
        t.putLong("village", village.asLong());
        t.putLong("house", house.asLong());
        if (guide != null) t.putUUID("guide", guide);
        return t;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag t) {
        stage = Stage.valueOf(t.getString("stage"));
        undead = t.getBoolean("undead");
        energy = t.getInt("energy");
        limbs = t.getInt("limbs");
        regrow = t.getInt("regrow");
        startDay = t.getLong("startDay");
        village = BlockPos.of(t.getLong("village"));
        house = BlockPos.of(t.getLong("house"));
        guide = t.hasUUID("guide") ? t.getUUID("guide") : null;
    }
}
