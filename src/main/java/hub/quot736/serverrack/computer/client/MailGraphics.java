package hub.quot736.serverrack.computer.client;

import com.mrcrayfish.furniture.refurbished.computer.client.DisplayableProgram;
import com.mrcrayfish.furniture.refurbished.computer.client.Scene;
import com.mrcrayfish.furniture.refurbished.computer.client.widget.ComputerButton;
import hub.quot736.serverrack.computer.MailProgram;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Top: address management. Middle: letters. Bottom: recipient and text. */
public final class MailGraphics extends DisplayableProgram<MailProgram> {
    private static final int ROWS = 4;

    public MailGraphics(MailProgram program) {
        super(program, 200, 100);
        BlockPos pos = program.getComputer().getComputerPos();
        Look.send(pos, "hello", pos, "", "");
        this.setScene(new Inbox(program));
    }

    private static final class Inbox extends Scene {
        private final MailProgram program;
        private final SafeEditBox name;
        private final SafeEditBox to;
        private final SafeEditBox text;
        private final ComputerButton[] buttons;
        private final List<String> boxes = new ArrayList<>(List.of(""));
        private final List<String> rows = new ArrayList<>();
        private String status = "";
        private int scroll;
        private int seen;

        private Inbox(MailProgram program) {
            this.program = program;
            this.seen = program.replies;
            this.name = this.addWidget(new SafeEditBox(106, 61, "Address"));
            this.to = this.addWidget(new SafeEditBox(70, 61, "To"));
            this.text = this.addWidget(new SafeEditBox(96, 200, "Text"));
            this.buttons = new ComputerButton[] {
                    this.button("+", 14, () -> this.send("new", this.name.getValue())),
                    this.button("Изм", 24, () -> this.send("rename", this.name.getValue())),
                    this.button("Удал", 28, () -> this.send("delete", "")),
                    this.button("<", 14, () -> this.turn(-1)),
                    this.button(">", 14, () -> this.turn(1)),
                    this.button("^", 12, () -> this.scroll = Math.max(0, this.scroll - 1)),
                    this.button("v", 12, () -> this.scroll = Math.max(0, Math.min(this.rows.size() - ROWS, this.scroll + 1))),
                    this.button("Отпр", 28, () -> this.send("send",
                            this.to.getValue().strip() + " " + this.text.getValue().strip()))};
            this.send("open", "");
        }

        private ComputerButton button(String label, int width, Runnable action) {
            return this.addWidget(new ComputerButton(width, 13, Component.literal(label), b -> action.run()));
        }

        private void send(String op, String arg) {
            Look.send(this.program.getComputer().getComputerPos(), "kv_cmd", BlockPos.ZERO,
                    "mail:" + op + ":" + this.program.box, arg);
        }

        private void turn(int by) {
            int index = Math.floorMod(this.boxes.indexOf(this.program.box) + by, this.boxes.size());
            this.program.box = this.boxes.get(index);
            this.send("open", "");
        }

        @Override
        public void updateWidgets(int x, int y) {
            this.name.setPosition(x + 2, y + 1);
            this.buttons[0].setPosition(x + 112, y + 1);
            this.buttons[1].setPosition(x + 130, y + 1);
            this.buttons[2].setPosition(x + 158, y + 1);
            this.buttons[3].setPosition(x + 2, y + 17);
            this.buttons[4].setPosition(x + 184, y + 17);
            this.buttons[5].setPosition(x + 186, y + 33);
            this.buttons[6].setPosition(x + 186, y + 60);
            this.to.setPosition(x + 2, y + 84);
            this.text.setPosition(x + 74, y + 84);
            this.buttons[7].setPosition(x + 171, y + 84);
        }

        /** The reply is "mail:box\tstatus", the addresses, then one letter per line. */
        @Override
        public void tick() {
            if (this.seen == this.program.replies) return;
            this.seen = this.program.replies;
            String reply = this.program.value;
            int tab = reply.indexOf('\t');
            if (!this.program.status.equals("cmd") || !reply.startsWith("mail:") || tab < 0) {
                this.status = Look.text(this.program.status);
                return;
            }
            String[] lines = reply.substring(tab + 1).split("\n", -1);
            this.program.box = reply.substring(5, tab);
            this.status = lines[0];
            this.boxes.clear();
            this.boxes.add("");
            if (lines.length > 1) {
                for (String box : lines[1].split(" ")) if (!box.isEmpty()) this.boxes.add(box);
            }
            if (this.status.equals("Отправлено")) this.text.setValue("");
            Font font = Minecraft.getInstance().font;
            this.rows.clear();
            for (int i = 2; i < lines.length; i++) {
                String rest = lines[i];
                while (!rest.isEmpty()) {
                    String part = font.plainSubstrByWidth(rest, 180);
                    if (part.isEmpty()) part = rest;
                    this.rows.add(part);
                    rest = rest.substring(part.length());
                }
            }
            this.scroll = 0;
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick) {
            Font font = Minecraft.getInstance().font;
            graphics.fill(0, 0, 200, 100, 0xFF303030);
            String title = this.program.box.isEmpty() ? "Основной" : this.program.box;
            graphics.text(font, font.plainSubstrByWidth(title, 164), 19, 20, 0xFFFFFFFF, false);
            graphics.fill(0, 32, 184, 74, 0xFFF4F4F4);
            for (int i = 0; i < ROWS && this.scroll + i < this.rows.size(); i++) {
                graphics.text(font, this.rows.get(this.scroll + i), 2, 35 + i * 10, 0xFF202020, false);
            }
            String note = this.status.isEmpty() && this.rows.isEmpty() ? "Писем нет" : this.status;
            graphics.text(font, note, 2, 75, 0xFF8FD18F, false);
        }
    }
}
