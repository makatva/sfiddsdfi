package hub.quot736.serverrack.computer.client;

import hub.quot736.serverrack.menu.TerminalMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class TerminalScreen extends AbstractContainerScreen<TerminalMenu> {
    private static final int WIDTH = 240;
    private static final int HEIGHT = 200;
    private static final int ROWS = 15;
    private final List<String> lines = new ArrayList<>();
    private EditBox search;
    private String tab = "";
    private int scroll;

    public TerminalScreen(TerminalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, WIDTH, HEIGHT);
    }

    @Override
    protected void init() {
        super.init();
        this.tabButton("all", "", 0);
        this.tabButton("records", "K", 1);
        this.tabButton("messages", "M", 2);
        this.search = new EditBox(this.font, this.leftPos + 8, this.topPos + 30, WIDTH - 16, 14,
                Component.translatable("screen.server_rack_bridge.search"));
        this.search.setHint(Component.translatable("screen.server_rack_bridge.search"));
        this.search.setResponder(text -> this.rebuild());
        this.addRenderableWidget(this.search);
        this.rebuild();
    }

    private void tabButton(String name, String type, int index) {
        this.addRenderableWidget(Button.builder(Component.translatable("screen.server_rack_bridge.tab_" + name),
                        button -> { this.tab = type; this.rebuild(); })
                .bounds(this.leftPos + 8 + index * 75, this.topPos + 14, 73, 14).build());
    }

    /** The search matches a line or the header of its rack, which holds the rack name and owner. */
    private void rebuild() {
        this.lines.clear();
        this.scroll = 0;
        String text = this.menu.text;
        if (text.startsWith("!")) {
            this.add(Component.translatable("screen.server_rack_bridge.terminal_" + text.substring(1)).getString());
            return;
        }
        String query = this.search.getValue().toLowerCase(Locale.ROOT);
        String header = "";
        for (String raw : text.split("\n")) {
            if (raw.length() < 2) continue;
            String type = raw.substring(0, 1);
            String line = raw.substring(2);
            if (type.equals("H")) {
                header = line;
                if (query.isEmpty()) this.add(line);
                continue;
            }
            if (!this.tab.isEmpty() && !this.tab.equals(type)) continue;
            if ((header + " " + line).toLowerCase(Locale.ROOT).contains(query)) this.add(line);
        }
    }

    private void add(String line) {
        do {
            String part = this.font.plainSubstrByWidth(line, WIDTH - 16);
            if (part.isEmpty()) part = line;
            this.lines.add(part);
            line = line.substring(part.length());
        } while (!line.isEmpty());
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        // Otherwise typing the inventory key in the search box would close the screen.
        if (this.search.isFocused() && !event.isEscape()) {
            this.search.keyPressed(event);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(this.leftPos, this.topPos, this.leftPos + WIDTH, this.topPos + HEIGHT, 0xFF101810);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(this.font, this.title.getString(), 8, 4, 0xFFFFFFFF, false);
        for (int i = 0; i < ROWS && this.scroll + i < this.lines.size(); i++) {
            graphics.text(this.font, this.lines.get(this.scroll + i), 8, 48 + i * 10, 0xFF55FF55, false);
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int max = Math.max(0, this.lines.size() - ROWS);
        this.scroll = Math.max(0, Math.min(max, this.scroll - (int) Math.signum(scrollY) * 3));
        return true;
    }
}
