package dz.xpshop;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.Arrays;
import java.util.List;

// Lucky box: 3 levels (follows the market), 3 per day, rare guaranteed after 20 bad boxes
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = XpShop.ID)
public class LootBox {
    public static final ResourceLocation ID = new ResourceLocation(XpShop.ID, "lucky_box");
    static final int BASE_PRICE = 3, PER_DAY = 3, PITY = 20;

    static int price() {
        return (int) Math.ceil(BASE_PRICE * Prices.market - 1e-9);
    }

    private static final String[] COMMON = {"minecraft:bread=4", "minecraft:cooked_beef=4",
            "minecraft:oak_log=24", "minecraft:cobblestone=32"};
    private static final String[] GOOD = {"minecraft:iron_ingot=6", "create:brass_ingot=6",
            "create:andesite_alloy=8", "legendarysurvivaloverhaul:bandage=4", "minecraft:ender_pearl=4"};
    private static final String[] RARE = {"minecraft:diamond=8", "legendarysurvivaloverhaul:medkit=1",
            "create:precision_mechanism=1", "create:electron_tube=4"};
    private static final String[] LEGENDARY = {"artifacts:crystal_heart=1", "artifacts:night_vision_goggles=1",
            "artifacts:cloud_in_a_bottle=1", "sophisticatedbackpacks:iron_backpack=1"};

    // 0.5% only: everything the shop never sells, except admin, progression and broken items
    private static final String[] NEVER = {"creative", "spawn_egg", "command", "debug", "barrier", "bedrock",
            "structure_", "jigsaw", "spawner", "portal", "infested", "enchanted_book", "knowledge_book",
            "incomplete", "blueprint", "keycard", "advancement", "tacz:", "customnpcs:", "ftbquests:",
            "itemfilters:", "examplemod:", "mapperbase:", "dochi_rpg_maker:", "geckolib:"};

    private static String[] mythic() {
        return ForgeRegistries.ITEMS.getKeys().stream()
                .filter(k -> {
                    var item = ForgeRegistries.ITEMS.getValue(k);
                    String id = k.toString();
                    if (item == net.minecraft.world.item.Items.AIR || Prices.allowed(item)) return false;
                    if (id.equals("minecraft:light") || Arrays.stream(NEVER).anyMatch(id::contains)) return false;
                    // skip basic vanilla gear, it is not rare
                    return !id.matches("minecraft:(wooden|stone|leather|chainmail|golden|iron)_"
                            + "(sword|pickaxe|axe|shovel|hoe|helmet|chestplate|leggings|boots)");
                })
                .map(k -> k + "=1")
                .toArray(String[]::new);
    }

    private static final int DELAY_TICKS = 134; // same length as the reel animation

    // saved on the player, so a prize is not lost if the game closes mid-spin
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void deliver(net.minecraftforge.event.TickEvent.PlayerTickEvent e) {
        if (e.phase != net.minecraftforge.event.TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)
                || !p.isAlive()) return;
        var data = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!data.contains("xpshopPrize")
                || p.server.overworld().getGameTime() < data.getLong("xpshopPrizeAt")) return;
        ItemStack stack = ItemStack.of(data.getCompound("xpshopPrize"));
        data.remove("xpshopPrize");
        if (!p.getInventory().add(stack)) p.drop(stack, false);
    }

    static int tier(double roll) {
        return roll < 0.5 ? 4 : roll < 2.5 ? 3 : roll < 12.5 ? 2 : roll < 40.5 ? 1 : 0;
    }

    static List<String> options(int tier) {
        String[] pool = tier == 4 ? mythic() : tier == 3 ? LEGENDARY : tier == 2 ? RARE : tier == 1 ? GOOD : COMMON;
        return Arrays.stream(pool)
                .filter(s -> ForgeRegistries.ITEMS.containsKey(new ResourceLocation(s.split("=")[0])))
                .toList();
    }

    static void open(ServerPlayer p) {
        var data = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG); // kept after death
        long day = p.server.overworld().getDayTime() / 24000L;
        int used = data.getLong("xpshopDay") == day ? data.getInt("xpshopUsed") : 0;
        int dry = data.getInt("xpshopDry");

        if (data.contains("xpshopPrize")) { refuse(p, "Wait for the current box"); return; }
        if (used >= PER_DAY) { refuse(p, "No boxes left today (3 per day)"); return; }
        if (p.experienceLevel < price()) { refuse(p, "Not enough levels"); return; }
        if (p.getInventory().getFreeSlot() < 0) { refuse(p, "You need an empty slot"); return; }

        double roll = p.getRandom().nextDouble() * 100;
        int tier = tier(roll);
        if (dry >= PITY && tier < 2) tier = 2;

        List<String> options = options(tier);
        if (options.isEmpty()) { refuse(p, "No prize available"); return; }
        String[] prize = options.get(p.getRandom().nextInt(options.size())).split("=");
        ItemStack stack = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation(prize[0])),
                Integer.parseInt(prize[1]));

        p.giveExperienceLevels(-price());
        data.put("xpshopPrize", stack.save(new net.minecraft.nbt.CompoundTag()));
        data.putLong("xpshopPrizeAt", p.server.overworld().getGameTime() + DELAY_TICKS);

        data.putLong("xpshopDay", day);
        data.putInt("xpshopUsed", used + 1);
        data.putInt("xpshopDry", tier >= 2 ? 0 : dry + 1);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, data);

        XpShop.send(p, new XpShop.Result(prize[0], Integer.parseInt(prize[1]), tier)); // client animates it
    }

    private static void refuse(ServerPlayer p, String text) {
        XpShop.send(p, new XpShop.Result(text, 0, -1));
    }
}
