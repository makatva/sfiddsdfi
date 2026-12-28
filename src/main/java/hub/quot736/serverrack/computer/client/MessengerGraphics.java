package hub.quot736.serverrack.computer.client;

import com.mrcrayfish.furniture.refurbished.computer.client.DisplayableProgram;
import com.mrcrayfish.furniture.refurbished.computer.client.Scene;
import com.mrcrayfish.furniture.refurbished.computer.client.widget.ComputerButton;
import hub.quot736.serverrack.computer.MessengerProgram;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class MessengerGraphics extends DisplayableProgram<MessengerProgram> {
    private static final String[] MODES = {"local", "global", "private"};

    public MessengerGraphics(MessengerProgram program) {
        super(program, 200, 100);
        Look.send(program.getComputer().getComputerPos(), "hello", program.getComputer().getComputerPos(), "", "");
        this.setScene(new Chat(this, program));
    }

    private void showChat(MessengerProgram program) { this.setScene(new Chat(this, program)); }
    private void showSettings(MessengerProgram program) { this.setScene(new Settings(this, program)); }
    private void recolor() { this.setWindowBackgroundColour(Look.THEMES[Look.theme()][0]); }

    private static void send(MessengerProgram program, String action, String a, String b) {
        var pos = program.getComputer().getComputerPos();
        Look.send(pos, action, pos, a, b);
    }

    private static final class Chat extends Scene {
        private final MessengerGraphics window;
        private final MessengerProgram program;
        private final EditBox input;
        private final EditBox target;
        private final ComputerButton mode;
        private final ComputerButton send;
        private final ComputerButton settings;
        private int selected;
        private int timer = 9;

        private Chat(MessengerGraphics window, MessengerProgram program) {
            this.window = window;
            this.program = program;
            this.input = this.addWidget(new SafeEditBox(124, 500, "Message"));
            this.target = this.addWidget(new SafeEditBox(92, 16, "Nickname"));
            this.mode = this.addWidget(new ComputerButton(70, 14, Look.component("local"), button -> {
                this.selected = (this.selected + 1) % MODES.length;
                this.program.log = "";
                this.timer = 9;
            }));
            this.send = this.addWidget(new ComputerButton(34, 14, Look.component("send"), button -> {
                if (this.input.getValue().isBlank()) return;
                MessengerGraphics.send(this.program, "chat_send", this.channel(), this.input.getValue());
                this.input.setValue("");
            }));
            this.settings = this.addWidget(new ComputerButton(28, 14, Component.literal("⚙"),
                    button -> this.window.showSettings(this.program)));
        }

        private String channel() {
            return this.selected == 2 ? "dm:" + this.target.getValue().strip() : MODES[this.selected];
        }

        @Override
        public void updateWidgets(int x, int y) {
            this.mode.setPosition(x + 4, y + 3);
            this.target.setPosition(x + 104, y + 3);
            this.input.setPosition(x + 4, y + 83);
            this.send.setPosition(x + 131, y + 83);
            this.settings.setPosition(x + 168, y + 83);
        }

        @Override
        public void tick() {
            this.mode.setMessage(Look.component(MODES[this.selected]));
            this.send.setMessage(Look.component("send"));
            if (++this.timer >= 10) {
                this.timer = 0;
                MessengerGraphics.send(this.program, "chat_get", this.channel(), "");
            }
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick) {
            Font font = Minecraft.getInstance().font;
            int[] theme = Look.THEMES[Look.theme()];
            this.window.recolor();
            Look.background(graphics);
            graphics.fill(2, 20, 198, 80, theme[1]);
            if (this.selected == 2) graphics.text(font, Look.text("to") + ":", 78, 7, 0xFFFFFFFF, false);

            List<String> lines = new ArrayList<>();
            for (String raw : this.program.log.split("\n")) {
                String message = raw.startsWith("!") ? Look.text(raw) : raw;
                int start = 0;
                for (int end = 1; end <= message.length(); end++) {
                    if (end - start > 1 && font.width(message.substring(start, end)) > 190) {
                        lines.add(message.substring(start, end - 1));
                        start = end - 1;
                    }
                }
                if (start < message.length()) lines.add(message.substring(start));
            }
            int y = 23;
            for (int i = Math.max(0, lines.size() - 6); i < lines.size(); i++, y += 9) {
                graphics.text(font, lines.get(i), 5, y, theme[2], false);
            }
        }
    }

    private static final class Settings extends Scene {
        private final MessengerGraphics window;
        private final EditBox name;
        private final ComputerButton rename;
        private final ComputerButton theme;
        private final ComputerButton wallpaper;
        private final ComputerButton language;
        private final ComputerButton back;

        private Settings(MessengerGraphics window, MessengerProgram program) {
            this.window = window;
            this.name = this.addWidget(new SafeEditBox(88, 16, "PC name"));
            this.name.setValue(program.pcName);
            this.rename = this.addWidget(new ComputerButton(58, 14, Look.component("rename"), button -> {
                MessengerGraphics.send(program, "rename", this.name.getValue(), "");
                program.pcName = this.name.getValue();
            }));
            this.theme = this.addWidget(new ComputerButton(150, 14, Component.literal(""), button -> {
                int p = Look.prefs();
                MessengerGraphics.send(program, "prefs",
                        Integer.toString(p - p % 10 + (Look.theme() + 1) % Look.THEMES.length), "");
            }));
            this.wallpaper = this.addWidget(new ComputerButton(150, 14, Component.literal(""), button -> {
                int p = Look.prefs();
                MessengerGraphics.send(program, "prefs",
                        Integer.toString(p - p / 10 % 10 * 10 + (Look.wallpaper() + 1) % Look.WALLPAPERS * 10), "");
            }));
            this.language = this.addWidget(new ComputerButton(150, 14, Component.literal(""), button ->
                    MessengerGraphics.send(program, "prefs",
                            Integer.toString(Look.prefs() % 100 + (1 - Look.language()) * 100), "")));
            this.back = this.addWidget(new ComputerButton(150, 14, Component.literal(""),
                    button -> this.window.showChat(program)));
        }

        @Override
        public void updateWidgets(int x, int y) {
            this.name.setPosition(x + 25, y + 6);
            this.rename.setPosition(x + 117, y + 6);
            this.theme.setPosition(x + 25, y + 24);
            this.wallpaper.setPosition(x + 25, y + 42);
            this.language.setPosition(x + 25, y + 60);
            this.back.setPosition(x + 25, y + 80);
        }

        @Override
        public void tick() {
            this.rename.setMessage(Look.component("rename"));
            this.theme.setMessage(Component.literal(Look.text("theme") + ": " + Look.text("t" + Look.theme())));
            this.wallpaper.setMessage(Component.literal(
                    Look.text("wallpaper") + ": " + Look.text("w" + Look.wallpaper())));
            this.language.setMessage(Look.component("language"));
            this.back.setMessage(Look.component("back"));
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick) {
            this.window.recolor();
            Look.background(graphics);
        }
    }
}
