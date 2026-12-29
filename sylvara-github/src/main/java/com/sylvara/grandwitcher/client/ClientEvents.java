package com.sylvara.grandwitcher.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.sylvara.grandwitcher.Grandwitcher;
import com.sylvara.grandwitcher.Net;
import com.sylvara.grandwitcher.SylvaraData;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = Grandwitcher.ID, value = Dist.CLIENT)
public class ClientEvents {
    static final KeyMapping WITHER = key("wither", GLFW.GLFW_KEY_R);
    static final KeyMapping BEAM = key("beam", GLFW.GLFW_KEY_G);
    private static boolean withering;

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.grandwitcher." + name, InputConstants.Type.KEYSYM, code, "key.categories.grandwitcher");
    }

    @EventBusSubscriber(modid = Grandwitcher.ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static class Keys {
        @SubscribeEvent
        public static void register(RegisterKeyMappingsEvent event) {
            event.register(WITHER);
            event.register(BEAM);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().player == null) {
            withering = false;
            return;
        }
        if (WITHER.isDown() != withering) {
            withering = WITHER.isDown();
            PacketDistributor.sendToServer(new Net.Key(Net.WITHER, withering));
        }
        while (BEAM.consumeClick()) PacketDistributor.sendToServer(new Net.Key(Net.BEAM, true));
    }

    @SubscribeEvent
    public static void hud(RenderGuiLayerEvent.Pre event) {
        var player = Minecraft.getInstance().player;
        if (player == null || !event.getName().equals(VanillaGuiLayers.FOOD_LEVEL)) return;
        Net.Sync s = Net.CLIENT.get(player.getId());
        if (s == null || !s.undead()) return;
        event.setCanceled(true);
        if (player.isCreative() || player.isSpectator()) return;
        GuiGraphics g = event.getGuiGraphics();
        int x = g.guiWidth() / 2 + 10, y = g.guiHeight() - 38;
        g.fill(x, y, x + 81, y + 7, 0xFF222222);
        g.fill(x + 1, y + 1, x + 1 + 79 * s.energy() / SylvaraData.MAX_ENERGY, y + 6, 0xFFD6DEEB);
    }

    @SubscribeEvent
    public static void model(RenderPlayerEvent.Pre event) {
        int limbs = Net.limbs(event.getEntity());
        PlayerModel<?> m = event.getRenderer().getModel();
        boolean rightHanded = event.getEntity().getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
        int right = rightHanded ? SylvaraData.MAIN_ARM : SylvaraData.OFF_ARM;
        int left = rightHanded ? SylvaraData.OFF_ARM : SylvaraData.MAIN_ARM;
        if ((limbs & right) != 0) m.rightArm.visible = m.rightSleeve.visible = false;
        if ((limbs & left) != 0) m.leftArm.visible = m.leftSleeve.visible = false;
        if ((limbs & SylvaraData.RIGHT_LEG) != 0) m.rightLeg.visible = m.rightPants.visible = false;
        if ((limbs & SylvaraData.LEFT_LEG) != 0) m.leftLeg.visible = m.leftPants.visible = false;
    }

    @SubscribeEvent
    public static void hand(RenderHandEvent event) {
        var player = Minecraft.getInstance().player;
        int limb = event.getHand() == InteractionHand.MAIN_HAND ? SylvaraData.MAIN_ARM : SylvaraData.OFF_ARM;
        if (player != null && (Net.limbs(player) & limb) != 0) event.setCanceled(true);
    }
}
