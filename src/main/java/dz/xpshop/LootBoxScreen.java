package dz.xpshop;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.*;

public class LootBoxScreen extends Screen {
    private static final int SLOT = 44, REEL = 48, WINNER = 40, SPIN_MS = 5500;
    static final int[] COLORS = {0xFFB0B8C4, 0xFF4B8BFF, 0xFFA855F7, 0xFFFF4FA3, 0xFFFFC53D};
    static final String[] NAMES = {"Common", "Good", "Rare", "Legendary", "MYTHIC"};
    private static final String[] ODDS = {"59.5%", "28%", "10%", "2%", "0.5%"};

    private record Card(ItemStack stack, int tier) {}

    private final Screen parent;
    private final List<Card> reel = new ArrayList<>();
    private final Random random = new Random();
    private Button open;
    private long start;
    private boolean waiting, spinning;
    private int lastSlot, stopAt;
    private String message = "";
    private int messageColor = 0xFFFFFFFF;

    public LootBoxScreen(Screen parent) {
        super(Component.literal("Lucky Box"));
        this.parent = parent;
        for (int i = 0; i < REEL; i++) reel.add(randomCard());
    }

    private Card randomCard() {
        int tier = LootBox.tier(random.nextDouble() * 100);
        List<String> pool = LootBox.options(tier);
        if (pool.isEmpty()) return new Card(ItemStack.EMPTY, tier);
        String[] p = pool.get(random.nextInt(pool.size())).split("=");
        return new Card(stack(p[0], Integer.parseInt(p[1])), tier);
    }

    private static ItemStack stack(String id, int count) {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(new ResourceLocation(id)), count);
    }

    @Override
    protected void init() {
        open = addRenderableWidget(Button.builder(Component.literal("OPEN"), b -> {
            waiting = true;
            message = "";
            XpShop.NET.sendToServer(new XpShop.Buy(LootBox.ID, 1));
        }).bounds(width / 2 - 62, height / 2 + 62, 124, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Back"), b -> minecraft.setScreen(parent))
                .bounds(width / 2 - 30, height / 2 + 86, 60, 18).build());
    }

    // called when the server answers; tier -1 means refused
    void result(XpShop.Result r) {
        waiting = false;
        if (r.tier() < 0) {
            message = r.text();
            messageColor = 0xFFFF5555;
            return;
        }
        reel.clear();
        for (int i = 0; i < REEL; i++) reel.add(randomCard());
        reel.set(WINNER, new Card(stack(r.text(), r.count()), r.tier()));
        message = "";
        stopAt = random.nextInt(SLOT - 12) - (SLOT - 12) / 2; // do not always stop dead center
        lastSlot = 0;
        start = Util.getMillis();
        spinning = true;
    }

    private void play(SoundEvent sound, float pitch, float volume) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    private void finish() {
        spinning = false;
        Card c = reel.get(WINNER);
        message = NAMES[c.tier()] + ": " + c.stack().getHoverName().getString() + " x" + c.stack().getCount();
        messageColor = COLORS[c.tier()];
        if (minecraft.player != null)
            minecraft.player.displayClientMessage(Component.literal("[Lucky Box] " + message), false);
        play(c.tier() >= 3 ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE
                : c.tier() == 2 ? SoundEvents.PLAYER_LEVELUP : SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0F, 0.8F);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        int cx = width / 2, cy = height / 2;
        int half = Math.min(150, width / 2 - 8);

        g.fill(cx - half - 2, cy - 96, cx + half + 2, cy + 110, 0xFFFFC53D);
        g.fill(cx - half, cy - 94, cx + half, cy + 108, 0xF0141821);
        g.drawCenteredString(font, "* LUCKY BOX *", cx, cy - 86, 0xFFC53D);
        g.drawCenteredString(font, "XP: " + minecraft.player.experienceLevel + "    3 boxes per day",
                cx, cy - 72, 0x80FF20);

        float t = spinning ? Math.min(1F, (Util.getMillis() - start) / (float) SPIN_MS) : 1F;
        float eased = 1F - (float) Math.pow(1F - t, 4); // fast start, slow stop
        boolean moved = start != 0;
        float offset = moved ? eased * (WINNER * SLOT + stopAt) : 3 * SLOT;

        int top = cy - 58;
        g.enableScissor(cx - half + 6, top, cx + half - 6, top + 56);
        for (int i = 0; i < reel.size(); i++) {
            int x = (int) (cx - SLOT / 2 + i * SLOT - offset);
            if (x > cx + half || x + SLOT < cx - half) continue;
            Card c = reel.get(i);
            g.fill(x + 2, top, x + SLOT - 2, top + 56, 0xFF252B38);
            g.fill(x + 2, top + 48, x + SLOT - 2, top + 56, COLORS[c.tier()]);
            g.pose().pushPose();
            g.pose().translate(x + 6, top + 8, 0);
            g.pose().scale(2F, 2F, 1F);
            g.renderItem(c.stack(), 0, 0);
            g.pose().popPose();
        }
        g.disableScissor();
        g.fill(cx - 1, top - 4, cx + 1, top + 60, 0xFFFFC53D); // marker

        if (spinning) {
            int slot = (int) ((offset + SLOT / 2F) / SLOT);
            if (slot != lastSlot) {
                lastSlot = slot;
                play(SoundEvents.UI_BUTTON_CLICK.value(), 1.6F, 0.35F); // reel tick
            }
            if (t >= 1F) finish();
        }

        g.drawCenteredString(font, spinning || waiting ? "Opening..." : message, cx, cy + 10, messageColor);
        int column = (half * 2) / 5;
        for (int i = 0; i < 5; i++) {
            int x = cx - half + column * i + column / 2;
            g.drawCenteredString(font, NAMES[i], x, cy + 28, COLORS[i]);
            g.drawCenteredString(font, ODDS[i], x, cy + 40, 0xAAAAAA);
        }

        open.active = !spinning && !waiting && minecraft.player.experienceLevel >= LootBox.price();
        open.setMessage(Component.literal("OPEN  -  " + LootBox.price() + " LVL"));
        super.render(g, mx, my, partial);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
