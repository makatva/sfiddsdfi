package hub.quot736.serverrack.network;

import com.mrcrayfish.furniture.refurbished.blockentity.ComputerBlockEntity;
import hub.quot736.serverrack.access.Orgs;
import hub.quot736.serverrack.access.RackCommands;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The command line. The result is "session\tprompt" on the first line, then the output.
 * The session is the position of the connected server, or empty on the computer itself.
 */
final class Shell {
    static String run(ServerPlayer player, ComputerBlockEntity computer, String session, BlockPos selected, String line) {
        String text = line.strip();
        int space = text.indexOf(' ');
        String command = (space < 0 ? text : text.substring(0, space)).toLowerCase(Locale.ROOT);
        String args = space < 0 ? "" : text.substring(space + 1).strip();

        if (session.equals("srv")) {
            ServerRackBlockEntity rack = servers(player, computer).stream()
                    .filter(r -> r.getBlockPos().equals(selected)).findFirst().orElse(null);
            if (rack == null) return computerPrompt("Соединение с сервером потеряно.");
            if (command.equals("exit")) return computerPrompt("Отключено.");
            String internet = Web.server(player, rack, command, args);
            return serverPrompt(rack, internet != null ? internet : server(player, rack, command, args));
        }
        return computer(player, computer, command, args);
    }

    private static String computerPrompt(String output) { return "\tC:\\>\n" + output; }

    private static String serverPrompt(ServerRackBlockEntity rack, String output) {
        return "srv:" + rack.getBlockPos().asLong() + "\t" + title(rack) + ">\n" + output;
    }

    private static String title(ServerRackBlockEntity rack) {
        return rack.label().isEmpty() ? "SERVER" : rack.label();
    }

    private static List<ServerRackBlockEntity> servers(ServerPlayer player, ComputerBlockEntity computer) {
        List<ServerRackBlockEntity> result = new ArrayList<>(Net.connectedRacks(computer).stream()
                .filter(r -> !r.isGlobal() && r.isWorking() && Net.visible(player, computer, r)).toList());
        ServerRackBlockEntity.globalServers(player.level().getServer()).stream()
                .filter(r -> Net.allowed(player, r)).forEach(result::add);
        return result;
    }

    private static String computer(ServerPlayer player, ComputerBlockEntity computer, String command, String args) {
        var data = computer.getPersistentData();
        String name = data.getStringOr(Net.NAME_KEY, "");
        if (name.isEmpty()) name = "PC-" + Math.floorMod(computer.getComputerPos().hashCode(), 10000);
        String internet = Web.computer(player, computer, command, args);
        if (internet != null) return computerPrompt(internet);
        return computerPrompt(switch (command) {
            case "" -> "";
            case "help" -> "help  ver  cls  time  echo  hostname\nrename <имя>   имя компьютера\n"
                    + "ipconfig       сеть компьютера\nnetset <сеть> <пароль>  сменить сеть (- сброс)\n"
                    + "net view       список серверов\nping nslookup  проверка узла\nisp            провайдер\nmail           почта\nhistory        история поиска\nconnect <№>    консоль сервера";
            case "ver" -> "Server Rack OS [Version 0.8.0]";
            case "time" -> LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss"));
            case "echo" -> args;
            case "hostname" -> name;
            case "rename" -> {
                if (args.isEmpty()) yield "rename <имя>";
                data.putString(Net.NAME_KEY, args.length() > 16 ? args.substring(0, 16) : args);
                computer.setChanged();
                yield "Готово.";
            }
            case "ipconfig" -> "Имя: " + name + "\nСеть: " + data.getStringOr(RackCommands.NETWORK_KEY, "")
                    + "\nIP: " + Web.address(computer.getComputerPos());
            case "netset" -> {
                String[] parts = args.split(" ", 2);
                String network = parts[0].equals("-") ? "" : Orgs.key(parts[0]);
                if (args.isEmpty() || !network.isEmpty() && parts.length < 2) yield "netset <сеть> <пароль>";
                if (!network.isEmpty() && !Orgs.joinNetwork(player.level().getServer(), network, parts[1])) {
                    yield "Неверный пароль сети.";
                }
                data.putString(RackCommands.NETWORK_KEY, network);
                computer.setChanged();
                yield "Готово.";
            }
            case "net", "connect" -> {
                List<ServerRackBlockEntity> list = servers(player, computer);
                if (command.equals("net")) {
                    if (!args.equalsIgnoreCase("view")) yield "net view";
                    StringBuilder out = new StringBuilder(list.isEmpty() ? "Серверы не найдены." : "");
                    for (int i = 0; i < list.size(); i++) {
                        ServerRackBlockEntity r = list.get(i);
                        out.append(i + 1).append(". ").append(title(r)).append(r.isGlobal() ? " GLOBAL " : " LOCAL ")
                                .append(r.getBlockPos().toShortString()).append('\n');
                    }
                    yield out.toString().stripTrailing();
                }
                yield "connect <номер из net view>";
            }
            default -> "\"" + command + "\" не является командой. Введите help.";
        });
    }

