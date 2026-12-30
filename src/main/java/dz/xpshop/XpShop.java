package dz.xpshop;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.function.Supplier;

@Mod(XpShop.ID)
public class XpShop {
    public static final String ID = "xpshopsimple";
    public static final SimpleChannel NET = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ID, "main"), () -> "1", "1"::equals, "1"::equals);

    public XpShop() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Prices.SPEC);
        NET.registerMessage(0, Buy.class, Buy::write, Buy::read, Buy::handle);
    }

    public record Buy(ResourceLocation id, int qty) {
        void write(FriendlyByteBuf buf) { buf.writeResourceLocation(id); buf.writeVarInt(qty); }
        static Buy read(FriendlyByteBuf buf) { return new Buy(buf.readResourceLocation(), buf.readVarInt()); }

        void handle(Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null && id.equals(LootBox.ID)) {
                    LootBox.open(p);
                    return;
                }
                var item = ForgeRegistries.ITEMS.getValue(id);
                if (p == null || item == null || !Prices.allowed(item) || !Prices.validQty(qty)) return;
                Prices.Offer o = Prices.offer(item);
                int cost = Prices.total(o, qty);
                if (p.experienceLevel < cost) {
                    p.displayClientMessage(Component.literal("لفلك ما يكفي"), true);
                    return;
                }
                if (!Prices.hasRoom(p, item, qty)) {
                    p.displayClientMessage(Component.literal("ما فيه مكان في الحقيبة"), true);
                    return;
                }
                p.giveExperienceLevels(-cost);
                p.playNotifySound(net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP,
                        net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, 1.0F);
                int left = qty;
                while (left > 0) {
                    ItemStack stack = new ItemStack(item);
                    int n = Math.min(left, stack.getMaxStackSize());
                    stack.setCount(n);
                    left -= n;
                    if (!p.getInventory().add(stack)) p.drop(stack, false);
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }
}
