package hub.quot736.serverrack.network;

import com.mrcrayfish.furniture.refurbished.blockentity.ComputerBlockEntity;
import hub.quot736.serverrack.access.Orgs;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity.Message;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The in-game internet: addresses, domains, sites, providers and mail.
 * Rack settings are records whose keys start with "@"; site pages are the keys "www" and "www/page".
 */
final class Web {
    private static final String ISP_KEY = "server_rack_bridge:isp";
    private static final String DOMAIN = "@domain";
    private static final String PROVIDER = "@isp";
    private static final String MAIL = "mail";
    private static final Pattern LINK = Pattern.compile("\\[([^\\]\\s]+)]");

    static String address(BlockPos pos) {
        int hash = Long.hashCode(pos.asLong());
        return "10." + (hash >> 16 & 255) + "." + (hash >> 8 & 255) + "." + (hash & 255);
    }

    /** Working global racks of companies that switched "isp on". */
    private static List<String> providers(ServerPlayer player) {
        return ServerRackBlockEntity.allServers(player.level().getServer()).stream()
                .filter(r -> r.isGlobal() && !r.owner().isEmpty() && r.getValue(PROVIDER).isPresent())
                .map(ServerRackBlockEntity::owner).distinct().sorted().toList();
    }

    private static boolean online(ServerPlayer player, ComputerBlockEntity computer) {
        return providers(player).contains(computer.getPersistentData().getStringOr(ISP_KEY, ""));
    }

    /** A rack is reachable over the wire in the same network, or over the internet if it is global. */
    private static boolean reachable(ServerPlayer player, ComputerBlockEntity computer, ServerRackBlockEntity rack) {
        if (rack.isGlobal()) return online(player, computer);
        return Net.connectedRacks(computer).contains(rack)
                && rack.network().equals(computer.getPersistentData()
                        .getStringOr(hub.quot736.serverrack.access.RackCommands.NETWORK_KEY, ""));
    }

    /** Finds a working rack by domain or address. */
    private static ServerRackBlockEntity resolve(ServerPlayer player, String host) {
        var server = player.level().getServer();
        String name = Orgs.key(host);
        String owner = Orgs.domainOwner(server, name);
        return ServerRackBlockEntity.allServers(server).stream()
                .filter(r -> address(r.getBlockPos()).equals(name)
                        || !owner.isEmpty() && r.owner().equals(owner)
                        && r.getValue(DOMAIN).orElse("").equals(name))
                .findFirst().orElse(null);
    }

    /** Returns null if the command is not an internet command. */
    static String computer(ServerPlayer player, ComputerBlockEntity computer, String command, String args) {
        var data = computer.getPersistentData();
        switch (command) {
            case "ping", "nslookup" -> {
                if (args.isEmpty()) return command + " <домен или адрес>";
                ServerRackBlockEntity rack = resolve(player, args);
                if (rack == null) return "Узел не найден или выключен.";
                String ip = address(rack.getBlockPos());
                if (command.equals("nslookup")) return args + " -> " + ip;
                return reachable(player, computer, rack) ? "Ответ от " + ip + ": время<1мс"
                        : "Превышен интервал ожидания. Проверьте isp.";
            }
            case "isp" -> {
                if (args.equals("list")) {
                    List<String> list = providers(player);
                    return list.isEmpty() ? "Провайдеров нет." : String.join("\n", list);
                }
                if (args.equals("off")) {
                    data.putString(ISP_KEY, "");
                    computer.setChanged();
                    return "Отключено от интернета.";
                }
                if (args.startsWith("connect ")) {
                    String name = Orgs.key(args.substring(8));
                    if (!providers(player).contains(name)) return "Нет такого провайдера.";
                    data.putString(ISP_KEY, name);
                    computer.setChanged();
                    return "Подключено к интернету через " + name;
                }
                return "isp list | connect <имя> | off. Сейчас: " + data.getStringOr(ISP_KEY, "нет");
            }
            case "mail" -> {
                return mail(player, computer, args);
            }
            default -> {
                return null;
            }
        }
    }

