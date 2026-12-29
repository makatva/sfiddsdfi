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

import java.util.List;

/** Write a page line by line: Enter adds a line, Up and Down move, Backspace removes an empty one. */
public final class EditorGraphics extends DisplayableProgram<EditorProgram> {
    private static final int ROWS = 6;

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
        private final ComputerButton[] inserts = new ComputerButton[6];
        private int seen = this.program.replies;

        private Editor() {
            this.site = this.addWidget(new SafeEditBox(100, 100, "Domain"));
            this.site.setValue(this.program.site);
            this.site.setResponder(text -> this.program.site = text.strip());
            this.load = this.button("Загр", 30, () -> this.send(""));
            this.save = this.button("Сохр", 30, () -> this.send(String.join("\\n", this.program.source)));
            this.view = this.button("Вид", 30, EditorGraphics.this::preview);
            this.line = this.addWidget(new Line());
            this.line.setValue(this.program.source.get(this.program.current));
            this.line.setResponder(text -> this.program.source.set(this.program.current, text));
            this.inserts[0] = this.button("Шапка", 34, () -> this.insert("header: Название"));
            this.inserts[1] = this.button("Меню", 32, () -> this.insert("menu: [Главная|home] [Цены|price]"));
            this.inserts[2] = this.button("Кнопка", 38, () -> this.insert("button: Далее|price"));
            this.inserts[3] = this.button("Значок", 38, () -> this.insert("icon: minecraft:diamond Алмаз"));
            this.inserts[4] = this.button("Фон", 24, () -> this.insert("bg: black"));
            this.inserts[5] = this.button("-стр", 24, this::remove);
        }

        private ComputerButton button(String label, int width, Runnable action) {
            return this.addWidget(new ComputerButton(width, 13, Component.literal(label), b -> action.run()));
        }

        private void send(String source) {
            if (this.program.site.isEmpty()) {
                this.program.note = "Сначала введите домен";
                return;
            }
            this.program.note = "Отправка...";
            Look.send(this.program.getComputer().getComputerPos(), "kv_cmd", BlockPos.ZERO,
                    "edit:" + this.program.site, source);
        }

        private void select(int index) {
            this.program.current = Math.max(0, Math.min(this.program.source.size() - 1, index));
            this.line.setValue(this.program.source.get(this.program.current));
        }

        private void insert(String text) {
            this.program.source.add(this.program.current + 1, text);
            this.select(this.program.current + 1);
        }

        private void remove() {
            if (this.program.source.size() > 1) this.program.source.remove(this.program.current);
            else this.program.source.set(0, "");
            this.select(this.program.current - 1);
        }

        @Override
        public void updateWidgets(int x, int y) {
            this.site.setPosition(x + 2, y + 1);
            this.load.setPosition(x + 105, y + 1);
            this.save.setPosition(x + 137, y + 1);
            this.view.setPosition(x + 169, y + 1);
            this.line.setPosition(x + 2, y + 71);
            int left = x + 2;
            for (ComputerButton button : this.inserts) {
                button.setPosition(left, y + 86);
                left += button.getWidth() + 1;
            }
        }

        @Override
        public void tick() {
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
            for (int i = 0; i < ROWS - 1 && first + i < this.program.source.size(); i++) {
                int y = 17 + i * 9;
                if (first + i == this.program.current) graphics.fill(0, y - 1, 200, y + 8, 0xFF2D4F7C);
                String text = (first + i + 1) + "  " + this.program.source.get(first + i);
                graphics.text(font, font.plainSubstrByWidth(text, 196), 2, y, 0xFFD4D4D4, false);
            }
            graphics.text(font, font.plainSubstrByWidth(this.program.note, 196), 2, 62, 0xFF6A9955, false);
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