    /** Connecting changes the prompt, so it is handled apart from the other computer commands. */
    static String connect(ServerPlayer player, ComputerBlockEntity computer, String args) {
        List<ServerRackBlockEntity> list = servers(player, computer);
        for (int i = 0; i < list.size(); i++) {
            ServerRackBlockEntity rack = list.get(i);
            if (args.equals(Integer.toString(i + 1)) || args.equalsIgnoreCase(rack.label())) {
                return serverPrompt(rack, "Подключено. Введите help.");
            }
        }
        return computerPrompt("Сервер не найден. Смотрите net view.");
    }

    private static String server(ServerPlayer player, ServerRackBlockEntity rack, String command, String args) {
        return switch (command) {
            case "" -> "";
            case "help" -> "dir              список ключей\ntype <ключ>      показать значение\n"
                    + "set <ключ>=<знач> записать\ndel <ключ>       удалить\nfind <текст>     поиск\n"
                    + "systeminfo       диск и нагрев\ndomain <имя.зона>\nisp on|off       провайдер\nisp log [пк]     кто что искал\nblock/unblock <домен>  чёрный список\nblacklist        список\ndisable/enable <домен>  выключить\ndisabled         отключённые\nads buy <домен>  реклама\nads list | price <$>\nset www=<текст>  сайт\ncls   exit";
            case "dir" -> {
                StringBuilder out = new StringBuilder();
                rack.entries().forEach((k, v) -> out.append(k).append("  (").append(v.length()).append(")\n"));
                yield out.append("Записей: ").append(rack.entries().size()).toString();
            }
            case "type" -> rack.getValue(args).orElse("Ключ не найден.");
            case "set" -> {
                int eq = args.indexOf('=');
                if (eq < 1 || args.startsWith("@")) yield "set <ключ>=<значение>";
                if (Market.locked(player.level().getServer(), rack, args.substring(0, eq).strip())) {
                    yield "Домен отключён владельцем.";
                }
                yield switch (rack.writeEntry(args.substring(0, eq).strip(), args.substring(eq + 1).strip())) {
                    case STORED -> "Записано.";
                    case FULL -> "Диск заполнен.";
                    case INVALID_KEY -> "Неверный ключ.";
                    case INVALID_VALUE -> "Значение слишком длинное для этой RAM.";
                };
            }
            case "del" -> !args.startsWith("@") && rack.deleteEntry(args) ? "Удалено." : "Ключ не найден.";
            case "find" -> {
                StringBuilder out = new StringBuilder();
                String query = args.toLowerCase(Locale.ROOT);
                rack.entries().forEach((k, v) -> {
                    if ((k + " " + v).toLowerCase(Locale.ROOT).contains(query)) {
                        out.append(k).append(" = ").append(v).append('\n');
                    }
                });
                yield out.isEmpty() ? "Ничего не найдено." : out.toString().stripTrailing();
            }
            case "systeminfo" -> "Диск: " + rack.used() + "/" + rack.stats().records()
                    + "\nRAM: " + rack.stats().textLimit() + " символов\nНагрев: " + rack.heat()
                    + "%\nВладелец: " + rack.owner() + "\nСеть: " + rack.network();
            default -> "\"" + command + "\" не является командой. Введите help.";
        };
    }
}
