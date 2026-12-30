package dz.xpshop;

import net.minecraft.world.item.*;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.List;

public class Prices {
    public record Offer(int count, int cost) {}

    public static final ForgeConfigSpec SPEC;
    static final ForgeConfigSpec.DoubleValue MULTIPLIER;
    static final ForgeConfigSpec.BooleanValue ALLOW_GEAR;
    static final ForgeConfigSpec.ConfigValue<List<? extends String>> BANNED, OVERRIDES;

    static {
        var b = new ForgeConfigSpec.Builder();
        MULTIPLIER = b.comment("Price multiplier").defineInRange("multiplier", 1.0, 0.1, 20.0);
        ALLOW_GEAR = b.comment("Sell weapons, tools and armor").define("allowGear", false);
        BANNED = b.comment("Items whose id contains any of these are not sold").defineList("banned", List.of(
                "netherite", "ancient_debris", "elytra", "totem_of", "nether_star", "beacon", "dragon_",
                "enchanted", "bedrock", "command_block", "barrier", "spawn_egg", "spawner",
                "structure_", "jigsaw", "debug_stick", "minecraft:light", "end_portal", "creative",
                "blueprint", "incomplete", "keycard", "portal", "infested", "advancement",
                "tacz:"), o -> o instanceof String);
        OVERRIDES = b.comment("Format: modid:item=count,levels").defineList("overrides",
                List.of(), o -> o instanceof String);
        SPEC = b.build();
    }

    // qty = number of items (1-64). Up to 5 items: no discount. From 6: 15% growing to 35% at 64.
    static boolean validQty(int qty) { return qty >= 1 && qty <= 64; }

    // set by Market every few in-game days
    static volatile double market = 1.0;

    static int total(Offer o, int qty) {
        double off = qty <= 5 || o.cost() >= 15 * o.count() ? 0 : 0.15 + 0.20 * (qty - 6) / 58.0;
        double price = (double) o.cost() * qty / o.count() * (1 - off) * market;
        return Math.max(1, (int) Math.ceil(price - 1e-9));
    }

    public static boolean allowed(Item item) {
        if (item == Items.AIR) return false;
        boolean basic = String.valueOf(ForgeRegistries.ITEMS.getKey(item)).matches(
                "minecraft:(((wooden|stone|leather|golden|chainmail|iron|diamond)_"
                + "(sword|pickaxe|axe|shovel|hoe|helmet|chestplate|leggings|boots))|bow|crossbow)");
        if (!ALLOW_GEAR.get() && !basic && (item instanceof TieredItem || item instanceof ArmorItem
                || item instanceof ProjectileWeaponItem)) return false;
        String id = String.valueOf(ForgeRegistries.ITEMS.getKey(item));
        int[] t = TABLE.get(id);
        if (t != null && t[1] == 0) return false;
        return BANNED.get().stream().noneMatch(id::contains);
    }

    // one line per item in prices.txt: modid:item=count,levels (0 levels = not sold)
    private static final java.util.Map<String, int[]> TABLE = new java.util.HashMap<>();

    static {
        try (var in = Prices.class.getResourceAsStream("/prices.txt")) {
            for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                String[] a = line.split("[=,]");
                if (a.length == 3) TABLE.put(a[0], new int[]{Integer.parseInt(a[1]), Integer.parseInt(a[2])});
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException("prices.txt", e);
        }
    }

    static boolean hasRoom(net.minecraft.world.entity.player.Player p, Item item, int qty) {
        ItemStack proto = new ItemStack(item);
        int room = 0;
        for (ItemStack s : p.getInventory().items) {
            if (s.isEmpty()) room += proto.getMaxStackSize();
            else if (ItemStack.isSameItemSameTags(s, proto)) room += Math.max(0, s.getMaxStackSize() - s.getCount());
        }
        return room >= qty;
    }

    public static Offer offer(Item item) {
        String id = String.valueOf(ForgeRegistries.ITEMS.getKey(item));
        for (String line : OVERRIDES.get()) {
            String[] a = line.split("[=,]");
            if (a.length == 3 && a[0].equals(id)) {
                try {
                    return scaled(Integer.parseInt(a[1].trim()), Integer.parseInt(a[2].trim()));
                } catch (NumberFormatException ignored) {}
            }
        }
        int[] t = TABLE.get(id);
        if (t != null) return scaled(t[0], t[1]);
        ItemStack stack = new ItemStack(item);
        int count = stack.getMaxStackSize() >= 64 ? 8 : 1;
        int cost = 8;
        if (has(id, "cobble", "dirt", "stone", "sand", "gravel", "_log", "planks")) { count = 32; cost = 5; }
        if (has(id, "ingot", "plate", "sheet", "dust", "alloy")) { count = 4; cost = 14; }
        if (has(id, "diamond", "uranium", "processor", "engine", "component", "assembly")) { count = 1; cost = 35; }
        if (stack.getRarity() == Rarity.UNCOMMON) cost = Math.max(cost, 20);
        if (stack.getRarity() == Rarity.RARE) cost = Math.max(cost, 35);
        if (stack.getRarity() == Rarity.EPIC) cost = Math.max(cost, 60);
        return scaled(count, cost);
    }

    private static Offer scaled(int count, int cost) {
        return new Offer(Math.max(1, count), Math.max(1, (int) Math.round(cost * MULTIPLIER.get())));
    }

    private static boolean has(String id, String... words) {
        for (String w : words) if (id.contains(w)) return true;
        return false;
    }
}
