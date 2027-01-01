package hub.quot736.serverrack.computer.client;

import com.mrcrayfish.furniture.refurbished.computer.client.DisplayableProgram;
import com.mrcrayfish.furniture.refurbished.computer.client.Scene;
import com.mrcrayfish.furniture.refurbished.computer.client.widget.ComputerButton;
import hub.quot736.serverrack.computer.EditorProgram;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Write a page line by line: Enter adds a line, Up and Down move, Backspace removes an empty one. */
public final class EditorGraphics extends DisplayableProgram<EditorProgram> {
    private static final int ROWS = 6;
    private static final String[] HELP = {
            "header: page header", "title: heading", "text: plain text", "center: centered",
            "line: divider", "bg: background colour", "color: accent colour", "Colour: red, pink, orange, cyan... or #FF8800",
            "button: Text|address", "menu: [A|a] [B|b]", "[Text|address] inline link",
            "icon: minecraft:diamond label", "input: hint|button", "product: item|price", "rent: what you rent|price",
            "quote: quote", "forum: b|Random forum board",
            "form: list|hint|button", "each: list|new  repeat", "end: closes each/if",
            "if: arg|noarg|owner|guest", "{text} {id} {user} {replies}", "{n} {arg}", "list r{id}: replies",
            "button: Open|~{id}", "button: X|del:{id}",
            "ai: hint|button|instructions", "guard: 482 anti-hack code", "list: one; two; three", "space: 10 gap", "button: X|buy:price:item",
            "button: X|rent:price:item", "&a, &c, &l letter colour and style", "Keys: Enter adds a line,",
            "arrows move, Backspace removes empty"};
    /** Kept here so that they survive the preview. */
    private final ArrayDeque<List<String>> undo = new ArrayDeque<>();
    private boolean help;
    private int helpScroll;
    private int tools;

    public EditorGraphics(EditorProgram program) {
        super(program, 200, 100);
        BlockPos pos = program.getComputer().getComputerPos();
        Look.send(pos, "hello", pos, "", "");
        this.setScene(new Editor());
    }

    private void preview() {
        this.program.page = String.join("\\n", this.program.source);
        this.setScene(new BrowserGraphics.Page(this.program, () -> this.setScene(new Editor())));
    }

    private final class Editor extends Scene {
        private final EditorProgram program = EditorGraphics.this.program;
        private final SafeEditBox site;
        private final SafeEditBox line;
        private final ComputerButton load;
        private final ComputerButton save;
        private final ComputerButton view;
        private final ComputerButton hint;
        private final ComputerButton more;
        private final ComputerButton up;
        private final ComputerButton down;
        private final ComputerButton[][] bar = new ComputerButton[5][];
        private final List<String> helpRows = new ArrayList<>();
        private boolean typing;
        private boolean selecting;
        private int left;
        private int top;
        private int seen = this.program.replies;

