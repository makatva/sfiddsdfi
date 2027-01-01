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
import java.util.UUID;
import java.util.HashMap;
import java.util.Map;

/**
 * The command line. The result is "session\tprompt" on the first line, then the output.
 * The session is the position of the connected server, or empty on the computer itself.
 */
final class Shell {
    /** Password each player last got in with; changing it on the rack disconnects the others. */
    private static final Map<String, String> UNLOCKED = new HashMap<>();
    private static final Map<UUID, List<Long>> WRONG = new HashMap<>();

    /** The company owner always gets in, so a forgotten password can be reset. */
    private static boolean open(ServerPlayer player, ServerRackBlockEntity rack) {
        return rack.password().isEmpty()
                || Orgs.admin(player.level().getServer(), rack.owner(), player.getName().getString())
                || rack.password().equals(UNLOCKED.get(player.getUUID() + " " + rack.getBlockPos().asLong()));
    }

    private static String password(ServerPlayer player, ServerRackBlockEntity rack, String args) {
        if (rack.owner().isEmpty()) return "Assign an owner first: /srb claim <company>";
        if (!Orgs.admin(player.level().getServer(), rack.owner(), player.getName().getString())) {
            return "Only the company owner can do this.";
        }
        if (args.isEmpty() || args.contains(" ") || args.length() > 32) {
            return "password <word> | off. Now: " + (rack.password().isEmpty() ? "none" : "set");
        }
        rack.setPassword(args.equals("off") ? "" : args);
        return args.equals("off") ? "Password removed." : "Password set.";
    }

