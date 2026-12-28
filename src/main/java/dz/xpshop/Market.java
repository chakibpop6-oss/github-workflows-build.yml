package dz.xpshop;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.Random;

// Every 5 in-game days: 75% all prices x3, 25% all prices x0.5
@Mod.EventBusSubscriber(modid = XpShop.ID)
public class Market {
    private static final long PERIOD_TICKS = 5 * 24000L;
    private static long last = -1;

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        MinecraftServer server = e.getServer();
        if (server.getPlayerList().getPlayerCount() == 0) return;
        long period = server.overworld().getDayTime() / PERIOD_TICKS;
        if (period == last) return;
        last = period;

        // same world + same period = same result, so reloading does not reroll
        Random random = new Random(server.overworld().getSeed() + period * 0x9E3779B97F4A7C15L);
        random.nextLong();
        Prices.market = period == 0 ? 1.0 : random.nextFloat() < 0.75F ? 3.0 : 0.5;

        String text = Prices.market > 1 ? "[المتجر] غلاء! الأسعار x3 لمدة 5 أيام"
                : Prices.market < 1 ? "[المتجر] تخفيضات! الأسعار بالنصف لمدة 5 أيام"
                : "[المتجر] الأسعار عادية";
        ChatFormatting color = Prices.market > 1 ? ChatFormatting.RED : ChatFormatting.GREEN;
        server.getPlayerList().broadcastSystemMessage(Component.literal(text).withStyle(color), false);
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        last = -1;
        Prices.market = 1.0;
    }
}
