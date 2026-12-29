package com.sylvara.grandwitcher;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.HashMap;
import java.util.Map;

public class Net {
    public static final int WITHER = 0, BEAM = 1;

    public record Key(int action, boolean down) implements CustomPacketPayload {
        public static final Type<Key> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Grandwitcher.ID, "key"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Key> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Key::action, ByteBufCodecs.BOOL, Key::down, Key::new);
        public Type<Key> type() { return TYPE; }
    }

    public record Sync(int id, boolean undead, int energy, int limbs) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Grandwitcher.ID, "sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Sync::id, ByteBufCodecs.BOOL, Sync::undead,
                ByteBufCodecs.VAR_INT, Sync::energy, ByteBufCodecs.VAR_INT, Sync::limbs, Sync::new);
        public Type<Sync> type() { return TYPE; }
    }

    /** Copia que usa el cliente para el HUD y el modelo. */
    public static final Map<Integer, Sync> CLIENT = new HashMap<>();

    public static void register(RegisterPayloadHandlersEvent event) {
        var r = event.registrar("1");
        r.playToServer(Key.TYPE, Key.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            SylvaraData d = player.getData(Grandwitcher.DATA);
            if (!d.undead) return;
            if (p.action() == WITHER) d.withering = p.down();
            else if (p.action() == BEAM && p.down()) Powers.tryBeam(player, d);
        }));
        r.playToClient(Sync.TYPE, Sync.CODEC, (p, ctx) -> ctx.enqueueWork(() -> CLIENT.put(p.id(), p)));
    }

    public static void sync(ServerPlayer player) {
        SylvaraData d = player.getData(Grandwitcher.DATA);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new Sync(player.getId(), d.undead, d.energy, d.limbs));
    }

    public static int limbs(Player player) {
        if (player.level().isClientSide) {
            Sync s = CLIENT.get(player.getId());
            return s == null ? 0 : s.limbs();
        }
        SylvaraData d = player.getData(Grandwitcher.DATA);
        return d.brokenArm > 0 ? d.limbs | SylvaraData.MAIN_ARM : d.limbs;
    }
}
