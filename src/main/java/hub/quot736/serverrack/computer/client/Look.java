package hub.quot736.serverrack.computer.client;

import com.mrcrayfish.furniture.refurbished.inventory.ComputerMenu;
import hub.quot736.serverrack.network.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.HashMap;
import java.util.Map;

/** Language, theme and wallpaper of the open computer. */
final class Look {
    private static final Map<String, String[]> TEXT = new HashMap<>();

    private static void add(String key, String en, String ru) {
        TEXT.put(key, new String[] {en, ru});
    }

    static {
        add("key", "Key", "Ключ");
        add("value", "Value", "Значение");
        add("read_button", "Read", "Читать");
        add("write", "Write", "Записать");
        add("no_rack", "No powered server linked", "Нет сервера с питанием");
        add("rack", "Server", "Сервер");
        add("message", "Message", "Сообщение");
        add("send", "Send", "Отпр.");
        add("to", "Nickname", "Ник");
        add("local", "Local", "Локальная");
        add("global", "Global", "Общая");
        add("private", "Private", "Личные");
        add("pc_name", "PC name", "Имя ПК");
        add("rename", "Set name", "Задать имя");
        add("theme", "Theme", "Тема");
        add("wallpaper", "Wallpaper", "Обои");
        add("language", "Language: English", "Язык: русский");
        add("back", "Back", "Назад");
        add("t0", "Dark", "Тёмная");
        add("t1", "Light", "Светлая");
        add("t2", "Blue", "Синяя");
        add("t3", "Terminal", "Терминал");
        add("w0", "None", "Нет");
        add("w1", "Sunset", "Закат");
        add("w2", "Grid", "Сетка");
        add("w3", "Stars", "Звёзды");
        add("w4", "Hills", "Холмы");
        add("!off", "Computer has no power", "Компьютер без питания");
        add("!noserver", "No local server connected", "Нет локального сервера в сети");
        add("!noglobal", "No global server is running", "Нет работающего общего сервера");
        add("!full", "Server storage is full", "Хранилище сервера заполнено");
        add("ready", "Ready", "Готово");
        add("sending", "Sending...", "Отправка...");
        add("stored", "Value saved", "Данные сохранены");
        add("computer_unpowered", "Computer has no power", "Компьютер без питания");
        add("rack_unavailable", "Server is not available", "Сервер недоступен");
        add("no_parts", "Server needs CPU, RAM and drive", "Нужны CPU, RAM и диск");
        add("rack_full", "Server storage is full", "Хранилище заполнено");
        add("invalid_key", "Key must be 1-64 characters", "Ключ: 1-64 символа");
        add("invalid_value", "Value is too long for RAM", "Не хватает RAM для значения");
        add("key_not_found", "Key was not found", "Ключ не найден");
        add("read", "Value loaded", "Значение загружено");
    }

    // window background, panel, panel text
    static final int[][] THEMES = {
            {0xFF252830, 0xD0151515, 0xFFFFFFFF},
            {0xFF56606E, 0xE0EEF0F4, 0xFF202020},
            {0xFF1D3A66, 0xD00E2244, 0xFFDDEBFF},
            {0xFF07140A, 0xD0000000, 0xFF55FF77}};
    static final int WALLPAPERS = 5;

    static int prefs() {
        var player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu instanceof ComputerMenu menu) {
            return Net.CLIENT_PREFS.getOrDefault(menu.getComputer().getComputerPos(), 0);
        }
        return 0;
    }

    static int theme() { return prefs() % 10 % THEMES.length; }
    static int wallpaper() { return prefs() / 10 % 10 % WALLPAPERS; }
    static int language() { return prefs() / 100 % 2; }

    static String text(String key) {
        String[] value = TEXT.get(key);
        return value == null ? key : value[language()];
    }

    static Component component(String key) { return Component.literal(text(key)); }

    static void send(net.minecraft.core.BlockPos computer, String action, net.minecraft.core.BlockPos rack,
            String a, String b) {
        ClientPacketDistributor.sendToServer(new Net.Action(computer, action, rack, a, b));
    }

    static void background(GuiGraphicsExtractor g) {
        g.fill(0, 0, 200, 100, THEMES[theme()][0]);
        switch (wallpaper()) {
            case 1 -> {
                int[] c = {0xFF2B1B4A, 0xFF4A2259, 0xFF7A2E5C, 0xFFA8434F, 0xFFC46A3F};
                for (int i = 0; i < 5; i++) g.fill(0, i * 20, 200, i * 20 + 20, c[i]);
            }
            case 2 -> {
                for (int x = 0; x < 200; x += 10) g.fill(x, 0, x + 1, 100, 0x30FFFFFF);
                for (int y = 0; y < 100; y += 10) g.fill(0, y, 200, y + 1, 0x30FFFFFF);
            }
            case 3 -> {
                for (int i = 0; i < 45; i++) {
                    int x = (i * 73 + 11) % 198;
                    int y = (i * 41 + 7) % 98;
                    g.fill(x, y, x + 1, y + 1, 0xFFE8E8FF);
                }
            }
            case 4 -> {
                for (int x = 0; x < 200; x += 4) {
                    g.fill(x, 70 + Math.abs(x % 80 - 40) / 3, x + 4, 100, 0xFF2F6B3A);
                    g.fill(x, 84 + Math.abs((x + 40) % 100 - 50) / 5, x + 4, 100, 0xFF1F4A28);
                }
            }
            default -> {}
        }
    }
}