    static String run(ServerPlayer player, ComputerBlockEntity computer, String session, BlockPos selected, String line) {
        String text = line.strip();
        int space = text.indexOf(' ');
        String command = (space < 0 ? text : text.substring(0, space)).toLowerCase(Locale.ROOT);
        String args = space < 0 ? "" : text.substring(space + 1).strip();

        if (session.equals("srv")) {
            ServerRackBlockEntity rack = servers(player, computer).stream()
                    .filter(r -> r.getBlockPos().equals(selected)).findFirst().orElse(null);
            if (rack == null) return computerPrompt("Connection to the server lost.");
            if (command.equals("exit")) return computerPrompt("Disconnected.");
            if (!open(player, rack)) return computerPrompt("Password required. Connect again.");
            if (command.equals("password")) return serverPrompt(rack, password(player, rack, args));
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
            case "help" -> "help  ver  cls  time  echo  hostname\nrename <name>  computer name\n"
                    + "ipconfig       computer network\nnetset <net> <password>  change network (- reset)\n"
                    + "net view       server list\nping nslookup  check a host\nisp            provider\nmail           mail\nhistory        search history\nhack <domain>  break into a site\nconnect <no> [password]  console";
            case "ver" -> "Server Rack OS [Version 0.8.0]";
            case "time" -> LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss"));
            case "echo" -> args;
            case "hostname" -> name;
            case "rename" -> {
                if (args.isEmpty()) yield "rename <name>";
                data.putString(Net.NAME_KEY, args.length() > 16 ? args.substring(0, 16) : args);
                computer.setChanged();
                yield "Done.";
            }
            case "ipconfig" -> "Name: " + name + "\nNetwork: " + data.getStringOr(RackCommands.NETWORK_KEY, "")
                    + "\nIP: " + Web.address(computer.getComputerPos());
            case "netset" -> {
                String[] parts = args.split(" ", 2);
                String network = parts[0].equals("-") ? "" : Orgs.key(parts[0]);
                if (args.isEmpty() || !network.isEmpty() && parts.length < 2) yield "netset <network> <password>";
                if (!network.isEmpty() && !Orgs.joinNetwork(player.level().getServer(), network, parts[1])) {
                    yield "Wrong network password.";
                }
                data.putString(RackCommands.NETWORK_KEY, network);
                computer.setChanged();
                yield "Done.";
            }
            case "net", "connect" -> {
                List<ServerRackBlockEntity> list = servers(player, computer);
                if (command.equals("net")) {
                    if (!args.equalsIgnoreCase("view")) yield "net view";
                    StringBuilder out = new StringBuilder(list.isEmpty() ? "No servers found." : "");
                    for (int i = 0; i < list.size(); i++) {
                        ServerRackBlockEntity r = list.get(i);
                        out.append(i + 1).append(". ").append(title(r)).append(r.isGlobal() ? " GLOBAL " : " LOCAL ")
                                .append(r.getBlockPos().toShortString()).append('\n');
                    }
                    yield out.toString().stripTrailing();
                }
                yield "connect <number from net view>";
            }
            default -> "\"" + command + "\" is not a command. Type help.";
        });
    }

    /** Connecting changes the prompt, so it is handled apart from the other computer commands. */
    static String connect(ServerPlayer player, ComputerBlockEntity computer, String args) {
        List<ServerRackBlockEntity> list = servers(player, computer);
        for (int i = 0; i < list.size(); i++) {
            ServerRackBlockEntity rack = list.get(i);
            String password = null;
            for (String name : new String[] {Integer.toString(i + 1), rack.label()}) {
                if (name.isEmpty()) continue;
                if (args.equalsIgnoreCase(name)) password = "";
                else if (args.regionMatches(true, 0, name + " ", 0, name.length() + 1)) {
                    password = args.substring(name.length() + 1).strip();
                }
            }
            if (password != null) {
                if (!password.isEmpty()) {
                    long now = System.currentTimeMillis();
                    List<Long> wrong = WRONG.computeIfAbsent(player.getUUID(), k -> new ArrayList<>());
                    wrong.removeIf(time -> now - time > 60_000);
                    if (wrong.size() >= 5) return computerPrompt("Too many attempts. Wait a minute.");
                    if (password.equals(rack.password())) {
                        UNLOCKED.put(player.getUUID() + " " + rack.getBlockPos().asLong(), password);
                    } else if (!rack.password().isEmpty()) {
                        wrong.add(now);
                    }
                }
                if (!open(player, rack)) {
                    return computerPrompt("Wrong or missing password: connect <number> <password>");
                }
                return serverPrompt(rack, "Connected. Type help.");
            }
        }
        return computerPrompt("Server not found. See net view.");
    }

    private static String server(ServerPlayer player, ServerRackBlockEntity rack, String command, String args) {
        return switch (command) {
            case "" -> "";
            case "help" -> "dir              list keys\ntype <key>       show value\n"
                    + "set <key>=<val>  write\ndel <key>        delete\nfind <text>      search\n"
                    + "systeminfo       disk and heat\ndomain <name.zone>\nisp on|off       provider\nisp log [pc]     who searched what\nblock/unblock <domain>  blacklist\nblacklist        list\nguard <3 digits> | off  anti-hack\nalarm [text]     warn the company\npassword <word>|off\ndisable/enable <domain>  switch off\ndisabled         disabled list\nads buy <domain>  advertise\nads list | price <$>\nset www=<text>   site\ncls   exit";
            case "dir" -> {
                StringBuilder out = new StringBuilder();
                rack.entries().forEach((k, v) -> out.append(k).append("  (").append(v.length()).append(")\n"));
                yield out.append("Records: ").append(rack.entries().size()).toString();
            }
            case "type" -> rack.getValue(args).orElse("Key not found.");
            case "set" -> {
                int eq = args.indexOf('=');
                if (eq < 1 || args.startsWith("@")) yield "set <key>=<value>";
                if (Market.locked(player.level().getServer(), rack, args.substring(0, eq).strip())) {
                    yield "Domain disabled by the owner.";
                }
                yield switch (rack.writeEntry(args.substring(0, eq).strip(), args.substring(eq + 1).strip())) {
                    case STORED -> "Saved.";
                    case FULL -> "Disk is full.";
                    case INVALID_KEY -> "Invalid key.";
                    case INVALID_VALUE -> "Value is too long for this RAM.";
                };
            }
            case "del" -> !args.startsWith("@") && rack.deleteEntry(args) ? "Deleted." : "Key not found.";
            case "find" -> {
                StringBuilder out = new StringBuilder();
                String query = args.toLowerCase(Locale.ROOT);
                rack.entries().forEach((k, v) -> {
                    if ((k + " " + v).toLowerCase(Locale.ROOT).contains(query)) {
                        out.append(k).append(" = ").append(v).append('\n');
                    }
                });
                yield out.isEmpty() ? "Nothing found." : out.toString().stripTrailing();
            }
            case "systeminfo" -> "Disk: " + rack.used() + "/" + rack.stats().records()
                    + "\nRAM: " + rack.stats().textLimit() + " characters\nHeat: " + rack.heat()
                    + "%\nOwner: " + rack.owner() + "\nNetwork: " + rack.network();
            default -> "\"" + command + "\" is not a command. Type help.";
        };
    }
}
