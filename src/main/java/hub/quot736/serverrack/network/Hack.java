package hub.quot736.serverrack.network;

import com.mrcrayfish.furniture.refurbished.blockentity.ComputerBlockEntity;
import hub.quot736.serverrack.access.Orgs;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity.Message;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Breaking into sites. The defence is a 3 digit code: a page line "guard: 482" or "guard 482" in the rack
 * console. Without it one "hack" is enough; with it the attacker has to guess. Creative parts are unbreakable.
 * A successful hack lets the player edit that domain for a few minutes.
 */
final class Hack {
    private static final Pattern LINE = Pattern.compile("(?i)^\\s*guard\\s*:\\s*(.*?)\\s*$");
    private static final String RECORD = "@guard";
    private static final int TRIES = 5;
    private static final long WINDOW = 10 * 60_000;
    private static final long ACCESS = 5 * 60_000;

    private static final Map<String, List<Long>> ATTEMPTS = new HashMap<>();
    private static final Map<String, Long> GRANTED = new HashMap<>();

    private static String key(ServerPlayer player, String domain) {
        return player.getUUID() + " " + Orgs.key(domain);
    }

    static boolean access(ServerPlayer player, String domain) {
        return GRANTED.getOrDefault(key(player, domain), 0L) > System.currentTimeMillis();
    }

    /** The guard code must never reach a visitor. */
    static String hide(String content) {
        StringJoiner out = new StringJoiner("\\n");
        for (String line : content.split("\\\\n|\n")) {
            if (!LINE.matcher(line).matches()) out.add(line);
        }
        return out.toString();
    }

    private static String code(ServerRackBlockEntity rack, String domain) {
        for (String line : rack.getValue(Web.path(rack, domain, "")).orElse("").split("\\\\n|\n")) {
            var found = LINE.matcher(line);
            if (found.matches() && found.group(1).matches("\\d{3}")) return found.group(1);
        }
        return rack.getValue(RECORD).orElse("");
    }

    /** "guard" in the rack console: one code for every site of the rack. */
    static String guard(ServerPlayer player, ServerRackBlockEntity rack, String args) {
        if (rack.owner().isEmpty() || !Orgs.canUse(player.level().getServer(), rack.owner(),
                player.getName().getString())) return "Only members of the owner company can do this.";
        if (args.equals("off")) return rack.deleteEntry(RECORD) ? "Guard removed." : "There is no guard.";
        if (!args.matches("\\d{3}")) {
            return "guard <3 digits> | off. Now: " + rack.getValue(RECORD).orElse("none");
        }
        return rack.writeEntry(RECORD, args) == ServerRackBlockEntity.WriteResult.STORED
                ? "Guard set." : "Could not save: check disk and RAM.";
    }

    /** "hack <domain> [code]" on a computer. */
    static String command(ServerPlayer player, ComputerBlockEntity computer, String args) {
        String[] parts = args.split("\\s+", 2);
        String domain = Orgs.key(parts[0]);
        if (domain.isEmpty()) return "hack <domain> [3 digits]";
        var server = player.level().getServer();
        ServerRackBlockEntity rack = Web.resolve(player, domain);
        if (rack == null || rack.owner().isEmpty() || !Web.domains(rack).contains(domain)
                || !Web.reachable(player, computer, rack)
                || Market.blocked(player, computer, rack, domain)
                || Market.disabled(server, rack, domain)) return "Target is unavailable.";
        String me = player.getName().getString();
        if (Orgs.canUse(server, rack.owner(), me)) return "This is your own site.";
        if (rack.hasCreativePart()) return "Access denied: this server cannot be hacked.";

        long now = System.currentTimeMillis();
        List<Long> tries = ATTEMPTS.computeIfAbsent(key(player, domain), k -> new ArrayList<>());
        tries.removeIf(time -> now - time > WINDOW);
        if (tries.size() >= TRIES) return "Locked out. Try again later.";

        String code = code(rack, domain);
        if (!code.isEmpty()) {
            String guess = parts.length < 2 ? "" : parts[1].strip();
            if (!guess.matches("\\d{3}")) return "The site is guarded. Use: hack " + domain + " <3 digits>";
            tries.add(now);
            if (tries.size() == 1) alert(player, rack, me + " is trying to hack " + domain);
            if (!guess.equals(code)) {
                return "Wrong code. " + hint(code, guess) + ". Tries left: " + (TRIES - tries.size());
            }
        }
        GRANTED.put(key(player, domain), now + ACCESS);
        alert(player, rack, me + " hacked " + domain + "!");
        return "Access granted for 5 minutes. Open the Site Editor and load " + domain;
    }

    /** Digits in the right place, and right digits in the wrong place. */
    private static String hint(String code, String guess) {
        int exact = 0;
        int common = 0;
        for (int i = 0; i < 3; i++) {
            if (code.charAt(i) == guess.charAt(i)) exact++;
        }
        for (char digit = '0'; digit <= '9'; digit++) {
            char d = digit;
            common += (int) Math.min(code.chars().filter(c -> c == d).count(), guess.chars().filter(c -> c == d).count());
        }
        return "In place: " + exact + ", elsewhere: " + (common - exact);
    }

    /** The company owner gets a letter and, if online, a chat line. */
    private static void alert(ServerPlayer player, ServerRackBlockEntity rack, String text) {
        var server = player.level().getServer();
        List<String> org = Orgs.get(server, rack.owner());
        if (org.size() < 2) return;
        String owner = org.get(1);
        rack.addMessage(new Message(System.currentTimeMillis(), "security", owner, "mail", text));
        ServerPlayer online = server.getPlayerList().getPlayerByName(owner);
        if (online != null) online.sendSystemMessage(Component.literal(text));
    }
}
