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
                "enchanted", "shulker", "bedrock", "command_block", "barrier", "spawn_egg", "spawner",
                "structure_", "jigsaw", "debug_stick", "minecraft:light", "end_portal", "creative",
                "blueprint", "incomplete", "keycard", "portal", "infested", "advancement",
                "tacz:"), o -> o instanceof String);
        OVERRIDES = b.comment("Format: modid:item=count,levels").defineList("overrides",
                List.of("minecraft:diamond=1,30", "minecraft:emerald=1,15", "minecraft:iron_ingot=4,12",
                        "minecraft:gold_ingot=4,16", "minecraft:ender_pearl=2,22", "minecraft:blaze_rod=2,22",
                        "minecraft:ender_eye=1,25"), o -> o instanceof String);
        SPEC = b.build();
    }

    // qty = number of items (1-64). Discount starts at 3 items (15%) and grows smoothly to 35% at 64.
    static boolean validQty(int qty) { return qty >= 1 && qty <= 64; }

    static int total(Offer o, int qty) {
        double off = qty < 3 ? 0 : 0.15 + 0.20 * (qty - 3) / 61.0;
        double price = (double) o.cost() * qty / o.count() * (1 - off);
        return Math.max(1, (int) Math.ceil(price - 1e-9));
    }

    public static boolean allowed(Item item) {
        if (item == Items.AIR) return false;
        if (!ALLOW_GEAR.get() && (item instanceof TieredItem || item instanceof ArmorItem
                || item instanceof ProjectileWeaponItem)) return false;
        String id = String.valueOf(ForgeRegistries.ITEMS.getKey(item));
        return BANNED.get().stream().noneMatch(id::contains);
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
