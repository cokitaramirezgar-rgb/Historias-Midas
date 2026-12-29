package com.sylvara.grandwitcher;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Evoker;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public class Powers {
    private static final int BEAM_COST = 40;

    public static boolean canDrain(LivingEntity e) {
        EntityType<?> t = e.getType();
        return e.isAlive() && !(e instanceof Player)
                && t != EntityType.WARDEN && t != EntityType.IRON_GOLEM
                && t != EntityType.SNOW_GOLEM && t != EntityType.ENDERMAN
                && !t.is(EntityTypeTags.UNDEAD);
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        SylvaraData d = player.getData(Grandwitcher.DATA);
        if (player.tickCount % 20 == 0) Net.sync(player);
        updateLegs(player, d);
        if (!d.undead) return;

        if (d.brokenArm > 0) d.brokenArm--;
        if (d.beamCooldown > 0) d.beamCooldown--;

        // No Muerta: no respira y la energía sustituye al hambre
        player.setAirSupply(player.getMaxAirSupply());
        player.getFoodData().setFoodLevel(d.energy == 0 ? 6 : 17);
        player.getFoodData().setSaturation(0);
        if (player.tickCount % 200 == 0) d.addEnergy(-1);
        if (player.tickCount % 80 == 0 && d.energy > 50 && player.getHealth() < player.getMaxHealth()) {
            player.heal(1);
            d.addEnergy(-1);
        }
        // Rigidez: con poca energía el cuerpo falla
        if (d.energy < 15 && player.tickCount % 100 == 0 && player.getRandom().nextFloat() < 0.3f) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 3));
            player.displayClientMessage(Component.translatable("grandwitcher.stiff"), true);
        }
        if (d.lacks(SylvaraData.OFF_ARM) && !player.getOffhandItem().isEmpty()) {
            ItemStack stack = player.getOffhandItem().copy();
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            if (!player.getInventory().add(stack)) player.drop(stack, false);
        }
        if (d.withering) wither(player, d);
    }

    private static void updateLegs(ServerPlayer player, SylvaraData d) {
        int legs = (d.lacks(SylvaraData.RIGHT_LEG) ? 1 : 0) + (d.lacks(SylvaraData.LEFT_LEG) ? 1 : 0);
        modify(player.getAttribute(Attributes.MOVEMENT_SPEED), "legs_speed", -0.35 * legs);
        modify(player.getAttribute(Attributes.JUMP_STRENGTH), "legs_jump", legs == 2 ? -1.0 : 0);
    }

    private static void modify(AttributeInstance attr, String name, double value) {
        if (attr == null) return;
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Grandwitcher.ID, name);
        if (value == 0) attr.removeModifier(id);
        else attr.addOrUpdateTransientModifier(
                new AttributeModifier(id, value, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static void wither(ServerPlayer player, SylvaraData d) {
        ServerLevel level = player.serverLevel();
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 1, false, false));
        if (player.tickCount % 10 != 0) return;

        boolean drained = false;
        HitResult hit = ProjectileUtil.getHitResultOnViewVector(player,
                e -> e instanceof LivingEntity l && canDrain(l), 5);
        if (hit instanceof EntityHitResult eh && eh.getEntity() instanceof LivingEntity target) {
            if (target.hurt(player.damageSources().indirectMagic(player, player), 3)) {
                d.addEnergy(6);
                player.heal(1.5f);
                drained = true;
                particles(level, target.getBoundingBox().getCenter());
            }
        } else if (player.pick(5, 0, false) instanceof BlockHitResult bh && bh.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = bh.getBlockPos();
            BlockState state = level.getBlockState(pos);
            BlockState dead = witheredState(state);
            if (dead != null && level.mayInteract(player, pos)) {
                if (!level.setBlock(pos, dead, 3)) level.removeBlock(pos, false);
                d.addEnergy(3);
                player.heal(0.5f);
                drained = true;
                particles(level, Vec3.atCenterOf(pos));
            }
        }
        if (!drained) return;
        player.displayClientMessage(Component.translatable("grandwitcher.draining"), true);
        if (d.limbs != 0 && (d.regrow += 10) >= 200) {
            d.limbs &= d.limbs - 1; // recupera una extremidad
            d.regrow = 0;
            player.displayClientMessage(Component.translatable("grandwitcher.regrown"), true);
        }
        Net.sync(player);
    }

    private static BlockState witheredState(BlockState s) {
        if (s.is(Blocks.GRASS_BLOCK)) return Blocks.COARSE_DIRT.defaultBlockState();
        if (s.is(BlockTags.LEAVES) || s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS)
                || s.is(Blocks.FERN) || s.is(BlockTags.CROPS)) return Blocks.AIR.defaultBlockState();
        if (s.is(BlockTags.SMALL_FLOWERS) || s.is(BlockTags.SAPLINGS)) return Blocks.DEAD_BUSH.defaultBlockState();
        if (s.is(BlockTags.OVERWORLD_NATURAL_LOGS) && s.hasProperty(RotatedPillarBlock.AXIS))
            return Blocks.STRIPPED_BIRCH_LOG.defaultBlockState()
                    .setValue(RotatedPillarBlock.AXIS, s.getValue(RotatedPillarBlock.AXIS));
        return null;
    }

    private static void particles(ServerLevel level, Vec3 p) {
        level.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 8, 0.3, 0.3, 0.3, 0.02);
    }

    public static void tryBeam(ServerPlayer player, SylvaraData d) {
        if (d.beamCooldown > 0 || (Net.limbs(player) & SylvaraData.MAIN_ARM) != 0) return;
        if (d.energy < BEAM_COST) {
            player.displayClientMessage(Component.translatable("grandwitcher.no_energy"), true);
            return;
        }
        d.addEnergy(-BEAM_COST);
        d.beamCooldown = 40;
        beam(player, 14);
        if (player.getRandom().nextFloat() < 0.3f) {
            d.brokenArm = 100;
            player.displayClientMessage(Component.translatable("grandwitcher.broken_arm"), true);
        }
        Net.sync(player);
    }

    /** El Destello de plata. También lo usa el hechizo de Iron's Spells. */
    public static void beam(LivingEntity caster, float damage) {
        if (!(caster.level() instanceof ServerLevel level)) return;
        Vec3 from = caster.getEyePosition();
        Vec3 look = caster.getLookAngle();
        Vec3 to = level.clip(new ClipContext(from, from.add(look.scale(16)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster)).getLocation();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(1),
                e -> e != caster && e.getBoundingBox().inflate(0.3).clip(from, to).isPresent())) {
            e.hurt(caster.damageSources().indirectMagic(caster, caster), damage);
            e.igniteForSeconds(4);
        }
        for (double i = 1; i < from.distanceTo(to); i += 0.4) particles(level, from.add(look.scale(i)));
        level.playSound(null, caster.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1, 1.8f);
        caster.push(-look.x * 1.2, -look.y * 0.6 + 0.2, -look.z * 1.2);
        caster.hurtMarked = true;
    }

    @SubscribeEvent
    public static void incoming(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && p.getData(Grandwitcher.DATA).undead
                && (event.getSource().getEntity() instanceof Evoker
                || event.getSource().getDirectEntity() instanceof EvokerFangs))
            event.setAmount(event.getAmount() * 1.5f);
    }

    @SubscribeEvent
    public static void dismember(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        SylvaraData d = p.getData(Grandwitcher.DATA);
        boolean violent = event.getSource().getEntity() != null
                || event.getSource().is(DamageTypeTags.IS_EXPLOSION);
        if (!d.undead || !violent || event.getNewDamage() < 6 || p.getRandom().nextFloat() > 0.25f) return;
        int limb = 1 << p.getRandom().nextInt(4);
        if (d.lacks(limb)) return;
        d.limbs |= limb;
        d.regrow = 0;
        p.displayClientMessage(Component.translatable("grandwitcher.lost_limb." + limb), false);
        Net.sync(p);
    }

    @SubscribeEvent
    public static void noFood(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof ServerPlayer p && p.getData(Grandwitcher.DATA).undead
                && event.getItem().has(DataComponents.FOOD)) {
            event.setCanceled(true);
            p.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100));
            p.displayClientMessage(Component.translatable("grandwitcher.no_food"), true);
        }
    }

    @SubscribeEvent
    public static void noPoison(MobEffectEvent.Applicable event) {
        if (event.getEntity() instanceof ServerPlayer p && p.getData(Grandwitcher.DATA).undead
                && (event.getEffectInstance().is(MobEffects.POISON) || event.getEffectInstance().is(MobEffects.HUNGER)))
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    private static boolean noArm(Player p) {
        return (Net.limbs(p) & SylvaraData.MAIN_ARM) != 0;
    }

    @SubscribeEvent
    public static void attack(AttackEntityEvent event) {
        if (noArm(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void mine(PlayerInteractEvent.LeftClickBlock event) {
        if (noArm(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void use(PlayerInteractEvent.RightClickItem event) {
        if (event.getHand() == InteractionHand.MAIN_HAND && noArm(event.getEntity())) event.setCanceled(true);
    }
}
