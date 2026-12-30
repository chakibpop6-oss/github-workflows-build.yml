package dz.xpshop;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.Arrays;
import java.util.List;

// Lucky box: 5 levels (follows the market), 3 per day, rare guaranteed after 20 bad boxes
public class LootBox {
    public static final ResourceLocation ID = new ResourceLocation(XpShop.ID, "lucky_box");
    static final int BASE_PRICE = 5, PER_DAY = 3, PITY = 20;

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

    static void open(ServerPlayer p) {
        var data = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG); // kept after death
        long day = p.server.overworld().getDayTime() / 24000L;
        int used = data.getLong("xpshopDay") == day ? data.getInt("xpshopUsed") : 0;
        int dry = data.getInt("xpshopDry");

        if (used >= PER_DAY) { say(p, "خلصت صناديق اليوم (3)", ChatFormatting.RED); return; }
        if (p.experienceLevel < price()) { say(p, "لفلك ما يكفي", ChatFormatting.RED); return; }
        if (p.getInventory().getFreeSlot() < 0) { say(p, "لازم خانة فاضية", ChatFormatting.RED); return; }

        double roll = p.getRandom().nextDouble() * 100;
        int tier = roll < 0.5 ? 4 : roll < 2.5 ? 3 : roll < 12.5 ? 2 : roll < 40.5 ? 1 : 0;
        if (dry >= PITY && tier < 2) tier = 2;

        String[] pool = tier == 4 ? mythic() : tier == 3 ? LEGENDARY : tier == 2 ? RARE : tier == 1 ? GOOD : COMMON;
        List<String> options = Arrays.stream(pool)
                .filter(s -> ForgeRegistries.ITEMS.containsKey(new ResourceLocation(s.split("=")[0])))
                .toList();
        if (options.isEmpty()) return;
        String[] prize = options.get(p.getRandom().nextInt(options.size())).split("=");
        ItemStack stack = new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation(prize[0])),
                Integer.parseInt(prize[1]));

        p.giveExperienceLevels(-price());
        String text = "[صندوق الحظ] " + new String[]{"عادي", "جيد", "نادر", "أسطوري", "خرافي"}[tier] + ": "
                + stack.getHoverName().getString() + " x" + stack.getCount();
        if (!p.getInventory().add(stack)) p.drop(stack, false);

        data.putLong("xpshopDay", day);
        data.putInt("xpshopUsed", used + 1);
        data.putInt("xpshopDry", tier >= 2 ? 0 : dry + 1);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, data);

        ChatFormatting color = new ChatFormatting[]{ChatFormatting.WHITE, ChatFormatting.GREEN,
                ChatFormatting.AQUA, ChatFormatting.GOLD, ChatFormatting.LIGHT_PURPLE}[tier];
        p.sendSystemMessage(Component.literal(text).withStyle(color));
        SoundEvent sound = tier >= 3 ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE
                : tier == 2 ? SoundEvents.PLAYER_LEVELUP : SoundEvents.EXPERIENCE_ORB_PICKUP;
        p.playNotifySound(sound, SoundSource.PLAYERS, 0.7F, 1.0F);
    }

    private static void say(ServerPlayer p, String text, ChatFormatting color) {
        p.sendSystemMessage(Component.literal(text).withStyle(color));
    }
}
