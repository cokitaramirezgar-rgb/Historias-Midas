package com.sylvara.grandwitcher;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public class Undead {
    public static final TagKey<EntityType<?>> IGNORES = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Grandwitcher.ID, "ignores_undead"));

    private static boolean isUndead(LivingEntity e) {
        return e instanceof Player p && !p.level().isClientSide && p.getData(Grandwitcher.DATA).undead;
    }

    /** Dejan de verla como objetivo, salvo que ella los ataque primero. */
    @SubscribeEvent
    public static void target(LivingChangeTargetEvent event) {
        LivingEntity target = event.getNewAboutToBeSetTarget();
        if (target != null && isUndead(target) && event.getEntity().getType().is(IGNORES)
                && event.getEntity().getLastHurtByMob() != target)
            event.setCanceled(true);
    }

    /** Las cabezas laterales del Wither eligen objetivo por su cuenta. */
    @SubscribeEvent
    public static void witherHeads(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof WitherBoss boss) || boss.level().isClientSide) return;
        for (int head = 0; head < 3; head++) {
            if (boss.level().getEntity(boss.getAlternativeTarget(head)) instanceof Player p
                    && isUndead(p) && boss.getLastHurtByMob() != p)
                boss.setAlternativeTarget(head, 0);
        }
    }

    @SubscribeEvent
    public static void golems(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) return;
        if (event.getEntity() instanceof IronGolem || event.getEntity() instanceof SnowGolem) {
            Mob golem = (Mob) event.getEntity();
            golem.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(golem, Player.class,
                    10, true, false, Undead::isUndead));
        }
    }

    /** Los clérigos la dañan al tenerla cerca. */
    @SubscribeEvent
    public static void clerics(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 40 != 0 || !isUndead(p)) return;
        for (Villager v : p.level().getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(6),
                v -> v.getVillagerData().getProfession() == VillagerProfession.CLERIC && v.hasLineOfSight(p))) {
            p.hurt(p.damageSources().indirectMagic(v, v), 3);
        }
    }
}
