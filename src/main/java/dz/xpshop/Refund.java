package dz.xpshop;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

// Undo the last purchase: all levels back within 1 minute, half afterwards
public class Refund {
    public static final ResourceLocation ID = new ResourceLocation(XpShop.ID, "refund");
    private static final long FULL_TICKS = 20 * 60;

    static void remember(ServerPlayer p, Item item, int qty, int paid) {
        var data = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        data.putString("xpshopLastItem", String.valueOf(ForgeRegistries.ITEMS.getKey(item)));
        data.putInt("xpshopLastQty", qty);
        data.putInt("xpshopLastPaid", paid);
        data.putLong("xpshopLastTime", p.server.overworld().getGameTime());
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, data);
    }

    static void run(ServerPlayer p) {
        var data = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!data.contains("xpshopLastItem")) { say(p, "Nothing to refund"); return; }
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(data.getString("xpshopLastItem")));
        int qty = data.getInt("xpshopLastQty"), paid = data.getInt("xpshopLastPaid");
        boolean full = p.server.overworld().getGameTime() - data.getLong("xpshopLastTime") <= FULL_TICKS;
        int back = full ? paid : paid / 2;
        if (item == null || back < 1) { say(p, "This purchase can no longer be refunded"); return; }

        // only untouched items count (not used, damaged or filled)
        ItemStack fresh = new ItemStack(item);
        var items = p.getInventory().items;
        int have = 0;
        for (ItemStack s : items) if (ItemStack.isSameItemSameTags(s, fresh)) have += s.getCount();
        if (have < qty) { say(p, "You need all " + qty + " items, unused"); return; }

        int left = qty;
        for (ItemStack s : items) {
            if (left == 0) break;
            if (!ItemStack.isSameItemSameTags(s, fresh)) continue;
            int n = Math.min(left, s.getCount());
            s.shrink(n);
            left -= n;
        }
        data.remove("xpshopLastItem");
        p.giveExperienceLevels(back);
        say(p, "Refunded " + qty + " x " + fresh.getHoverName().getString() + " for " + back + " LVL");
    }

    private static void say(ServerPlayer p, String text) {
        p.sendSystemMessage(Component.literal("[Shop] " + text));
    }
}
