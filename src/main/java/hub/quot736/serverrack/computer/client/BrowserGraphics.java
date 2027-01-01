package hub.quot736.serverrack.computer.client;

import com.mrcrayfish.furniture.refurbished.computer.client.DisplayableProgram;
import com.mrcrayfish.furniture.refurbished.computer.client.Scene;
import com.mrcrayfish.furniture.refurbished.computer.client.widget.ComputerButton;
import hub.quot736.serverrack.computer.BrowserProgram;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Page lines are "directive: value": bg, color, header, menu, title, center, text, icon, button, line,
 * input ("input: hint|button", one per page: the visitor's text is mailed to the site owner).
 * Any other line is plain text. Links are written [label|target] or [target]; &a..&f colour the text.
 */
public final class BrowserGraphics extends DisplayableProgram<BrowserProgram> {
    public BrowserGraphics(BrowserProgram program) {
        super(program, 200, 100);
        BlockPos pos = program.getComputer().getComputerPos();
        Look.send(pos, "hello", pos, "", "");
        this.setScene(new Page(program));
    }

    private record Link(String label, String target, int x, int y, int width) {}

    private record Draw(int y, int height, String kind, String text, ItemStack icon, int colour) {}

    static final class Page extends Scene {
        private static final int TOP = 17;
        private static final int BOTTOM = 99;
        private static final int WIDTH = 186;
        private static final int LINKS = 12;

        private final BrowserProgram program;
        private final Runnable exit;
        private final SafeEditBox address;
        private final SafeEditBox field;
        /** Page position of the input line, or -1. */
        private int fieldY = -1;
        /** Offer waiting for the buyer's contact, or null. */
        private String pending;
        private final ComputerButton back;
        private final ComputerButton reload;
        private final ComputerButton home;
        private final ComputerButton up;
        private final ComputerButton down;
        private final List<ComputerButton> buttons = new ArrayList<>();
        private final List<Draw> draws = new ArrayList<>();
        private final List<Link> links = new ArrayList<>();
        private int background = 0xFFF4F4F4;
        private int ink = 0xFF202020;
        private int accent = 0xFF2B5FB3;
        private int height;
        private int scroll;
        private int seen;
        private int originX;
        private int originY;

        Page(BrowserProgram program) {
            this(program, null);
        }

        /** With an exit the page is a preview: "<" returns and links do nothing. */
        Page(BrowserProgram program, Runnable exit) {
            this.exit = exit;
            this.program = program;
            this.seen = program.replies;
            this.back = this.addWidget(new ComputerButton(14, 14, Component.literal("<"), b -> {
                if (this.exit != null) this.exit.run();
                else this.goBack();
            }));
            this.reload = this.addWidget(new ComputerButton(14, 14, Component.literal("R"),
                    b -> this.request(this.program.address)));
            this.home = this.addWidget(new ComputerButton(14, 14, Component.literal("H"),
                    b -> this.open("moogle")));
            this.address = this.addWidget(new Address());
            this.address.setValue(program.address);
            this.field = this.addWidget(new Field());
            this.field.visible = false;
            this.up = this.addWidget(new ComputerButton(12, 14, Component.literal("^"), b -> this.move(-20)));
            this.down = this.addWidget(new ComputerButton(12, 14, Component.literal("v"), b -> this.move(20)));
            for (int i = 0; i < LINKS; i++) {
                int index = i;
                this.buttons.add(this.addWidget(new ComputerButton(20, 12, Component.empty(), b -> this.click(index))));
            }
            this.parse(program.page);
            if (exit == null && program.address.isEmpty()) this.request("moogle");
            if (exit != null) {
                this.reload.visible = false;
                this.home.visible = false;
                this.address.visible = false;
            }
        }

        private void request(String target) {
            if (target.isEmpty()) return;
            Look.send(this.program.getComputer().getComputerPos(), "kv_cmd", BlockPos.ZERO, "web:", target);
        }

        private void open(String target) {
            if (target.isEmpty()) return;
            if (!this.program.address.isEmpty()) this.program.back.add(this.program.address);
            this.request(target);
        }

        private void goBack() {
            if (!this.program.back.isEmpty()) {
                this.request(this.program.back.remove(this.program.back.size() - 1));
            }
        }

        private void move(int by) {
            this.scroll = Math.max(0, Math.min(Math.max(0, this.height - (BOTTOM - TOP)), this.scroll + by));
        }

        /** A target without a dot or slash is a page of the current site. */
        private void click(int button) {
            if (this.exit != null) return;
            int shown = 0;
            for (Link link : this.links) {
                if (!this.fits(link.y(), 12)) continue;
                if (shown++ == button) {
                    String target = link.target();
                    if (target.equals("form!")) {
                        this.submit();
                        return;
                    }
                    if (target.startsWith("buy:") || target.startsWith("rent:")) {
                        this.confirm(target);
                        return;
                    }
                    if (target.startsWith("pay:")) {
                        Look.send(this.program.getComputer().getComputerPos(), "kv_cmd", BlockPos.ZERO,
                                "pay:" + this.program.address, target.substring(4));
                        this.parse("center: Paying...");
                        return;
                    }
                    if (target.equals("cancel")) {
                        this.parse(this.program.page);
                        return;
                    }
                    if (!target.equals("moogle") && !target.contains(".") && !target.contains("/")) {
                        target = this.program.address.split("/", 2)[0] + "/" + target;
                    }
                    this.open(target);
                    return;
                }
            }
        }

        private void submit() {
            String text = this.field.getValue().strip();
            if (this.exit != null || text.isEmpty()) return;
            if (this.pending != null) {
                Look.send(this.program.getComputer().getComputerPos(), "kv_cmd", BlockPos.ZERO,
                        "pay:" + this.program.address, this.pending + "\t" + text);
                this.parse("center: Paying...");
                return;
            }
            Look.send(this.program.getComputer().getComputerPos(), "kv_cmd", BlockPos.ZERO,
                    "form:" + this.program.address, text);
            this.parse("center: Sending...");
        }

        /** Money is taken only after this second click. */
        private void confirm(String target) {
            String[] parts = target.split(":", 3);
            if (parts.length < 3) return;
            this.parse("title: Confirm\\ncenter: " + parts[2] + " for $" + parts[1]
                    + "\\ninput: Email or nickname to contact|Pay\\nbutton: Cancel|cancel");
            this.pending = target;
        }

        private boolean fits(int y, int size) {
            return y - this.scroll >= 0 && y - this.scroll + size <= BOTTOM - TOP;
        }

        private static int colour(String name, int fallback) {
            String hex = name.strip();
            if (hex.matches("#[0-9a-fA-F]{3}")) {
                hex = "#" + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2)
                        + hex.charAt(3) + hex.charAt(3);
            }
            if (hex.matches("#[0-9a-fA-F]{6}")) return 0xFF000000 | Integer.parseInt(hex.substring(1), 16);
            return switch (name.strip().toLowerCase(Locale.ROOT)) {
                case "orange" -> 0xFFE8822E;
                case "pink" -> 0xFFE86FA6;
                case "cyan" -> 0xFF2FB8C6;
                case "lime" -> 0xFF6CCB3C;
                case "brown" -> 0xFF7A4E2D;
                case "white" -> 0xFFF4F4F4;
                case "black" -> 0xFF101010;
                case "gray" -> 0xFF606060;
                case "red" -> 0xFFB83232;
                case "green" -> 0xFF2E8B45;
                case "blue" -> 0xFF2B5FB3;
                case "yellow" -> 0xFFE8C547;
                case "purple" -> 0xFF7A45A8;
                default -> fallback;
            };
        }

        private void parse(String source) {
            Font font = Minecraft.getInstance().font;
            this.draws.clear();
            this.links.clear();
            this.background = 0xFFF4F4F4;
            this.accent = 0xFF2B5FB3;
            boolean dark = false;
            this.fieldY = -1;
            this.pending = null;
            this.field.setValue("");
            int y = 0;
            for (String raw : source.split("\\\\n")) {
                int colon = raw.indexOf(':');
                String key = colon < 0 ? "" : raw.substring(0, colon).strip().toLowerCase(Locale.ROOT);
                String value = colon < 0 ? raw : raw.substring(colon + 1).strip();
                value = value.replaceAll("&([0-9a-fklmnor])", "§$1");
                switch (key) {
                    case "bg" -> {
                        this.background = colour(value, this.background);
                        int c = this.background;
                        dark = ((c >> 16 & 255) * 299 + (c >> 8 & 255) * 587 + (c & 255) * 114) / 1000 < 140;
                    }
                    case "color" -> this.accent = colour(value, this.accent);
                    case "header" -> {
                        this.draws.add(new Draw(y, 16, "header", value, ItemStack.EMPTY, 0xFFFFFFFF));
                        y += 18;
                    }
                    case "title" -> {
                        this.draws.add(new Draw(y, 12, "center", "§l" + value, ItemStack.EMPTY, this.accent));
                        y += 14;
                    }
                    case "line" -> {
                        this.draws.add(new Draw(y, 3, "line", "", ItemStack.EMPTY, this.accent));
                        y += 5;
                    }
                    case "icon" -> {
                        String[] parts = value.split(" ", 2);
                        Identifier id = Identifier.tryParse(parts[0]);
                        ItemStack stack = id == null ? ItemStack.EMPTY
                                : BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).orElse(ItemStack.EMPTY);
                        String label = parts.length > 1 ? parts[1] : "";
                        this.draws.add(new Draw(y, 18, "icon", label, stack, 0));
                        y += 19;
                    }
                    case "product", "rent" -> {
                        String[] parts = value.split("\\|", 2);
                        if (parts.length < 2 || !parts[1].strip().matches("[1-9]\\d{0,3}")) break;
                        String price = parts[1].strip();
                        String name = parts[0].strip();
                        boolean rent = key.equals("rent");
                        this.draws.add(new Draw(y, 9, "center", name, ItemStack.EMPTY, this.accent));
                        y += 11;
                        String label = (rent ? "Rent $" : "Buy $") + price;
                        int width = font.width(label) + 10;
                        this.links.add(new Link(label, (rent ? "rent:" : "buy:") + price + ":" + name,
                                (WIDTH - width) / 2, y, width));
                        y += 16;
                    }
                    case "redirect" -> {
                        // Only seen in the editor preview: the server follows the line.
                        this.draws.add(new Draw(y, 9, "text",
                                font.plainSubstrByWidth("-> " + value, WIDTH - 6), ItemStack.EMPTY, 0));
                        y += 10;
                    }
                    case "forum" -> {
                        // Only seen in the editor preview: the server turns the line into a board button.
                        this.draws.add(new Draw(y, 9, "center", "/" + value.replace("|", "/ "),
                                ItemStack.EMPTY, this.accent));
                        y += 11;
                    }
                    case "ai", "form", "each", "if", "end" -> {
                        // Only seen in the editor preview: the server runs these lines.
                        this.draws.add(new Draw(y, 9, "text",
                                font.plainSubstrByWidth("{" + key + " " + value + "}", WIDTH - 6), ItemStack.EMPTY, 0));
                        y += 10;
                    }
                    case "quote" -> {
                        String rest = "« " + value + " »";
                        while (!rest.isEmpty()) {
                            String part = font.plainSubstrByWidth(rest, WIDTH - 6);
                            if (part.isEmpty()) part = rest;
                            this.draws.add(new Draw(y, 9, "center", "§o" + part, ItemStack.EMPTY, this.accent));
                            rest = rest.substring(part.length());
                            y += 10;
                        }
                    }
                    case "list" -> {
                        for (String item : value.split(";")) {
                            if (item.isBlank()) continue;
                            this.draws.add(new Draw(y, 9, "text",
                                    font.plainSubstrByWidth("• " + item.strip(), WIDTH - 6), ItemStack.EMPTY, 0));
                            y += 10;
                        }
                    }
                    case "space" -> y += value.matches("\\d{1,2}") ? Integer.parseInt(value) : 8;
                    case "input" -> {
                        if (this.fieldY >= 0) break;
                        String[] parts = value.split("\\|", 2);
                        String send = parts.length > 1 ? parts[1] : "Send";
                        this.draws.add(new Draw(y, 9, "text", parts[0], ItemStack.EMPTY, 0));
                        this.fieldY = y + 11;
                        this.links.add(new Link(send, "form!", 122, this.fieldY, Math.min(60, font.width(send) + 10)));
                        y += 28;
                    }
                    case "menu", "button" -> {
                        int x = 2;
                        for (String item : value.split("]")) {
                            String entry = item.replace("[", "").strip();
                            if (entry.isEmpty()) continue;
                            String[] parts = entry.split("\\|", 2);
                            int width = Math.min(WIDTH - 4, font.width(parts[0]) + 10);
                            if (x + width > WIDTH) {
                                x = 2;
                                y += 14;
                            }
                            int left = key.equals("button") ? (WIDTH - width) / 2 : x;
                            this.links.add(new Link(parts[0], parts[parts.length - 1], left, y, width));
                            x += width + 2;
                        }
                        y += 14;
                    }
                    default -> {
                        boolean plain = key.equals("text") || key.equals("center");
                        String text = plain ? value : raw.replaceAll("&([0-9a-fklmnor])", "§$1");
                        List<String[]> inline = new ArrayList<>();
                        int open;
                        while ((open = text.indexOf('[')) >= 0 && text.indexOf(']', open) > open) {
                            int close = text.indexOf(']', open);
                            String[] parts = text.substring(open + 1, close).split("\\|", 2);
                            inline.add(parts);
                            text = text.substring(0, open) + text.substring(close + 1);
                        }
                        if (!text.isBlank() || inline.isEmpty()) {
                            do {
                                String part = font.plainSubstrByWidth(text, WIDTH - 6);
                                if (part.isEmpty()) part = text;
                                this.draws.add(new Draw(y, 9, key.equals("center") ? "center" : "text", part,
                                        ItemStack.EMPTY, 0));
                                text = text.substring(part.length());
                                y += 10;
                            } while (!text.isEmpty());
                        }
                        for (String[] parts : inline) {
                            int width = Math.min(WIDTH - 4, font.width(parts[0]) + 10);
                            this.links.add(new Link(parts[0], parts[parts.length - 1], 2, y, width));
                            y += 14;
                        }
                    }
                }
            }
            this.ink = dark ? 0xFFFFFFFF : 0xFF202020;
            this.height = y;
            this.scroll = 0;
        }

        @Override
        public void updateWidgets(int x, int y) {
            this.originX = x;
            this.originY = y;
            this.back.setPosition(x + 1, y + 1);
            this.reload.setPosition(x + 16, y + 1);
            this.home.setPosition(x + 31, y + 1);
            this.address.setPosition(x + 47, y + 1);
            this.up.setPosition(x + 187, y + TOP);
            this.down.setPosition(x + 187, y + BOTTOM - 14);
            this.placeLinks();
        }

        private void placeLinks() {
            int shown = 0;
            for (Link link : this.links) {
                if (shown >= LINKS || !this.fits(link.y(), 12)) continue;
                ComputerButton button = this.buttons.get(shown++);
                button.setPosition(this.originX + link.x(), this.originY + TOP + link.y() - this.scroll);
                button.setWidth(link.width());
                button.setMessage(Component.literal(link.label()));
                button.visible = true;
            }
            for (int i = shown; i < LINKS; i++) this.buttons.get(i).visible = false;
            this.field.visible = this.fieldY >= 0 && this.fits(this.fieldY, 14);
            if (this.field.visible) {
                this.field.setPosition(this.originX + 3, this.originY + TOP + this.fieldY - this.scroll);
            }
        }

        /** The reply is "web:address\tprompt", a newline and the page source. */
        @Override
        public void tick() {
            if (this.seen == this.program.replies) return;
            this.seen = this.program.replies;
            if (!this.program.status.equals("cmd")) {
                this.parse("title: " + Look.text(this.program.status));
                return;
            }
            String reply = this.program.value;
            int end = reply.indexOf('\n');
            int tab = reply.indexOf('\t');
            if (!reply.startsWith("web:") || tab < 0 || end < tab) return;
            this.program.address = reply.substring(4, tab);
            this.program.page = reply.substring(end + 1);
            this.address.setValue(this.program.address);
            this.parse(this.program.page);
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick) {
            Font font = Minecraft.getInstance().font;
            graphics.fill(0, 0, 200, 100, 0xFF303030);
            graphics.fill(0, TOP, WIDTH, BOTTOM, this.background);
            for (Draw draw : this.draws) {
                if (!this.fits(draw.y(), draw.height())) continue;
                int y = TOP + draw.y() - this.scroll;
                switch (draw.kind()) {
                    case "header" -> {
                        graphics.fill(0, y, WIDTH, y + 16, this.accent);
                        graphics.centeredText(font, "§l" + draw.text(), WIDTH / 2, y + 4, 0xFFFFFFFF);
                    }
                    case "center" -> graphics.text(font, draw.text(), (WIDTH - font.width(draw.text())) / 2, y,
                            draw.colour() == 0 ? this.ink : draw.colour(), false);
                    case "line" -> graphics.fill(8, y + 1, WIDTH - 8, y + 2, draw.colour());
                    case "icon" -> {
                        graphics.fakeItem(draw.icon(), 6, y + 1);
                        graphics.text(font, draw.text(), 28, y + 5, this.ink, false);
                    }
                    default -> graphics.text(font, draw.text(), 3, y, this.ink, false);
                }
            }
            this.placeLinks();
        }

        private final class Field extends SafeEditBox {
            private Field() {
                super(116, 200, "Input");
            }

            @Override
            public boolean keyPressed(KeyEvent event) {
                if (this.canConsumeInput() && (event.key() == 257 || event.key() == 335)) {
                    Page.this.submit();
                    return true;
                }
                return super.keyPressed(event);
            }
        }

        private final class Address extends SafeEditBox {
            private Address() {
                super(152, 100, "Address");
            }

            @Override
            public boolean keyPressed(KeyEvent event) {
                if (this.canConsumeInput() && (event.key() == 257 || event.key() == 335)) {
                    Page.this.open(this.getValue().strip());
                    return true;
                }
                return super.keyPressed(event);
            }
        }
    }
}
