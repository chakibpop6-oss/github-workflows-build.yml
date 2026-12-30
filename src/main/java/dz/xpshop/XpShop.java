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
            new ResourceLocation(ID, "main"), () -> "2", "2"::equals, "2"::equals);

    public XpShop() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Prices.SPEC);
        NET.registerMessage(0, Buy.class, Buy::write, Buy::read, Buy::handle);
        NET.registerMessage(1, Result.class, Result::write, Result::read, Result::handle);
    }

    static void send(ServerPlayer p, Result r) {
        NET.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p), r);
    }

    // server -> client: lucky box result (text = item id, or the reason when tier is -1)
    public record Result(String text, int count, int tier) {
        void write(FriendlyByteBuf buf) { buf.writeUtf(text); buf.writeVarInt(count); buf.writeInt(tier); }
        static Result read(FriendlyByteBuf buf) { return new Result(buf.readUtf(), buf.readVarInt(), buf.readInt()); }

        void handle(Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
                    net.minecraftforge.api.distmarker.Dist.CLIENT, () -> () -> ClientSetup.lootResult(this)));
            ctx.get().setPacketHandled(true);
        }
    }

    public record Buy(ResourceLocation id, int qty) {
        void write(FriendlyByteBuf buf) { buf.writeResourceLocation(id); buf.writeVarInt(qty); }
        static Buy read(FriendlyByteBuf buf) { return new Buy(buf.readResourceLocation(), buf.readVarInt()); }

        void handle(Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null && id.equals(Refund.ID)) {
                    Refund.open(p);
                    return;
                }
                if (p != null && id.equals(LootBox.ID)) {
                    LootBox.open(p);
                    return;
                }
                var item = ForgeRegistries.ITEMS.getValue(id);
                if (p == null || item == null || !Prices.allowed(item) || !Prices.validQty(qty)) return;
                Prices.Offer o = Prices.offer(item);
                int cost = Prices.total(o, qty);
                if (p.experienceLevel < cost) {
                    p.displayClientMessage(Component.literal("Not enough levels"), true);
                    return;
                }
                if (!Prices.hasRoom(p, item, qty)) {
                    p.displayClientMessage(Component.literal("Inventory is full"), true);
                    return;
                }
                p.giveExperienceLevels(-cost);
                Refund.remember(p, item, qty, cost);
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
