package hub.quot736.serverrack.network;

import hub.quot736.serverrack.access.Orgs;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity.Message;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Page logic written by the site owner:
 * "form: list|hint|button" adds the visitor's text to a list, "each: list|new or bump" ... "end:" repeats
 * lines for every entry ("#id" is one entry), "if: arg, noarg, owner or guest" ... "end:" shows lines.
 * "{arg}" is the part of the address after "~". Inside "each": {text} {id} {user} {replies} {n};
 * the list "r{id}" holds the replies to an entry; "|del:{id}" is a delete button for the owner.
 */
final class Script {
    private static final Pattern USED = Pattern.compile("(?i)(^|\\\\n|\n)\\s*(form|each)\\s*:");
    private static final Pattern BLOCK = Pattern.compile("(?i)^\\s*(if|each|form|end)\\s*:\\s*(.*)$");
    private static final Pattern VALUE = Pattern.compile("\\{(arg|text|id|user|replies|n)}");
    private static final int MAX_ENTRIES = 100;
    private static final int MAX_PAGE = 12_000;

    private record Entry(Message message, String list, int id, String text) {}

    static boolean used(String content) {
        return content != null && USED.matcher(content).find();
    }

    private static final class Run {
        final List<String> lines;
        final List<Entry> entries;
        final String arg;
        final String root;
        final boolean owner;
        final StringBuilder page = new StringBuilder();
        /** The list of the first form that is shown: the browser has one input field. */
        String form;

        Run(ServerPlayer player, ServerRackBlockEntity rack, String address, String content) {
            this.lines = List.of(content.split("\\\\n|\n"));
            this.entries = entries(rack, prefix(rack, address));
            String[] view = address.split("~", -1);
            this.arg = view.length > 1 && view[1].matches("[\\p{L}\\p{N}]{1,10}") ? view[1] : "";
            this.root = Forum.root(address);
            this.owner = Orgs.canUse(player.level().getServer(), rack.owner(), player.getName().getString());
        }

        /** Runs lines until the matching "end:" and returns the index after it. */
        int run(int from, boolean shown, Map<String, String> values) {
            int i = from;
            while (i < this.lines.size()) {
                String line = this.lines.get(i++);
                Matcher block = BLOCK.matcher(line);
                if (!block.matches()) {
                    if (shown) this.output(line, values);
                    continue;
                }
                String word = block.group(1).toLowerCase(Locale.ROOT);
                String rest = fill(block.group(2), values).strip();
                switch (word) {
                    case "end" -> {
                        return i;
                    }
                    case "if" -> {
                        boolean yes = switch (rest.toLowerCase(Locale.ROOT)) {
                            case "arg" -> !this.arg.isEmpty();
                            case "noarg" -> this.arg.isEmpty();
                            case "owner" -> this.owner;
                            case "guest" -> !this.owner;
                            default -> false;
                        };
                        i = this.run(i, shown && yes, values);
                    }
                    case "form" -> {
                        String[] parts = rest.split("\\|", 3);
                        if (shown && this.form == null && !parts[0].isBlank()) {
                            this.form = parts[0].strip();
                            this.add("input: " + (parts.length > 1 ? parts[1] : "Message")
                                    + "|" + (parts.length > 2 ? parts[2] : "Send"));
                        }
                    }
                    case "each" -> i = this.each(i, shown, rest);
                    default -> { }
                }
            }
            return i;
        }

        private int each(int from, boolean shown, String rest) {
            String[] parts = rest.split("\\|", 2);
            String list = parts[0].strip();
            String order = parts.length > 1 ? parts[1].strip().toLowerCase(Locale.ROOT) : "";
            List<Entry> found = new ArrayList<>(this.entries.stream()
                    .filter(e -> list.startsWith("#") ? list.equals("#" + e.id()) : e.list().equals(list)).toList());
            if (order.equals("new")) Collections.reverse(found);
            if (order.equals("bump")) {
                found.sort(Comparator.comparingInt((Entry e) -> this.entries.stream()
                        .filter(r -> r.id() == e.id() || r.list().equals("r" + e.id()))
                        .mapToInt(Entry::id).max().orElse(0)).reversed());
            }
            // Skip over the body once even if there is nothing to repeat.
            int end = this.run(from, false, Map.of());
            int n = 0;
            for (Entry e : found) {
                if (!shown || this.page.length() > MAX_PAGE) break;
                long replies = this.entries.stream().filter(r -> r.list().equals("r" + e.id())).count();
                this.run(from, true, Map.of("text", e.text(), "id", Integer.toString(e.id()),
                        "user", e.message().from().substring(4), "replies", Long.toString(replies),
                        "n", Integer.toString(++n)));
            }
            return end;
        }

