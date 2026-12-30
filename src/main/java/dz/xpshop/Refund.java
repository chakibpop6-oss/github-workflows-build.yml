package dz.xpshop;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

// Refund window: put bought items in, close it, get levels back.
// 0-5 min: 100%, 5-30 min: 75%, 30-60 min: 50%, after 60 min: nothing.
public class Refund {
    public static final ResourceLocation ID = new ResourceLocation(XpShop.ID, "refund");
    private static final long MINUTE = 20 * 60;
    private static final String KEY = "xpshopBuys";

    static void remember(ServerPlayer p, Item item, int qty, int paid) {
        var data = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        ListTag buys = data.getList(KEY, 10);
        CompoundTag buy = new CompoundTag();
        buy.putString("item", String.valueOf(ForgeRegistries.ITEMS.getKey(item)));
        buy.putInt("qty", qty);
        buy.putDouble("paid", paid);
        buy.putLong("time", p.server.overworld().getGameTime());
        buys.add(buy);
        while (buys.size() > 100) buys.remove(0);
        data.put(KEY, buys);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, data);
    }

    static void open(ServerPlayer p) {
        p.openMenu(new SimpleMenuProvider((id, inv, player) -> new Menu(id, inv, new SimpleContainer(27)),
                Component.literal("Refund: add items, then close")));
    }

    // a normal chest window, so no client registration is needed
    private static class Menu extends ChestMenu {
        private final SimpleContainer box;

        Menu(int id, Inventory inv, SimpleContainer box) {
            super(MenuType.GENERIC_9x3, id, inv, box, 3);
            this.box = box;
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            if (player instanceof ServerPlayer p) settle(p, box);
        }
    }

    private static double rate(long age) {
        return age <= 5 * MINUTE ? 1.0 : age <= 30 * MINUTE ? 0.75 : age <= 60 * MINUTE ? 0.5 : 0.0;
    }

    private static void settle(ServerPlayer p, SimpleContainer box) {
        var data = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        ListTag buys = data.getList(KEY, 10).copy();
        ItemStack[] rest = new ItemStack[box.getContainerSize()];
        long now = p.server.overworld().getGameTime();
        double total = 0;

        for (int slot = 0; slot < rest.length; slot++) {
            ItemStack stack = box.getItem(slot).copy();
            rest[slot] = stack;
            if (stack.isEmpty()) continue;
            // used, damaged or filled items do not match a fresh one
            if (!ItemStack.isSameItemSameTags(stack, new ItemStack(stack.getItem()))) continue;
            String id = String.valueOf(ForgeRegistries.ITEMS.getKey(stack.getItem()));
            for (int i = buys.size() - 1; i >= 0 && !stack.isEmpty(); i--) { // newest purchase first
                CompoundTag buy = buys.getCompound(i);
                double rate = rate(now - buy.getLong("time"));
                int bought = buy.getInt("qty");
                if (!buy.getString("item").equals(id) || rate == 0 || bought <= 0) continue;
                int n = Math.min(bought, stack.getCount());
                double share = buy.getDouble("paid") * n / bought;
                total += share * rate;
                buy.putInt("qty", bought - n);
                buy.putDouble("paid", buy.getDouble("paid") - share);
                stack.shrink(n);
            }
        }

        int back = (int) Math.floor(total + 1e-6);
        for (int slot = 0; slot < rest.length; slot++) {
            // less than 1 level: give everything back and change nothing
            ItemStack give = back < 1 ? box.getItem(slot).copy() : rest[slot];
            if (!give.isEmpty()) p.getInventory().placeItemBackInInventory(give);
        }
        boolean usedBox = !box.isEmpty();
        box.clearContent();
        if (back < 1) {
            if (usedBox) say(p, "Nothing to refund (not bought here, used, or too old)");
            return;
        }
        for (int i = buys.size() - 1; i >= 0; i--)
            if (buys.getCompound(i).getInt("qty") <= 0) buys.remove(i);
        data.put(KEY, buys);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, data);
        p.giveExperienceLevels(back);
        say(p, "Refunded " + back + " LVL");
    }

    private static void say(ServerPlayer p, String text) {
        p.sendSystemMessage(Component.literal("[Shop] " + text));
    }
}
