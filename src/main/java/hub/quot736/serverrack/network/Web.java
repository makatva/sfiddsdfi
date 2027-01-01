package hub.quot736.serverrack.network;

import com.mrcrayfish.furniture.refurbished.blockentity.ComputerBlockEntity;
import hub.quot736.serverrack.access.Orgs;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity.Message;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;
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
    static boolean reachable(ServerPlayer player, ComputerBlockEntity computer, ServerRackBlockEntity rack) {
        if (rack.isGlobal()) return online(player, computer);
        return Net.connectedRacks(computer).contains(rack)
                && rack.network().equals(computer.getPersistentData()
                        .getStringOr(hub.quot736.serverrack.access.RackCommands.NETWORK_KEY, ""));
    }

    /** Finds a working rack by domain or address. */
    /** Domains after the first one are stored as "@domain:name" records. */
    private static final String EXTRA = "@domain:";

    static List<String> domains(ServerRackBlockEntity rack) {
        List<String> result = new ArrayList<>();
        rack.getValue(DOMAIN).ifPresent(result::add);
        for (String key : rack.entries().keySet()) {
            if (key.startsWith(EXTRA)) result.add(key.substring(EXTRA.length()));
        }
        return result;
    }

    /** The first domain keeps its pages at "www", the others at "www@name". */
    static String path(ServerRackBlockEntity rack, String host, String sub) {
        String name = Orgs.key(host);
        String base = rack.getValue(EXTRA + name).isPresent() ? "www@" + name : "www";
        return sub.isEmpty() ? base : base + "/" + sub;
    }

    static ServerRackBlockEntity resolve(ServerPlayer player, String host) {
        var server = player.level().getServer();
        String name = Orgs.key(host);
        String owner = Orgs.domainOwner(server, name);
        return ServerRackBlockEntity.allServers(server).stream()
                .filter(r -> address(r.getBlockPos()).equals(name)
                        || !owner.isEmpty() && r.owner().equals(owner)
                        && domains(r).contains(name))
                .findFirst().orElse(null);
    }

    /** Returns null if the command is not an internet command. */
    static String computer(ServerPlayer player, ComputerBlockEntity computer, String command, String args) {
        var data = computer.getPersistentData();
        switch (command) {
            case "ping", "nslookup" -> {
                if (args.isEmpty()) return command + " <domain or address>";
                ServerRackBlockEntity rack = resolve(player, args);
                if (rack == null) return "Host not found or switched off.";
                String ip = address(rack.getBlockPos());
                if (command.equals("nslookup")) return args + " -> " + ip;
                return reachable(player, computer, rack) ? "Reply from " + ip + ": time<1ms"
                        : "Request timed out. Check isp.";
            }
            case "isp" -> {
                if (args.equals("list")) {
                    List<String> list = providers(player);
                    return list.isEmpty() ? "No providers." : String.join("\n", list);
                }
                if (args.equals("off")) {
                    data.putString(ISP_KEY, "");
                    computer.setChanged();
                    return "Disconnected from the internet.";
                }
                if (args.startsWith("connect ")) {
                    String name = Orgs.key(args.substring(8));
                    if (!providers(player).contains(name)) return "No such provider.";
                    data.putString(ISP_KEY, name);
                    computer.setChanged();
                    return "Connected to the internet through " + name;
                }
                return "isp list | connect <name> | off. Now: " + data.getStringOr(ISP_KEY, "none");
            }
            case "hack" -> {
                return Hack.command(player, computer, args);
            }
            case "history" -> {
                return data.getStringOr(Moogle.HISTORY, "History is empty.");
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
            if (parts.length < 2 || at < 1) return "mail send <nick>@<domain> <text>";
            ServerRackBlockEntity rack = resolve(player, parts[0].substring(at + 1));
            if (rack == null || !reachable(player, computer, rack)) return "Mail server is unavailable.";
            String text = parts[1].length() > rack.stats().textLimit()
                    ? parts[1].substring(0, rack.stats().textLimit()) : parts[1];
            String target = Orgs.mailboxes(player.level().getServer()).containsKey(Orgs.key(parts[0]))
                    ? Orgs.key(parts[0]) : parts[0].substring(0, at);
            Message letter = new Message(System.currentTimeMillis(), me, target, MAIL, text);
            return rack.addMessage(letter) ? "Letter sent." : "Server disk is full.";
        }
        if (!args.isEmpty()) return "mail  |  mail send <nick>@<domain> <text>";
        StringBuilder out = new StringBuilder();
        for (ServerRackBlockEntity rack : ServerRackBlockEntity.allServers(player.level().getServer())) {
            if (!reachable(player, computer, rack)) continue;
            for (Message m : rack.messages()) {
                if (m.pc().equals(MAIL) && (m.to().equalsIgnoreCase(me)
                        || me.equals(Orgs.mailboxes(player.level().getServer()).get(Orgs.key(m.to()))))) {
                    out.append("From ").append(m.from()).append(": ").append(m.text()).append('\n');
                }
            }
        }
        return out.isEmpty() ? "No mail." : out.toString().stripTrailing();
    }

    /** Server console commands. Returns null if the command is not one of them. */
    static String server(ServerPlayer player, ServerRackBlockEntity rack, String command, String args) {
        if (command.equals("guard")) return Hack.guard(player, rack, args);
        if (command.equals("alarm")) return Alarm.command(player, rack, args);
        String moderation = Market.command(player, rack, command, args);
        if (moderation != null) return moderation;
        if (!command.equals("domain") && !command.equals("isp")) return null;
        if (command.equals("isp") && args.equals("list")) {
            List<String> list = providers(player);
            return list.isEmpty() ? "No providers." : String.join("\n", list);
        }
        if (command.equals("isp") && (args.equals("log") || args.startsWith("log "))) {
            if (rack.owner().isEmpty() || rack.getValue(PROVIDER).isEmpty()) return "This is not a provider rack.";
            String pc = args.length() > 4 ? args.substring(4).strip() : "";
            List<String> found = Orgs.searches(player.level().getServer()).stream()
                    .map(entry -> entry.split("\t", 4))
                    .filter(e -> e.length == 4 && e[0].equals(rack.owner()))
                    .filter(e -> pc.isEmpty() || e[1].equalsIgnoreCase(pc))
                    .map(e -> e[1] + " (" + e[2] + "): " + e[3]).toList();
            if (found.isEmpty()) return "No records.";
            return String.join("\n", found.subList(Math.max(0, found.size() - 40), found.size()));
        }
        if (rack.owner().isEmpty()) return "Assign an owner first: /srb claim <company>";
        String value;
        if (command.equals("isp")) {
            if (!rack.isGlobal()) return "Only a Global rack can be a provider.";
            if (args.equals("off")) return rack.deleteEntry(PROVIDER) ? "Provider switched off." : "Already off.";
            if (!args.equals("on")) return "isp on | off";
            value = "on";
        } else {
            if (args.equals("list")) {
                int max = rack.stats().sites();
                return "Domains (" + domains(rack).size() + "/" + (max == Integer.MAX_VALUE ? "∞" : max) + "): "
                        + String.join(", ", domains(rack));
            }
            if (args.startsWith("remove ")) {
                String name = Orgs.key(args.substring(7));
                boolean removed = rack.getValue(DOMAIN).orElse("").equals(name)
                        ? rack.deleteEntry(DOMAIN) : rack.deleteEntry(EXTRA + name);
                return removed ? "The domain is disabled." : "No such domain here.";
            }
            value = Orgs.key(args);
            if (!value.matches("[\\p{L}\\p{N}-]+(\\.[\\p{L}\\p{N}-]+)+") || value.length() > 40) {
                return "domain <name.zone> | list | remove <name.zone>";
            }
            var server = player.level().getServer();
            String owner = Orgs.domainOwner(server, value);
            if (!owner.isEmpty() && !owner.equals(rack.owner())) return "Domain is taken: " + owner;
            if (domains(rack).contains(value)) return "This domain is already here.";
            if (domains(rack).size() >= rack.stats().sites()) {
                return "Domain limit: " + rack.stats().sites() + ". Better parts are needed.";
            }
            Orgs.reserveDomain(server, value, rack.owner());
            if (rack.getValue(DOMAIN).isPresent()) {
                return rack.writeEntry(EXTRA + value, "on") == ServerRackBlockEntity.WriteResult.STORED
                        ? "Done." : "Could not save: check disk and RAM.";
            }
        }
        return switch (rack.writeEntry(command.equals("isp") ? PROVIDER : DOMAIN, value)) {
            case STORED -> "Done.";
            default -> "Could not save: check disk and RAM.";
        };
    }

    /** Sends the page source; an address that is not a site is searched for. */
    static String browse(ServerPlayer player, ComputerBlockEntity computer, String address) {
        String content;
        if (address.equals("moogle")) {
            content = Moogle.home(computer);
        } else if (address.startsWith("moogle/")) {
            content = Moogle.guide(address.substring(7));
        } else {
            Moogle.record(player, computer, address);
            // Follow "redirect:" lines; the reply carries the final address.
            for (int hop = 0; ; hop++) {
                String host = address.split("/", 2)[0];
                ServerRackBlockEntity rack = resolve(player, host);
                if (rack != null && Market.blocked(player, computer, rack, host)) {
                    content = "title: &cSite blocked\\ncenter: The domain is blacklisted\\nbutton: Moogle|moogle";
                    break;
                }
                if (rack != null && Market.disabled(player.level().getServer(), rack, host)) {
                    content = "title: Domain disabled\\ncenter: The site is temporarily off\\nbutton: Moogle|moogle";
                    break;
                }
                content = page(player, computer, address);
                if (content == null) break;
                Moogle.visited(computer, Orgs.key(host));
                String target = redirect(content);
                if (target == null) break;
                if (hop >= 5) {
                    content = "title: Too many redirects\\nbutton: Moogle|moogle";
                    break;
                }
                address = target.startsWith("moogle") || target.contains(".") || target.contains("/")
                        ? target : host + "/" + target;
                if (address.equals("moogle")) {
                    content = Moogle.home(computer);
                    break;
                }
            }
            if (content == null) {
                content = !address.contains("/") && (address.contains(" ") || !address.contains("."))
                        ? Moogle.search(player, computer, address)
                        : "title: Site not responding\\ncenter: Check the address and isp\\nbutton: Moogle|moogle";
            }
        }
        VIEWS.merge(player.getUUID(), 1, Integer::sum);
        if (Ai.used(content) && redirect(content) == null) {
            content = Ai.render(player, address, content);
            address = address.replaceFirst("~new$", "~");
        } else if (Script.used(content) && redirect(content) == null) {
            ServerRackBlockEntity rack = resolve(player, address.split("/", 2)[0]);
            if (rack != null) {
                content = Script.render(player, rack, address, content);
                address = Forum.shown(address);
            }
        } else if (Forum.isForum(content) && redirect(content) == null) {
            ServerRackBlockEntity rack = resolve(player, address.split("/", 2)[0]);
            if (rack != null) {
                content = Forum.render(player, rack, address, content);
                address = Forum.shown(address);
            }
        }
        return reply(address, content);
    }

    private static final Pattern REDIRECT = Pattern.compile("(?i)(?:^|\\\\n|\n)\\s*redirect\\s*:\\s*(.+?)\\s*(?=\\\\n|\n|$)");

    /** The target of the page's "redirect:" line, or null. */
    static String redirect(String content) {
        var found = REDIRECT.matcher(content);
        return found.find() ? found.group(1) : null;
    }

    private static String reply(String address, String content) {
        return "web:" + address + "\twww>\n" + Hack.hide(content).replace("\n", "\\n");
    }

    /** spec is "buy:price:item" or "rent:price:item" and must be a button of that page. */
    static String purchase(ServerPlayer player, ComputerBlockEntity computer, String address, String spec) {
        String content = page(player, computer, address);
        String[] sent = spec.split("\t", 2);
        spec = sent[0];
        String contact = sent.length < 2 ? "" : sent[1].replaceAll("[\\p{Cntrl}§]", " ").strip();
        if (contact.length() > 40) contact = contact.substring(0, 40);
        String[] parts = spec.split(":", 3);
        ServerRackBlockEntity rack = resolve(player, address.split("/", 2)[0]);
        boolean offered = content != null && Pattern.compile(Pattern.quote("|" + spec) + "(?=\\]|\\\\n|$)")
                .matcher(content).find();
        if (!offered && content != null && parts.length == 3) {
            // "product: name|price" and "rent: name|price" lines.
            String word = parts[0].equals("rent") ? "rent" : "product";
            offered = Pattern.compile("(?i:(^|\\\\n|\n)\\s*" + word + "\\s*:)\\s*" + Pattern.quote(parts[2])
                    + "\\s*\\|\\s*" + Pattern.quote(parts[1]) + "\\s*(?=\\\\n|\n|$)").matcher(content).find();
        }
        String result;
        if (!offered || rack == null || parts.length < 3 || !parts[1].matches("[1-9]\\d{0,3}")
                || !parts[0].equals("buy") && !parts[0].equals("rent")) {
            result = "This offer is unavailable";
        } else if (contact.isEmpty()) {
            result = "Enter an email or nickname";
        } else {
            result = Shop.pay(player, rack, parts[0], Integer.parseInt(parts[1]), parts[2], contact);
        }
        return reply(address, "title: Shop\\ncenter: " + result + "\\nbutton: Back|" + address);
    }

    private static final Map<UUID, Long> LAST_FORM = new HashMap<>();
    /** Counts opened pages, so a late AI answer does not pull the player back. */
    private static final Map<UUID, Integer> VIEWS = new HashMap<>();

    private static String ai(ServerPlayer player, ComputerBlockEntity computer, String address, String content,
            String text) {
        int view = VIEWS.merge(player.getUUID(), 1, Integer::sum);
        var pos = computer.getComputerPos();
        String problem = Ai.ask(player, address, content, text, online -> {
            if (VIEWS.getOrDefault(online.getUUID(), 0) != view
                    || !(online.containerMenu instanceof com.mrcrayfish.furniture.refurbished.inventory.ComputerMenu menu)
                    || !(menu.getComputer() instanceof ComputerBlockEntity open)
                    || !open.getComputerPos().equals(pos)) return;
            Net.reply(online, pos, "status", "cmd", Net.cut(reply(address, Ai.render(online, address, content))));
        });
        if (problem != null) {
            return reply(address, "title: " + problem + "\\nbutton: Back|"
                    + (address.contains("/") ? address : address + "/"));
        }
        return reply(address, Ai.render(player, address, content));
    }

    /** Mails the visitor's text to the owner of a page that has an input line. */
    static String form(ServerPlayer player, ComputerBlockEntity computer, String address, String text) {
        String content = page(player, computer, address);
        ServerRackBlockEntity rack = resolve(player, address.split("/", 2)[0]);
        String result;
        long now = System.currentTimeMillis();
        if (rack != null && Ai.used(content)) {
            return ai(player, computer, address, content, text);
        }
        boolean script = Script.used(content);
        if (rack != null && (script || Forum.isForum(content))) {
            String shown = now - LAST_FORM.getOrDefault(player.getUUID(), 0L) < 10_000 ? null
                    : script ? Script.post(player, rack, address, content, text)
                    : Forum.post(player, rack, address, content, text);
            if (shown != null) {
                LAST_FORM.put(player.getUUID(), now);
                return reply(shown, script ? Script.render(player, rack, shown, content)
                        : Forum.render(player, rack, shown, content));
            }
            return reply(address, "title: Not sent\\ncenter: Wait 10 seconds or check the text and disk"
                    + "\\nbutton: Back|" + (address.contains("/") ? address : address + "/"));
        }
        if (content == null || rack == null
                || !Pattern.compile("(?i)(^|\\\\n|\n)\\s*input\\s*:").matcher(content).find()) {
            result = "Form is unavailable";
        } else if (now - LAST_FORM.getOrDefault(player.getUUID(), 0L) < 10_000) {
            result = "Wait 10 seconds";
        } else {
            var server = player.level().getServer();
            List<String> org = Orgs.get(server, rack.owner());
            String clean = text.replaceAll("[\\p{Cntrl}§]", " ").strip();
            if (clean.length() > 60) clean = clean.substring(0, 60);
            if (org.size() < 2 || clean.isEmpty()) {
                result = "Could not send";
            } else {
                String owner = org.get(1);
                String note = "Request from " + address + " by " + player.getName().getString() + ": " + clean;
                if (note.length() > rack.stats().textLimit()) note = note.substring(0, rack.stats().textLimit());
                if (rack.addMessage(new Message(now, player.getName().getString(), owner, MAIL, note))) {
                    LAST_FORM.put(player.getUUID(), now);
                    ServerPlayer online = server.getPlayerList().getPlayerByName(owner);
                    if (online != null) online.sendSystemMessage(net.minecraft.network.chat.Component.literal(note));
                    result = "Sent!";
                } else {
                    result = "Server disk is full";
                }
            }
        }
        return reply(address, "title: " + result + "\\nbutton: Back|" + address);
    }

    /**
     * The mail app. op is "open", "new", "rename", "delete" or "send"; box is the selected address
     * or empty for the player's own nickname. Reply: "mail:box\tstatus", the addresses, then letters.
     */
    static String mailApp(ServerPlayer player, ComputerBlockEntity computer, String op, String box, String arg) {
        var server = player.level().getServer();
        String me = player.getName().getString();
        String selected = me.equals(Orgs.mailboxes(server).get(box)) ? box : "";
        String status = "";
        switch (op) {
            case "new", "rename" -> {
                String address = Orgs.key(arg);
                int at = address.indexOf('@');
                ServerRackBlockEntity rack = at < 1 ? null : resolve(player, address.substring(at + 1));
                if (!address.matches("[\\p{L}\\p{N}_.-]{1,20}@[\\p{L}\\p{N}.-]{3,40}")) {
                    status = "Use name@domain";
                } else if (rack == null || !reachable(player, computer, rack)) {
                    status = "Domain is unavailable";
                } else if (Orgs.mailboxes(server).containsKey(address)) {
                    status = "Address is taken";
                } else if (op.equals("rename") && selected.isEmpty()) {
                    status = "The main mailbox cannot be changed";
                } else if (op.equals("new")
                        && Orgs.mailboxes(server).values().stream().filter(me::equals).count() >= 5) {
                    status = "No more than 5 mailboxes";
                } else {
                    if (op.equals("rename")) {
                        for (var r : ServerRackBlockEntity.allServers(server)) r.moveMail(selected, address);
                        Orgs.setMailbox(server, selected, null);
                    }
                    Orgs.setMailbox(server, address, me);
                    selected = address;
                    status = "Ready";
                }
            }
            case "delete" -> {
                if (selected.isEmpty()) status = "The main mailbox cannot be deleted";
                else {
                    for (var r : ServerRackBlockEntity.allServers(server)) r.moveMail(selected, null);
                    Orgs.setMailbox(server, selected, null);
                    selected = "";
                    status = "Deleted";
                }
            }
            case "send" -> {
                String[] parts = arg.split(" ", 2);
                String address = Orgs.key(parts[0]);
                int at = address.indexOf('@');
                ServerRackBlockEntity rack = at < 1 ? null : resolve(player, address.substring(at + 1));
                if (parts.length < 2 || at < 1) status = "Address and text needed";
                else if (rack == null || !reachable(player, computer, rack)) status = "Mail server is unavailable";
                else {
                    String to = Orgs.mailboxes(server).containsKey(address) ? address
                            : parts[0].substring(0, parts[0].indexOf('@'));
                    String text = parts[1].substring(0, Math.min(parts[1].length(), rack.stats().textLimit()));
                    String from = selected.isEmpty() ? me : selected;
                    status = rack.addMessage(new Message(System.currentTimeMillis(), from, to, MAIL, text))
                            ? "Sent" : "Server disk is full";
                }
            }
            default -> {
            }
        }
        StringBuilder out = new StringBuilder("mail:" + selected + "\t" + status + "\n");
        for (var entry : Orgs.mailboxes(server).entrySet()) {
            if (entry.getValue().equals(me)) out.append(entry.getKey()).append(' ');
        }
        List<Message> letters = new ArrayList<>();
        for (var rack : ServerRackBlockEntity.allServers(server)) {
            if (!reachable(player, computer, rack)) continue;
            for (Message m : rack.messages()) {
                if (m.pc().equals(MAIL) && m.to().equalsIgnoreCase(selected.isEmpty() ? me : selected)) letters.add(m);
            }
        }
        letters.sort(Comparator.comparingLong(Message::time).reversed());
        for (Message m : letters.subList(0, Math.min(30, letters.size()))) {
            out.append('\n').append(m.from()).append(": ").append(m.text());
        }
        return out.toString();
    }

    /** The editor: an empty source loads the page, otherwise it is published. */
    static String edit(ServerPlayer player, ComputerBlockEntity computer, String address, String source) {
        String[] parts = address.split("/", 2);
        ServerRackBlockEntity rack = resolve(player, parts[0]);
        String status;
        String content = "";
        if (rack == null || !reachable(player, computer, rack)) {
            status = "Site unavailable: check the domain and isp";
        } else if (rack.owner().isEmpty()
                || !Orgs.canUse(player.level().getServer(), rack.owner(), player.getName().getString())
                && !Hack.access(player, parts[0])) {
            status = "No rights to this site";
        } else {
            String path = path(rack, parts[0], parts.length < 2 ? "" : parts[1]);
            if (source.isEmpty()) {
                content = rack.getValue(path).orElse("");
                status = content.isEmpty() ? "New page" : "Loaded";
            } else if (Market.disabled(player.level().getServer(), rack, parts[0])) {
                content = source;
                status = "Domain disabled by the owner";
            } else {
                status = switch (rack.writeEntry(path, source)) {
                    case STORED -> "Published";
                    case FULL -> "Disk is full";
                    case INVALID_KEY -> "Address is too long";
                    case INVALID_VALUE -> "The page is bigger than RAM allows";
                };
            }
        }
        return "edit:" + address + "\t" + status + "\n" + content.replace("\n", "\\n");
    }

    private static String page(ServerPlayer player, ComputerBlockEntity computer, String address) {
        String[] parts = address.split("/", 2);
        ServerRackBlockEntity rack = resolve(player, parts[0]);
        if (rack == null || !reachable(player, computer, rack)
                || Market.blocked(player, computer, rack, parts[0])
                || Market.disabled(player.level().getServer(), rack, parts[0])) return null;
        String path = path(rack, parts[0], parts.length < 2 ? "" : parts[1].split("~", 2)[0]);
        return rack.getValue(path).orElse(null);
    }
}
