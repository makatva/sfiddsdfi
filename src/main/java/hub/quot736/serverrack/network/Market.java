package hub.quot736.serverrack.network;

import com.mrcrayfish.furniture.refurbished.blockentity.ComputerBlockEntity;
import hub.quot736.serverrack.access.Orgs;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/** The blacklist of hosts and providers, and paid ads in Moogle. */
final class Market {
    private static final int VIEWS = 20;
    private static final int DEFAULT_PRICE = 5;

    private static String blockKey(String company, String domain) { return "block\t" + company + "\t" + domain; }

    private static String offKey(String company, String domain) { return "off\t" + company + "\t" + domain; }

    /** The domain behind a host name: an IP shows the first domain, so it must not bypass the lists. */
    private static String domain(ServerRackBlockEntity rack, String host) {
        String name = Orgs.key(host);
        return name.equals(Web.address(rack.getBlockPos())) ? rack.getValue("@domain").orElse(name) : name;
    }

    /** Switched off by the company owner: the domain and its pages stay, but the site does not work. */
    static boolean disabled(MinecraftServer server, ServerRackBlockEntity rack, String host) {
        return Orgs.market(server).containsKey(offKey(rack.owner(), domain(rack, host)));
    }

    /** True if the record key is a page ("www", "www/page", "www@name/page") of a switched off domain. */
    static boolean locked(MinecraftServer server, ServerRackBlockEntity rack, String key) {
        String base = key.split("/", 2)[0];
        String domain = base.equals("www") ? rack.getValue("@domain").orElse("")
                : base.startsWith("www@") ? base.substring(4) : "";
        return !domain.isEmpty() && disabled(server, rack, domain);
    }

    /** Blocked by the company that hosts the site or by the computer's provider. */
    static boolean blocked(ServerPlayer player, ComputerBlockEntity computer, ServerRackBlockEntity rack, String host) {
        String domain = domain(rack, host);
        var market = Orgs.market(player.level().getServer());
        String provider = computer.getPersistentData().getStringOr("server_rack_bridge:isp", "");
        return market.containsKey(blockKey(rack.owner(), domain))
                || market.containsKey(blockKey(provider, domain));
    }

    static int views(MinecraftServer server, String domain) {
        return Orgs.market(server).getOrDefault("ad\t" + domain, 0);
    }

    static void shown(MinecraftServer server, String domain) {
        Orgs.setMarket(server, "ad\t" + domain, Math.max(0, views(server, domain) - 1));
    }

    /** Console commands. Returns null if the command is not one of them. */
    static String command(ServerPlayer player, ServerRackBlockEntity rack, String command, String args) {
        if (!List.of("block", "unblock", "blacklist", "disable", "enable", "disabled", "ads").contains(command)) return null;
        String company = rack.owner();
        if (company.isEmpty()) return "Assign an owner first: /srb claim <company>";
        MinecraftServer server = player.level().getServer();
        String me = player.getName().getString();
        boolean admin = Orgs.admin(server, company, me);
        if (command.equals("blacklist") || command.equals("disabled")) {
            boolean black = command.equals("blacklist");
            String prefix = black ? blockKey(company, "") : offKey(company, "");
            List<String> list = Orgs.market(server).keySet().stream()
                    .filter(k -> k.startsWith(prefix)).map(k -> k.substring(prefix.length())).sorted().toList();
            return list.isEmpty() ? (black ? "The blacklist is empty." : "No disabled domains.") : String.join("\n", list);
        }
        if (command.equals("disable") || command.equals("enable")) {
            if (!admin) return "Only the company owner can do this.";
            String name = Orgs.key(args);
            if (!Orgs.domainOwner(server, name).equals(company)) return "This domain does not belong to your company.";
            boolean off = command.equals("disable");
            Orgs.setMarket(server, offKey(company, name), off ? 1 : 0);
            return off ? "Domain disabled. It stays with the company and its pages are kept." : "Domain enabled.";
        }
        if (!command.equals("ads")) {
            if (!admin) return "Only the company owner can do this.";
            if (args.isEmpty()) return command + " <domain>";
            boolean block = command.equals("block");
            Orgs.setMarket(server, blockKey(company, Orgs.key(args)), block ? 1 : 0);
            return block ? "Domain blocked." : "Domain unblocked.";
        }
        int price = Orgs.market(server).getOrDefault("price\t" + company, DEFAULT_PRICE);
        String[] parts = args.split("\\s+", 2);
        String value = parts.length < 2 ? "" : Orgs.key(parts[1]);
        switch (parts[0]) {
            case "price" -> {
                if (!admin) return "Only the company owner can do this.";
                if (!value.matches("[1-9]\\d{0,3}")) return "ads price <1-9999>. Now: $" + price;
                Orgs.setMarket(server, "price\t" + company, Integer.parseInt(value));
                return "Ad price: $" + value + " for " + VIEWS + " views.";
            }
            case "buy" -> {
                if (!Orgs.member(server, company, me)) return "You are not a member of this company.";
                if (!Web.domains(rack).contains(value)) return "This domain is not on this rack.";
                if (Orgs.market(server).containsKey(blockKey(company, value))) return "The domain is blacklisted.";
                if (disabled(server, rack, value)) return "The domain is disabled.";
                String owner = Orgs.get(server, company).get(1);
                int[] paid = Shop.take(player, price);
                if (paid == null) return "Exact amount of $" + price + " needed in ingots and diamonds.";
                Orgs.addPayout(server, owner, paid);
                Shop.payOwner(server, owner);
                Orgs.setMarket(server, "ad\t" + value, views(server, value) + VIEWS);
                return "Ad paid. Views left: " + views(server, value);
            }
            case "list" -> {
                StringBuilder out = new StringBuilder("$" + price + " for " + VIEWS + " views");
                for (String domain : Web.domains(rack)) {
                    out.append('\n').append(domain).append(": ").append(views(server, domain));
                }
                return out.toString();
            }
            default -> {
                return "ads buy <domain> | list | price <$>";
            }
        }
    }
}