    private static String mail(ServerPlayer player, ComputerBlockEntity computer, String args) {
        String me = player.getName().getString();
        if (args.startsWith("send ")) {
            String[] parts = args.substring(5).split(" ", 2);
            int at = parts[0].indexOf('@');
            if (parts.length < 2 || at < 1) return "mail send <ник>@<домен> <текст>";
            ServerRackBlockEntity rack = resolve(player, parts[0].substring(at + 1));
            if (rack == null || !reachable(player, computer, rack)) return "Почтовый сервер недоступен.";
            String text = parts[1].length() > rack.stats().textLimit()
                    ? parts[1].substring(0, rack.stats().textLimit()) : parts[1];
            Message letter = new Message(System.currentTimeMillis(), me, parts[0].substring(0, at), MAIL, text);
            return rack.addMessage(letter) ? "Письмо отправлено." : "Диск сервера заполнен.";
        }
        if (!args.isEmpty()) return "mail  |  mail send <ник>@<домен> <текст>";
        StringBuilder out = new StringBuilder();
        for (ServerRackBlockEntity rack : ServerRackBlockEntity.allServers(player.level().getServer())) {
            if (!reachable(player, computer, rack)) continue;
            for (Message m : rack.messages()) {
                if (m.pc().equals(MAIL) && m.to().equalsIgnoreCase(me)) {
                    out.append("От ").append(m.from()).append(": ").append(m.text()).append('\n');
                }
            }
        }
        return out.isEmpty() ? "Писем нет." : out.toString().stripTrailing();
    }

    /** Server console commands. Returns null if the command is not one of them. */
    static String server(ServerPlayer player, ServerRackBlockEntity rack, String command, String args) {
        if (!command.equals("domain") && !command.equals("isp")) return null;
        if (rack.owner().isEmpty()) return "Сначала назначьте владельца: /srb claim <компания>";
        String value;
        if (command.equals("isp")) {
            if (!rack.isGlobal()) return "Провайдером может быть только Global-стойка.";
            if (args.equals("off")) return rack.deleteEntry(PROVIDER) ? "Провайдер выключен." : "Уже выключен.";
            if (!args.equals("on")) return "isp on | off";
            value = "on";
        } else {
            value = Orgs.key(args);
            if (!value.matches("[\\p{L}\\p{N}-]+(\\.[\\p{L}\\p{N}-]+)+") || value.length() > 40) {
                return "domain <имя.зона>";
            }
            var server = player.level().getServer();
            String owner = Orgs.domainOwner(server, value);
            if (!owner.isEmpty() && !owner.equals(rack.owner())) return "Домен занят: " + owner;
            Orgs.reserveDomain(server, value, rack.owner());
        }
        return switch (rack.writeEntry(command.equals("isp") ? PROVIDER : DOMAIN, value)) {
            case STORED -> "Готово.";
            default -> "Не удалось записать: проверьте диск и RAM.";
        };
    }

    /** current = "domain/page" or empty; input = an address, a link number or "home". */
    static String browse(ServerPlayer player, ComputerBlockEntity computer, String current, String input) {
        String target = input;
        if (input.matches("\\d{1,3}") && !current.isEmpty()) {
            List<String> links = links(page(player, computer, current));
            int index = Integer.parseInt(input) - 1;
            if (index < 0 || index >= links.size()) return result(current, "Нет ссылки " + input);
            target = links.get(index);
            // A link without a domain stays on the same site.
            if (!target.contains("/") && !target.contains(".")) {
                target = current.split("/", 2)[0] + "/" + target;
            }
        }
        String content = page(player, computer, target);
        if (content == null) return result(current, "Сайт не отвечает: " + target);
        Matcher matcher = LINK.matcher(content.replace("\\n", "\n"));
        StringBuilder shown = new StringBuilder();
        int number = 0;
        while (matcher.find()) {
            matcher.appendReplacement(shown, Matcher.quoteReplacement("[" + ++number + ": " + matcher.group(1) + "]"));
        }
        matcher.appendTail(shown);
        return result(target, "--- " + target + " ---\n" + shown);
    }

    private static String result(String current, String output) {
        return "web:" + current + "\twww>\n" + output;
    }

    private static String page(ServerPlayer player, ComputerBlockEntity computer, String address) {
        String[] parts = address.split("/", 2);
        ServerRackBlockEntity rack = resolve(player, parts[0]);
        if (rack == null || !reachable(player, computer, rack)) return null;
        String path = parts.length < 2 || parts[1].isEmpty() ? "www" : "www/" + parts[1];
        return rack.getValue(path).orElse(null);
    }

    private static List<String> links(String content) {
        List<String> result = new ArrayList<>();
        if (content != null) {
            Matcher matcher = LINK.matcher(content);
            while (matcher.find()) result.add(matcher.group(1));
        }
        return result;
    }
}
