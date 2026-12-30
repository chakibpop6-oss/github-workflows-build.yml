package dz.xpshop;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.*;

public class ShopScreen extends Screen {
    private static final int COLS = 9, ROWS = 6, CELL = 20;
    private final List<Item> all = new ArrayList<>(), shown = new ArrayList<>();
    private EditBox search;
    private int page, left, top;
    private static final net.minecraft.resources.ResourceLocation BG =
            new net.minecraft.resources.ResourceLocation(XpShop.ID, "textures/gui/bg.png");
    private Item selected;
    private int qty = 1;
    private EditBox amount;
    private Button buy;

    public ShopScreen() {
        super(Component.literal("XP Shop"));
        ForgeRegistries.ITEMS.getValues().stream().filter(Prices::allowed)
                .sorted(Comparator.comparing((Item i) -> String.valueOf(ForgeRegistries.ITEMS.getKey(i))))
                .forEach(all::add);
    }

    @Override
    protected void init() {
        left = (width - COLS * CELL - 106) / 2; // room for the lucky box panel
        top = Math.max(40, (height - ROWS * CELL) / 2 - 20);
        String old = search == null ? "" : search.getValue();
        search = new EditBox(font, left, top - 22, COLS * CELL, 16, Component.literal("search"));
        search.setValue(old);
        search.setResponder(this::filter);
        addRenderableWidget(search);
        setInitialFocus(search);
        int row = top + ROWS * CELL + 4;
        addRenderableWidget(Button.builder(Component.literal("<"), b -> turn(-1)).bounds(left, row, 20, 18).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> turn(1))
                .bounds(left + COLS * CELL - 20, row, 20, 18).build());

        int y = row + 36;
        addRenderableWidget(Button.builder(Component.literal("-"), b -> setQty(qty - 1)).bounds(left, y, 20, 18).build());
        amount = new EditBox(font, left + 24, y + 1, 32, 16, Component.literal("amount"));
        amount.setFilter(t -> t.matches("\\d{0,2}"));
        amount.setValue(String.valueOf(qty));
        amount.setResponder(t -> {
            qty = t.isEmpty() ? 0 : Integer.parseInt(t);
            if (qty > 64) setQty(64);
        });
        addRenderableWidget(amount);
        addRenderableWidget(Button.builder(Component.literal("+"), b -> setQty(qty + 1)).bounds(left + 60, y, 20, 18).build());
        addRenderableWidget(Button.builder(Component.literal("64"), b -> setQty(64)).bounds(left + 84, y, 24, 18).build());
        buy = addRenderableWidget(Button.builder(Component.literal("Buy"), b -> {
            if (selected != null && Prices.validQty(qty))
                XpShop.NET.sendToServer(new XpShop.Buy(ForgeRegistries.ITEMS.getKey(selected), qty));
        }).bounds(left + 112, y, COLS * CELL - 112, 18).build());
        addRenderableWidget(Button.builder(Component.literal("افتح (" + LootBox.price() + " LVL)"),
                        b -> XpShop.NET.sendToServer(new XpShop.Buy(LootBox.ID, 1)))
                .bounds(left + COLS * CELL + 18, top + 98, 80, 20).build());
        filter(old);
    }

    private void setQty(int value) {
        amount.setValue(String.valueOf(Math.max(1, Math.min(64, value))));
    }

    private void filter(String text) {
        String q = text.toLowerCase(Locale.ROOT).trim();
        shown.clear();
        for (Item i : all) {
            String id = String.valueOf(ForgeRegistries.ITEMS.getKey(i));
            String name = new ItemStack(i).getHoverName().getString().toLowerCase(Locale.ROOT);
            if (id.contains(q) || name.contains(q)) shown.add(i);
        }
        page = 0;
    }

    private int pages() { return Math.max(1, (shown.size() + COLS * ROWS - 1) / (COLS * ROWS)); }

    private void turn(int d) { page = Math.floorMod(page + d, pages()); }

    private Item at(double x, double y) {
        if (x < left || y < top || x >= left + COLS * CELL || y >= top + ROWS * CELL) return null;
        int index = page * COLS * ROWS + (int) (y - top) / CELL * COLS + (int) (x - left) / CELL;
        return index < shown.size() ? shown.get(index) : null;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        Item item = at(x, y);
        if (item != null && button == 0) {
            selected = item;
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double delta) {
        turn(delta > 0 ? -1 : 1);
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        // optional background picture, stretched to fit the shop window
        if (minecraft.getResourceManager().getResource(BG).isPresent()) {
            int x = left - 8, y = top - 28, w = COLS * CELL + 16, h = ROWS * CELL + 92;
            g.blit(BG, x, y, 0, 0, w, h, w, h);
            g.fill(x, y, x + w, y + h, 0x66000000); // darken so items stay readable
        }
        int level = minecraft.player.experienceLevel;
        buy.active = selected != null && Prices.validQty(qty) && level >= Prices.total(Prices.offer(selected), qty)
                && Prices.hasRoom(minecraft.player, selected, qty);
        int px = left + COLS * CELL + 12, mid = px + 46;
        g.fill(px, top - 22, px + 92, top + 124, 0xC0101010);
        g.drawCenteredString(font, "صندوق الحظ", mid, top - 14, 0xFFD700);
        String[] odds = {"عادي 59.5%", "جيد 28%", "نادر 10%", "أسطوري 2%", "خرافي 0.5%"};
        int[] colors = {0xFFFFFF, 0x55FF55, 0x55FFFF, 0xFFAA00, 0xFF55FF};
        for (int n = 0; n < odds.length; n++) g.drawCenteredString(font, odds[n], mid, top + 6 + n * 13, colors[n]);
        g.drawCenteredString(font, "3 باليوم", mid, top + 80, 0xAAAAAA);
        super.render(g, mx, my, partial);
        int start = page * COLS * ROWS;
        for (int n = 0; n < COLS * ROWS && start + n < shown.size(); n++) {
            int x = left + n % COLS * CELL, y = top + n / COLS * CELL;
            if (shown.get(start + n) == selected) g.fill(x, y, x + CELL, y + CELL, 0x8055FF55);
            g.renderItem(new ItemStack(shown.get(start + n)), x + 2, y + 2);
        }
        g.drawCenteredString(font, "XP: " + level + "   " + (page + 1) + "/" + pages() + (Prices.market == 1.0 ? "" : "   price x" + Prices.market),
                width / 2, top + ROWS * CELL + 9, 0x80FF20);
        Component line = selected == null ? Component.literal("Click an item")
                : new ItemStack(selected).getHoverName().copy()
                        .append(" x" + qty + " = " + (qty > 0 ? Prices.total(Prices.offer(selected), qty) : 0) + " LVL");
        g.drawCenteredString(font, line, width / 2, top + ROWS * CELL + 27, 0xFFFFFF);
        if (selected != null && qty > 0 && !Prices.hasRoom(minecraft.player, selected, qty))
            g.drawCenteredString(font, "ما فيه مكان في الحقيبة", width / 2, top + ROWS * CELL + 62, 0xFF5555);
        Item item = at(mx, my);
        if (item != null)
            g.renderComponentTooltip(font, List.of(new ItemStack(item).getHoverName(),
                    Component.literal("1 = " + Prices.total(Prices.offer(item), 1) + " LVL")), mx, my);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
