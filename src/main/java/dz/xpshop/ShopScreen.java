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

    public ShopScreen() {
        super(Component.literal("XP Shop"));
        ForgeRegistries.ITEMS.getValues().stream().filter(Prices::allowed)
                .sorted(Comparator.comparing((Item i) -> String.valueOf(ForgeRegistries.ITEMS.getKey(i))))
                .forEach(all::add);
    }

    @Override
    protected void init() {
        left = (width - COLS * CELL) / 2;
        top = Math.max(40, (height - ROWS * CELL) / 2);
        String old = search == null ? "" : search.getValue();
        search = new EditBox(font, left, top - 22, COLS * CELL, 16, Component.literal("search"));
        search.setValue(old);
        search.setResponder(this::filter);
        addRenderableWidget(search);
        setInitialFocus(search);
        addRenderableWidget(Button.builder(Component.literal("<"), b -> turn(-1))
                .bounds(left, top + ROWS * CELL + 4, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> turn(1))
                .bounds(left + COLS * CELL - 20, top + ROWS * CELL + 4, 20, 20).build());
        filter(old);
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
            XpShop.NET.sendToServer(new XpShop.Buy(ForgeRegistries.ITEMS.getKey(item)));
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
        super.render(g, mx, my, partial);
        int start = page * COLS * ROWS;
        for (int n = 0; n < COLS * ROWS && start + n < shown.size(); n++)
            g.renderItem(new ItemStack(shown.get(start + n)), left + n % COLS * CELL + 2, top + n / COLS * CELL + 2);
        int level = minecraft.player.experienceLevel;
        g.drawCenteredString(font, "XP: " + level + "   " + (page + 1) + "/" + pages(),
                width / 2, top + ROWS * CELL + 10, 0x80FF20);
        Item item = at(mx, my);
        if (item != null) {
            Prices.Offer o = Prices.offer(item);
            g.renderComponentTooltip(font, List.of(new ItemStack(item).getHoverName(),
                    Component.literal("x" + o.count() + " = " + o.cost() + " LVL")), mx, my);
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