        private Editor() {
            this.site = this.addWidget(new SafeEditBox(84, 100, "Domain"));
            this.site.setValue(this.program.site);
            this.site.setResponder(text -> this.program.site = text.strip());
            this.load = this.button("Load", 34, () -> this.send(""));
            this.save = this.button("Save", 34, () -> this.send(String.join("\\n", this.program.source)));
            this.view = this.button("View", 30, EditorGraphics.this::preview);
            this.line = this.addWidget(new Line());
            this.line.setValue(this.program.source.get(this.program.current));
            this.line.setResponder(text -> {
                if (!this.selecting && !this.typing) {
                    this.snapshot();
                    this.typing = true;
                }
                this.program.source.set(this.program.current, text);
            });
            this.hint = this.button("?", 14, () -> EditorGraphics.this.help = !EditorGraphics.this.help);
            this.up = this.button("^", 11, () -> this.scrollHelp(-1));
            this.down = this.button("v", 11, () -> this.scrollHelp(1));
            this.more = this.button(">>", 18, () -> EditorGraphics.this.tools = (EditorGraphics.this.tools + 1) % 5);
            this.bar[0] = new ComputerButton[] {
                    this.button("Head", 34, () -> this.insert("header: Title")),
                    this.button("Text", 34, () -> this.insert("text: Your text")),
                    this.button("Button", 38, () -> this.insert("button: Next|price")),
                    this.button("Menu", 30, () -> this.insert("menu: [Home|home] [Prices|price]")),
                    this.button("Line", 34, () -> this.insert("line:"))};
            this.bar[1] = new ComputerButton[] {
                    this.button("BG", 26, () -> this.insert("bg: #202830")),
                    this.button("Color", 30, () -> this.insert("color: #FF8800")),
                    this.button("Icon", 38, () -> this.insert("icon: minecraft:diamond Diamond")),
                    this.button("Item", 36, () -> this.insert("product: Item|10")),
                    this.button("Input", 28, () -> this.insert("input: Your email|Send"))};
            this.bar[2] = new ComputerButton[] {
                    this.button("Up", 30, () -> this.move(-1)),
                    this.button("Down", 30, () -> this.move(1)),
                    this.button("Copy", 34, () -> this.insert(this.program.source.get(this.program.current))),
                    this.button("-line", 26, this::remove),
                    this.button("Undo", 40, this::undo)};
            this.bar[3] = new ComputerButton[] {
                    this.button("Board", 34, () -> this.insert("forum: b|Random")),
                    this.button("Forum template", 80, this::forum)};
            this.bar[4] = new ComputerButton[] {
                    this.button("Form", 28, () -> this.insert("form: posts|Message|Send")),
                    this.button("Each", 28, () -> this.insert("each: posts|new")),
                    this.button("If", 16, () -> this.insert("if: owner")),
                    this.button("End", 24, () -> this.insert("end:")),
                    this.button("My forum", 50, this::script),
                    this.button("AI", 20, () -> this.insert("ai: Ask anything|Send"))};
            Font font = Minecraft.getInstance().font;
            for (String entry : HELP) {
                String rest = entry;
                while (!rest.isEmpty()) {
                    String part = font.plainSubstrByWidth(rest, 76);
                    if (part.isEmpty()) part = rest;
                    this.helpRows.add(part);
                    rest = rest.substring(part.length());
                }
            }
        }

        /** Replaces the page with a ready imageboard; "Undo" brings the old one back. */
        private void forum() {
            this.snapshot();
            this.program.source.clear();
            this.program.source.addAll(List.of("bg: #EEF2FF", "color: #AF0A0F", "header: Anonchan",
                    "center: Everyone posts anonymously", "line:", "forum: b|Random", "forum: mc|Minecraft",
                    "forum: t|Trading"));
            this.select(0);
        }

        /** A forum made of plain logic lines, ready to be changed. */
        private void script() {
            this.snapshot();
            this.program.source.clear();
            this.program.source.addAll(List.of("header: My forum",
                    "if: noarg", "form: threads|New thread|Create", "each: threads|bump", "line:",
                    "text: {user} #{id}", "text: {text}", "button: Open ({replies})|~{id}",
                    "button: Delete|del:{id}", "end:", "end:",
                    "if: arg", "button: Back|~", "each: #{arg}", "title: {text}", "end:",
                    "form: r{arg}|Reply|Send", "each: r{arg}", "line:", "text: {user} #{id}", "text: {text}",
                    "button: Delete|del:{id}", "end:", "end:"));
            this.select(0);
        }

        private void scrollHelp(int by) {
            EditorGraphics.this.helpScroll = Math.max(0,
                    Math.min(this.helpRows.size() - 4, EditorGraphics.this.helpScroll + by));
        }

        private void snapshot() {
            EditorGraphics.this.undo.push(new ArrayList<>(this.program.source));
            if (EditorGraphics.this.undo.size() > 40) EditorGraphics.this.undo.removeLast();
        }

        private void undo() {
            if (EditorGraphics.this.undo.isEmpty()) return;
            this.program.source.clear();
            this.program.source.addAll(EditorGraphics.this.undo.pop());
            this.select(this.program.current);
        }

        private void move(int by) {
            int to = this.program.current + by;
            if (to < 0 || to >= this.program.source.size()) return;
            this.snapshot();
            java.util.Collections.swap(this.program.source, this.program.current, to);
            this.select(to);
        }

        private void visibility() {
            for (int page = 0; page < 5; page++) {
                for (ComputerButton button : this.bar[page]) button.visible = page == EditorGraphics.this.tools;
            }
            this.up.visible = this.down.visible = EditorGraphics.this.help;
        }

        private ComputerButton button(String label, int width, Runnable action) {
            return this.addWidget(new ComputerButton(width, 13, Component.literal(label), b -> action.run()));
        }

