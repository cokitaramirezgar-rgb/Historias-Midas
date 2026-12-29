package com.sylvara.grandwitcher;

import com.mojang.brigadier.Command;
import com.sylvara.grandwitcher.SylvaraData.Stage;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;

public class Story {
    private static final int DAYS = 12;

    private static long day(ServerPlayer p) {
        return p.server.overworld().getDayTime() / 24000;
    }

    private static BlockPos surface(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    private static void teleport(ServerPlayer p, ServerLevel level, BlockPos pos) {
        p.teleportTo(level, pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5, p.getYRot(), 0);
        p.setRespawnPosition(level.dimension(), pos, 0, true, false);
    }

    private static void say(ServerPlayer p, String key) {
        p.sendSystemMessage(Component.translatable("grandwitcher.story." + key));
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        SylvaraData d = p.getData(Grandwitcher.DATA);
        if (d.stage != Stage.NEW) return;
        ServerLevel level = p.server.overworld();
        BlockPos found = level.findNearestMapStructure(StructureTags.VILLAGE, p.blockPosition(), 100, false);
        if (found == null) {
            say(p, "no_village");
            return;
        }
        d.village = surface(level, found.getX(), found.getZ());
        teleport(p, level, d.village);
        d.startDay = day(p);
        d.stage = Stage.LIVING;
        say(p, "arrival");
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 10 != 0 || !p.isAlive()) return;
        SylvaraData d = p.getData(Grandwitcher.DATA);
        if (p.level().dimension() != Level.OVERWORLD) return;
        ServerLevel level = p.serverLevel();

        if (d.stage == Stage.LIVING) {
            boolean daytime = level.getDayTime() % 24000 < 11000;
            if (day(p) - d.startDay >= DAYS && daytime && p.blockPosition().closerThan(d.village, 80))
                chooseGuide(p, level, d);
            return;
        }
        if (d.stage != Stage.APPROACH && d.stage != Stage.LEAD && d.stage != Stage.RITUAL) return;

        if (!(level.getEntity(d.guide) instanceof Villager guide) || !guide.isAlive()) {
            d.stage = Stage.LIVING; // se elegirá otro guía
            return;
        }
        if (d.stage == Stage.APPROACH) {
            walk(guide, p.blockPosition());
            if (guide.distanceTo(p) < 4) {
                say(p, "follow");
                d.stage = Stage.LEAD;
            }
        } else if (d.stage == Stage.LEAD) {
            walk(guide, guide.distanceTo(p) < 8 ? d.house : guide.blockPosition());
            if (p.blockPosition().closerThan(d.house, 3) && guide.distanceTo(p) < 6) {
                say(p, "ritual");
                d.ritualTicks = 100;
                d.stage = Stage.RITUAL;
            }
        } else {
            ritual(p, level, d, guide);
        }
    }

    private static void chooseGuide(ServerPlayer p, ServerLevel level, SylvaraData d) {
        List<Villager> villagers = level.getEntitiesOfClass(Villager.class,
                p.getBoundingBox().inflate(48), v -> !v.isBaby() && !v.isSleeping());
        List<BlockPos> houses = level.getPoiManager()
                .findAll(h -> h.is(PoiTypes.HOME), pos -> true, d.village, 80, PoiManager.Occupancy.ANY)
                .toList();
        if (villagers.isEmpty() || houses.isEmpty()) return;
        d.guide = villagers.get(p.getRandom().nextInt(villagers.size())).getUUID();
        d.house = houses.get(p.getRandom().nextInt(houses.size()));
        d.stage = Stage.APPROACH;
    }

