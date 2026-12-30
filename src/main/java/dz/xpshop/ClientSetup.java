package dz.xpshop;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

public class ClientSetup {
    static final KeyMapping OPEN = new KeyMapping("XP Shop", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_RIGHT_BRACKET, "Simple XP Shop");

    static void lootResult(XpShop.Result r) {
        if (Minecraft.getInstance().screen instanceof LootBoxScreen screen) screen.result(r);
    }

    @Mod.EventBusSubscriber(modid = XpShop.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ModBus {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) { e.register(OPEN); }
    }

    @Mod.EventBusSubscriber(modid = XpShop.ID, value = Dist.CLIENT)
    public static class ForgeBus {
        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent e) {
            Minecraft mc = Minecraft.getInstance();
            while (OPEN.consumeClick())
                if (mc.player != null && mc.screen == null) {
                    mc.setScreen(new ShopScreen());
                    // your own sound: assets/xpshopsimple/sounds/open.ogg
                    mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                            net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
                                    new net.minecraft.resources.ResourceLocation(XpShop.ID, "open")), 1.0F));
                }
        }
    }
}
