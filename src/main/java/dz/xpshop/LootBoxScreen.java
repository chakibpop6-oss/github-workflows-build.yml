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
    private static final int SLOT = 44, REEL = 48, WINNER = 40, SPIN_MS = 6000, PULL_MS = 250, SETTLE_MS = 400;
    static final int[] COLORS = {0xFFB0B8C4, 0xFF4B8BFF, 0xFFA855F7, 0xFFFF4FA3, 0xFFFFC53D};
    static final String[] NAMES = {"Common", "Good", "Rare", "Legendary", "MYTHIC"};
    private static final String[] ODDS = {"59.5%", "28%", "10%", "2%", "0.5%"};

    private record Card(ItemStack stack, int tier) {}

    private final Screen parent;
    private final List<Card> reel = new ArrayList<>();
    private final Random random = new Random();
    private Button open;
    private long start, landedAt;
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
            play(own("box"), 1.0F, 1.0F); // optional: sounds/box.ogg
            play(own("goodluck"), 1.0F, 1.0F);
            play(own("chime"), 1.0F, 0.6F);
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
        landedAt = 0;
        play(own("spin"), 1.0F, 1.0F);
    }

    private static SoundEvent own(String name) {
        return SoundEvent.createVariableRangeEvent(new ResourceLocation(XpShop.ID, name));
    }

    private void play(SoundEvent sound, float pitch, float volume) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    private void finish() {
        spinning = false;
        landedAt = Util.getMillis();
        play(own("land"), 1.0F, 0.9F);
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

        long now = Util.getMillis();
        float target = WINNER * SLOT;
        float offset = start != 0 ? target : 3 * SLOT;
        if (spinning) {
            long ms = now - start;
            if (ms < PULL_MS) { // small pull back before the launch
                offset = -SLOT * 0.6F * (float) Math.sin(ms / (float) PULL_MS * Math.PI / 2);
            } else if (ms < PULL_MS + SPIN_MS) { // long, soft slow-down
                float u = (ms - PULL_MS) / (float) SPIN_MS;
                float eased = 1F - (float) Math.pow(1F - u, 4);
                offset = -SLOT * 0.6F + eased * (target + stopAt + SLOT * 0.6F);
            } else { // glide onto the middle of the prize
                float u = Math.min(1F, (ms - PULL_MS - SPIN_MS) / (float) SETTLE_MS);
                offset = target + stopAt * (1F - u * u * (3F - 2F * u));
            }
        }

        int top = cy - 58;
        g.enableScissor(cx - half + 6, top - 2, cx + half - 6, top + 58);
        for (int i = 0; i < reel.size(); i++) {
            float x = cx - SLOT / 2F + i * SLOT - offset; // float position = no jitter
            if (x > cx + half || x + SLOT < cx - half) continue;
            Card c = reel.get(i);
            float near = Math.max(0F, 1F - Math.abs(x + SLOT / 2F - cx) / SLOT); // 1 under the marker
            float lift = spinning ? near * 3F : (i == WINNER && start != 0 ? 3F + (float) Math.sin(now / 180.0) : 0F);
            g.pose().pushPose();
            g.pose().translate(x, top + 3 - lift, 0);
            g.fill(2, 0, SLOT - 2, 52, near > 0.5F ? 0xFF3A4356 : 0xFF252B38);
            g.fill(2, 44, SLOT - 2, 52, COLORS[c.tier()]);
            float size = 1.7F + 0.5F * near;
            g.pose().translate(SLOT / 2F, 23, 0);
            g.pose().scale(size, size, 1F);
            g.renderItem(c.stack(), -8, -8);
            g.pose().popPose();
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 300); // overlays above the item icons
        for (int k = 0; k < 6; k++) { // fade at both edges
            int shade = (0xD0 - k * 0x22) << 24 | 0x141821, w = 6;
            g.fill(cx - half + 6 + k * w, top - 2, cx - half + 6 + (k + 1) * w, top + 58, shade);
            g.fill(cx + half - 6 - (k + 1) * w, top - 2, cx + half - 6 - k * w, top + 58, shade);
        }
        g.pose().popPose();
        g.disableScissor();

        int glow = (int) (60 + 40 * Math.sin(now / 120.0));
        g.pose().pushPose();
        g.pose().translate(0, 0, 310);
        g.fill(cx - 3, top - 5, cx + 3, top + 61, glow << 24 | 0xFFC53D);
        g.fill(cx - 1, top - 5, cx + 1, top + 61, 0xFFFFC53D); // marker
        if (landedAt != 0 && now - landedAt < 1200) { // flash and sparks in the prize color
            float u = (now - landedAt) / 1200F;
            int rgb = COLORS[reel.get(WINNER).tier()] & 0xFFFFFF;
            g.fill(cx - half, cy - 94, cx + half, cy + 108, (int) (90 * (1 - u) * (1 - u)) << 24 | rgb);
            for (int k = 0; k < 28; k++) {
                double angle = k * Math.PI * 2 / 28, dist = (30 + k % 5 * 14) * (1 - (1 - u) * (1 - u));
                int px = (int) (cx + Math.cos(angle) * dist * 1.6), py = (int) (top + 28 + Math.sin(angle) * dist + 40 * u * u);
                g.fill(px, py, px + 3, py + 3, (int) (255 * (1 - u)) << 24 | rgb);
            }
        }
        g.pose().popPose();

        if (spinning) {
            int slot = (int) Math.floor((offset + SLOT / 2F) / SLOT);
            if (slot != lastSlot) {
                lastSlot = slot;
                float progress = Math.min(1F, (now - start) / (float) (PULL_MS + SPIN_MS));
                play(own("tick"), 1.15F - 0.25F * progress, 0.6F); // tick drops with speed
            }
            if (now - start >= PULL_MS + SPIN_MS + SETTLE_MS) finish();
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