        /** One pass, so braces typed by a visitor are never expanded. */
        private String fill(String line, Map<String, String> values) {
            return VALUE.matcher(line).replaceAll(m -> Matcher.quoteReplacement(m.group(1).equals("arg")
                    ? this.arg : values.getOrDefault(m.group(1), m.group())));
        }

        private void output(String line, Map<String, String> values) {
            if (line.strip().toLowerCase(Locale.ROOT).startsWith("input")) return;
            if (line.contains("|del:")) {
                if (!this.owner) return;
                line = line.replace("|del:", "|" + this.root + "~" + this.arg + "~del");
            }
            line = line.replace("|~", "|" + this.root + "~").replace("[~", "[" + this.root + "~");
            // Without a directive a visitor's text could become one.
            if (!line.matches("\\s*\\p{L}+\\s*:.*") && !line.contains("[")) line = "text: " + line;
            this.add(fill(line, values));
        }

        private void add(String line) {
            if (this.page.length() > MAX_PAGE) return;
            if (!this.page.isEmpty()) this.page.append("\\n");
            this.page.append(line);
        }
    }

    private static String prefix(ServerRackBlockEntity rack, String address) {
        String[] parts = Forum.base(address).split("/", 2);
        return "data:" + Web.path(rack, parts[0], parts.length < 2 ? "" : parts[1]) + ":";
    }

    private static List<Entry> entries(ServerRackBlockEntity rack, String prefix) {
        List<Entry> result = new ArrayList<>();
        for (Message m : rack.messages()) {
            if (!m.pc().equals("forum") || !m.to().startsWith(prefix)) continue;
            String[] p = m.text().split("\\|", 2);
            result.add(new Entry(m, m.to().substring(prefix.length()), Integer.parseInt(p[0]), p[1]));
        }
        return result;
    }

    /** Removes an entry together with its replies. */
    private static void delete(ServerRackBlockEntity rack, List<Entry> entries, int id) {
        Set<Message> doomed = new HashSet<>();
        for (Entry e : entries) {
            if (e.id() == id || e.list().equals("r" + id)) doomed.add(e.message());
        }
        rack.removeMessages(doomed::contains);
    }

    static String render(ServerPlayer player, ServerRackBlockEntity rack, String address, String content) {
        Run run = new Run(player, rack, address, content);
        String[] view = address.split("~", -1);
        if (run.owner && view.length > 2 && view[2].matches("del\\d{1,9}")) {
            delete(rack, run.entries, Integer.parseInt(view[2].substring(3)));
            run = new Run(player, rack, address, content);
        }
        // A stray "end:" must not cut the rest of the page off.
        for (int i = 0; i < run.lines.size(); ) i = run.run(i, true, Map.of());
        return run.page.toString();
    }

    /** Adds the text to the list of the form on screen. Returns the address to show, or null. */
    static String post(ServerPlayer player, ServerRackBlockEntity rack, String address, String content, String text) {
        Run run = new Run(player, rack, address, content);
        for (int i = 0; i < run.lines.size(); ) i = run.run(i, true, Map.of());
        String list = run.form;
        if (list == null || !list.matches("[\\p{L}\\p{N}]{1,20}")) return null;
        if (list.matches("r\\d{1,9}")
                && run.entries.stream().noneMatch(e -> list.equals("r" + e.id()))) return null;
        String clean = Forum.clean(text).replace('|', '/');
        int limit = Math.max(0, rack.stats().textLimit() - 12);
        if (clean.length() > limit) clean = clean.substring(0, limit);
        if (clean.isEmpty()) return null;
        String key = prefix(rack, address) + list;
        int id = run.entries.stream().mapToInt(Entry::id).max().orElse(0) + 1;
        String anon = "anon#" + String.format("%04x", Objects.hash(player.getUUID(), prefix(rack, address), run.arg) & 0xFFFF);
        if (!rack.addMessage(new Message(System.currentTimeMillis(), anon, key, "forum", id + "|" + clean))) return null;
        List<Entry> same = run.entries.stream().filter(e -> e.list().equals(list)).toList();
        if (same.size() >= MAX_ENTRIES) delete(rack, run.entries, same.getFirst().id());
        return Forum.shown(address);
    }
}
