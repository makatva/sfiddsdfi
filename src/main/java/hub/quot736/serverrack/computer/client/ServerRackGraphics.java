package hub.quot736.serverrack.computer.client;

import com.mrcrayfish.furniture.refurbished.computer.client.DisplayableProgram;
import com.mrcrayfish.furniture.refurbished.computer.client.Scene;
import hub.quot736.serverrack.computer.ServerRackProgram;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

/** A command line: Enter runs, Up and Down recall commands, PageUp and PageDown scroll. */
public final class ServerRackGraphics<T extends ServerRackProgram> extends DisplayableProgram<T> {
    public ServerRackGraphics(T program) {
        super(program, 200, 100);
        BlockPos pos = program.getComputer().getComputerPos();
        Look.send(pos, "hello", pos, "", "");
        this.setScene(new Console(program));
    }

    private static final class Console extends Scene {
        private static final int ROWS = 8;
        private final ServerRackProgram program;
        private final Input input;
        private int seen;
        private int scroll;
        private int recall;

        private Console(ServerRackProgram program) {
            this.program = program;
            this.seen = program.replies;
            this.recall = program.history.size();
            if (program.lines.isEmpty()) this.print(program.session.startsWith("web:")
                    ? "Браузер. Введите домен или номер ссылки." : "Server Rack OS. Введите help.");
            this.input = this.addWidget(new Input());
        }

        private void print(String text) {
            Font font = Minecraft.getInstance().font;
            for (String line : text.split("\n")) {
                do {
                    String part = font.plainSubstrByWidth(line, 192);
                    if (part.isEmpty()) part = line;
                    this.program.lines.add(part);
                    line = line.substring(part.length());
                } while (!line.isEmpty());
            }
            while (this.program.lines.size() > 200) this.program.lines.remove(0);
            this.scroll = 0;
        }

        private void submit() {
            String line = this.input.getValue().strip();
            this.input.setValue("");
            if (line.isEmpty()) return;
            // Network passwords stay off the screen and out of the command history.
            String shown = line.replaceFirst("(?i)^(netset\\s+\\S+\\s+).+$", "$1****");
            this.program.history.add(shown);
            this.recall = this.program.history.size();
            this.print(this.program.prompt + " " + shown);
            if (line.equalsIgnoreCase("cls")) {
                this.program.lines.clear();
                return;
            }
            Look.send(this.program.getComputer().getComputerPos(), "kv_cmd", this.program.server,
                    this.program.session, line);
        }

        private void recall(int by) {
            List<String> history = this.program.history;
            this.recall = Math.max(0, Math.min(history.size(), this.recall + by));
            this.input.setValue(this.recall == history.size() ? "" : history.get(this.recall));
        }

        /** The reply starts with "session\tprompt", where the session is empty or "srv:position". */
        private void receive(String reply) {
            int end = reply.indexOf('\n');
            int tab = reply.indexOf('\t');
            if (tab < 0 || end < tab) return;
            String session = reply.substring(0, tab);
            this.program.prompt = reply.substring(tab + 1, end);
            boolean server = session.startsWith("srv:");
            this.program.session = server ? "srv" : session;
            this.program.server = server ? BlockPos.of(Long.parseLong(session.substring(4))) : BlockPos.ZERO;
            String output = reply.substring(end + 1);
            if (!output.isEmpty()) this.print(output);
        }

        @Override
        public void updateWidgets(int x, int y) {
            this.input.setPosition(x + 2, y + 85);
        }

        @Override
        public void tick() {
            if (this.seen != this.program.replies) {
                this.seen = this.program.replies;
                if (this.program.status.equals("cmd")) this.receive(this.program.value);
                else this.print(Look.text(this.program.status));
            }
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick) {
            Font font = Minecraft.getInstance().font;
            graphics.fill(0, 0, 200, 100, 0xFF0C0C0C);
            List<String> lines = new ArrayList<>(this.program.lines);
            lines.add(this.program.prompt);
            int last = Math.max(Math.min(ROWS, lines.size()), lines.size() - this.scroll);
            int first = Math.max(0, last - ROWS);
            for (int i = first; i < last; i++) {
                graphics.text(font, lines.get(i), 3, 2 + (i - first) * 10, 0xFFCCCCCC, false);
            }
        }

        private final class Input extends SafeEditBox {
            private Input() {
                super(196, 8000, "Command");
            }

            @Override
            public boolean keyPressed(KeyEvent event) {
                if (this.canConsumeInput()) {
                    switch (event.key()) {
                        case 257, 335 -> { Console.this.submit(); return true; }
                        case 265 -> { Console.this.recall(-1); return true; }
                        case 264 -> { Console.this.recall(1); return true; }
                        case 266 -> {
                            Console.this.scroll = Math.min(Console.this.program.lines.size(), Console.this.scroll + 4);
                            return true;
                        }
                        case 267 -> { Console.this.scroll = Math.max(0, Console.this.scroll - 4); return true; }
                        default -> { }
                    }
                }
                return super.keyPressed(event);
            }
        }
    }
}