    private static void walk(Villager guide, BlockPos pos) {
        guide.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(pos, 0.5f, 1));
    }

    private static void ritual(ServerPlayer p, ServerLevel level, SylvaraData d, Villager guide) {
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 6));
        p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60));
        walk(guide, guide.blockPosition());
        level.sendParticles(ParticleTypes.SOUL, p.getX(), p.getY() + 1, p.getZ(), 30, 0.8, 0.8, 0.8, 0.02);
        level.playSound(null, p.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.HOSTILE, 3, 0.6f);
        if ((d.ritualTicks -= 10) > 0) return;
        ruin(level, d.village);
        d.stage = Stage.DEAD;
        p.hurt(p.damageSources().genericKill(), Float.MAX_VALUE);
    }

    private static void ruin(ServerLevel level, BlockPos center) {
        var random = level.random;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-64, -10, -64), center.offset(64, 24, 64))) {
            if (!level.isLoaded(pos)) continue;
            BlockState s = level.getBlockState(pos);
            if (s.isAir()) continue;
            Block b = s.getBlock();
            BlockState result = null;
            if (b instanceof DoorBlock || b instanceof BedBlock || b instanceof TorchBlock
                    || b instanceof IronBarsBlock || s.is(BlockTags.CROPS))
                result = Blocks.AIR.defaultBlockState();
            else if (s.is(BlockTags.PLANKS) && random.nextFloat() < 0.25f)
                result = random.nextBoolean() ? Blocks.COBWEB.defaultBlockState() : Blocks.AIR.defaultBlockState();
            else if (s.is(Blocks.COBBLESTONE) && random.nextFloat() < 0.6f)
                result = Blocks.MOSSY_COBBLESTONE.defaultBlockState();
            // 2 = avisar al cliente, 16 = sin actualizar vecinos, 32 = sin soltar objetos
            if (result != null) level.setBlock(pos, result, 2 | 16 | 32);
        }
        var box = new net.minecraft.world.phys.AABB(center).inflate(96);
        level.getEntitiesOfClass(Villager.class, box).forEach(Villager::discard);
        level.getEntitiesOfClass(IronGolem.class, box).forEach(IronGolem::discard);
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        SylvaraData d = p.getData(Grandwitcher.DATA);
        d.limbs = 0;
        d.brokenArm = 0;
        d.withering = false;
        if (d.undead) d.energy = Math.max(d.energy, 30);
        if (d.stage == Stage.DEAD) {
            ServerLevel level = p.server.overworld();
            BlockPos pos = d.village;
            for (int i = 0; i < 12; i++) {
                pos = surface(level, p.getRandom().nextInt(20001) - 10000, p.getRandom().nextInt(20001) - 10000);
                if (level.getFluidState(pos.below()).isEmpty()) break;
            }
            teleport(p, level, pos);
            transform(p, d);
        } else if (d.stage != Stage.DONE && d.stage != Stage.NEW) {
            d.stage = Stage.LIVING; // murió antes del ritual
        }
        Net.sync(p);
    }

    private static void transform(ServerPlayer p, SylvaraData d) {
        d.undead = true;
        d.energy = 60;
        d.stage = Stage.DONE;
        dress(p, EquipmentSlot.HEAD, Items.LEATHER_HELMET);
        dress(p, EquipmentSlot.CHEST, Items.LEATHER_CHESTPLATE);
        dress(p, EquipmentSlot.LEGS, Items.LEATHER_LEGGINGS);
        dress(p, EquipmentSlot.FEET, Items.LEATHER_BOOTS);
        say(p, "awaken");
        Net.sync(p);
    }

    private static void dress(ServerPlayer p, EquipmentSlot slot, net.minecraft.world.item.Item item) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.DYED_COLOR, new DyedItemColor(0xD8D4CB, false));
        stack.set(DataComponents.ITEM_NAME, Component.translatable("grandwitcher.robe." + slot.getName()));
        if (p.getItemBySlot(slot).isEmpty()) p.setItemSlot(slot, stack);
        else if (!p.getInventory().add(stack)) p.drop(stack, false);
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("sylvara").requires(s -> s.hasPermission(2))
                .then(Commands.literal("ritual").executes(c -> run(c.getSource(), 0)))
                .then(Commands.literal("transformar").executes(c -> run(c.getSource(), 1)))
                .then(Commands.literal("humano").executes(c -> run(c.getSource(), 2))));
    }

    private static int run(CommandSourceStack source, int action)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = source.getPlayerOrException();
        SylvaraData d = p.getData(Grandwitcher.DATA);
        if (action == 0) { // adelanta los 12 días (debes estar en una aldea y de día)
            d.undead = false;
            d.village = p.blockPosition();
            d.startDay = day(p) - DAYS;
            d.stage = Stage.LIVING;
        } else if (action == 1) {
            transform(p, d);
        } else {
            d.undead = false;
            d.limbs = 0;
            d.stage = Stage.DONE;
        }
        Net.sync(p);
        return Command.SINGLE_SUCCESS;
    }
}