        private void send(String source) {
            if (this.program.site.isEmpty()) {
                this.program.note = "Type a domain first";
                return;
            }
            this.program.note = "Sending...";
            Look.send(this.program.getComputer().getComputerPos(), "kv_cmd", BlockPos.ZERO,
                    "edit:" + this.program.site, source);
        }

        private void select(int index) {
            this.program.current = Math.max(0, Math.min(this.program.source.size() - 1, index));
            this.selecting = true;
            this.line.setValue(this.program.source.get(this.program.current));
            this.selecting = false;
            this.typing = false;
        }

        private void insert(String text) {
            this.snapshot();
            this.program.source.add(this.program.current + 1, text);
            this.select(this.program.current + 1);
        }

        private void remove() {
            this.snapshot();
            if (this.program.source.size() > 1) this.program.source.remove(this.program.current);
            else this.program.source.set(0, "");
            this.select(this.program.current - 1);
        }

        @Override
        public void updateWidgets(int x, int y) {
            this.site.setPosition(x + 2, y + 1);
            this.load.setPosition(x + 89, y + 1);
            this.save.setPosition(x + 126, y + 1);
            this.view.setPosition(x + 163, y + 1);
            this.hint.setPosition(x + 185, y + 57);
            this.up.setPosition(x + 188, y + 16);
            this.down.setPosition(x + 188, y + 42);
            this.line.setPosition(x + 2, y + 71);
            for (ComputerButton[] page : this.bar) {
                int left = x + 2;
                for (ComputerButton button : page) {
                    button.setPosition(left, y + 86);
                    left += button.getWidth() + 1;
                }
            }
            this.more.setPosition(x + 181, y + 86);
            this.visibility();
        }

        @Override
        public void tick() {
            this.visibility();
            if (this.seen == this.program.replies) return;
            this.seen = this.program.replies;
            String reply = this.program.value;
            int end = reply.indexOf('\n');
            int tab = reply.indexOf('\t');
            if (!this.program.status.equals("cmd") || !reply.startsWith("edit:") || tab < 0 || end < tab) {
                this.program.note = Look.text(this.program.status);
                return;
            }
            this.program.note = reply.substring(tab + 1, end);
            String content = reply.substring(end + 1);
            if (!content.isEmpty()) {
                this.snapshot();
                this.program.source.clear();
                this.program.source.addAll(List.of(content.split("\\\\n")));
                if (this.program.source.isEmpty()) this.program.source.add("");
                this.select(0);
            }
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick) {
            Font font = Minecraft.getInstance().font;
            graphics.fill(0, 0, 200, 100, 0xFF1E1E1E);
            int first = Math.max(0, this.program.current - ROWS + 2);
            int width = EditorGraphics.this.help ? 104 : 200;
            if (EditorGraphics.this.help) {
                graphics.fill(106, 15, 200, 56, 0xFF303040);
                for (int i = 0; i < 4 && EditorGraphics.this.helpScroll + i < this.helpRows.size(); i++) {
                    graphics.text(font, this.helpRows.get(EditorGraphics.this.helpScroll + i), 108, 18 + i * 9,
                            0xFFE8E8A0, false);
                }
            }
            for (int i = 0; i < ROWS - 1 && first + i < this.program.source.size(); i++) {
                int y = 17 + i * 9;
                if (first + i == this.program.current) graphics.fill(0, y - 1, width, y + 8, 0xFF2D4F7C);
                String text = (first + i + 1) + "  " + this.program.source.get(first + i);
                graphics.text(font, font.plainSubstrByWidth(text, width - 4), 2, y, 0xFFD4D4D4, false);
            }
            graphics.text(font, font.plainSubstrByWidth(this.program.note, 180), 2, 62, 0xFF6A9955, false);
        }

        private final class Line extends SafeEditBox {
            private Line() {
                super(196, 1000, "Line");
            }

            @Override
            public boolean keyPressed(KeyEvent event) {
                if (this.canConsumeInput()) {
                    switch (event.key()) {
                        case 257, 335 -> { Editor.this.insert(""); return true; }
                        case 265 -> { Editor.this.select(Editor.this.program.current - 1); return true; }
                        case 264 -> { Editor.this.select(Editor.this.program.current + 1); return true; }
                        case 259 -> {
                            if (this.getValue().isEmpty()) {
                                Editor.this.remove();
                                return true;
                            }
                        }
                        default -> { }
                    }
                }
                return super.keyPressed(event);
            }
        }
    }
}
