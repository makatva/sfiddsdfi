package hub.quot736.serverrack.network;

import hub.quot736.serverrack.access.Orgs;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity.Message;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Anonymous imageboard. A page line "forum: b|Разное" declares a board. Views are addresses
 * "site/page~board", "site/page~board~thread" and "...~delN" for moderators. Posts are rack messages:
 * to = "forum:path:board", from = anonymous id, text = "number|thread|text". Authors are not stored.
 */
final class Forum {
    private static final Pattern LINE = Pattern.compile("(?i)^\\s*forum\\s*:\\s*([\\p{L}\\p{N}]{1,10})\\s*(?:\\|(.*))?$");
    private static final int MAX_POSTS = 100;
    private static final int MAX_PAGE = 12_000;

    private record Post(Message message, int number, int thread, String text) {}

    private static Map<String, String> boards(String content) {
        Map<String, String> result = new LinkedHashMap<>();
        for (String line : content.split("\\\\n|\n")) {
            var found = LINE.matcher(line);
            if (found.matches()) {
                String name = found.group(2) == null ? "" : clean(found.group(2));
                result.put(found.group(1).toLowerCase(Locale.ROOT), name);
            }
        }
        return result;
    }

    static boolean isForum(String content) {
        return content != null && !boards(content).isEmpty();
    }

    /** Visitors' text must not add lines, links, buttons or colours to the page. */
    private static String clean(String text) {
        return text.replaceAll("[\\p{Cntrl}§&\\[\\]\\\\]", " ").strip();
    }

    private static String path(ServerRackBlockEntity rack, String base) {
        String[] parts = base.split("/", 2);
        return Web.path(rack, parts[0], parts.length < 2 ? "" : parts[1]);
    }

    private static String key(ServerRackBlockEntity rack, String base, String board) {
        return "forum:" + path(rack, base) + ":" + board;
    }

    private static List<Post> posts(ServerRackBlockEntity rack, String key) {
        List<Post> result = new ArrayList<>();
        for (Message m : rack.messages()) {
            if (!m.pc().equals("forum") || !m.to().equals(key)) continue;
            String[] p = m.text().split("\\|", 3);
            if (p.length == 3) result.add(new Post(m, Integer.parseInt(p[0]), Integer.parseInt(p[1]), p[2]));
        }
        return result;
    }

    /** "site" or "site/page" of a view address, always with a slash so the browser keeps the target whole. */
    private static String root(String address) {
        String base = address.split("~", 2)[0];
        return base.contains("/") ? base : base + "/";
    }

    private static String base(String address) {
        String base = address.split("~", 2)[0];
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    /** The address without a moderator's "~delN". */
    static String shown(String address) {
        return address.replaceFirst("~del\\d+$", "");
    }

    static String render(ServerPlayer player, ServerRackBlockEntity rack, String address, String content) {
        Map<String, String> boards = boards(content);
        String[] view = address.split("~", -1);
        String board = view.length > 1 ? view[1].toLowerCase(Locale.ROOT) : "";
        String root = root(address);
        boolean moderator = Orgs.canUse(player.level().getServer(), rack.owner(), player.getName().getString());
        StringBuilder page = new StringBuilder();

        if (!boards.containsKey(board)) {
            // The owner's page, with each forum line turned into a button.
            for (String line : content.split("\\\\n|\n")) {
                var found = LINE.matcher(line);
                if (found.matches()) {
                    String id = found.group(1).toLowerCase(Locale.ROOT);
                    add(page, "button: /" + id + "/ " + boards.get(id) + "|" + root + "~" + id);
                } else if (!line.strip().toLowerCase(Locale.ROOT).startsWith("input")) {
                    add(page, line);
                }
            }
            return page.toString();
        }

        String key = key(rack, base(address), board);
        if (moderator && view.length > 3 && view[3].matches("del\\d{1,9}")) {
            int number = Integer.parseInt(view[3].substring(3));
            Set<Message> doomed = new HashSet<>();
            for (Post p : posts(rack, key)) {
                // Deleting the first post deletes the whole thread.
                if (p.number() == number || p.thread() == number) doomed.add(p.message());
            }
            rack.removeMessages(doomed::contains);
        }
        Map<Integer, List<Post>> threads = new LinkedHashMap<>();
        for (Post p : posts(rack, key)) {
            // Posts arrive oldest first, so re-inserting keeps the last bumped thread at the end.
            List<Post> list = threads.remove(p.thread());
            if (list == null) list = new ArrayList<>();
            list.add(p);
            threads.put(p.thread(), list);
        }

        add(page, "header: /" + board + "/ " + boards.get(board));
        int thread = view.length > 2 && view[2].matches("\\d{1,9}") ? Integer.parseInt(view[2]) : 0;
        if (threads.containsKey(thread)) {
            add(page, "button: Назад|" + root + "~" + board);
            add(page, "input: Ответ (анонимно)|Ответить");
            for (Post p : threads.get(thread)) {
                add(page, "line:");
                show(page, p);
                if (moderator) {
                    add(page, "button: Удалить №" + p.number() + "|" + root + "~" + board + "~" + thread + "~del" + p.number());
                }
                if (page.length() > MAX_PAGE) break;
            }
        } else {
            add(page, "button: Все доски|" + root + "~");
            add(page, "input: Новый тред|Создать");
            List<Integer> order = new ArrayList<>(threads.keySet());
            Collections.reverse(order);
            for (int id : order) {
                List<Post> list = threads.get(id);
                add(page, "line:");
                show(page, list.getFirst());
                add(page, "button: Открыть (" + (list.size() - 1) + " отв.)|" + root + "~" + board + "~" + id);
                if (page.length() > MAX_PAGE) break;
            }
            if (order.isEmpty()) add(page, "center: Тредов пока нет");
        }
        return page.toString();
    }

    private static void add(StringBuilder page, String line) {
        if (!page.isEmpty()) page.append("\\n");
        page.append(line);
    }

    private static void show(StringBuilder page, Post p) {
        add(page, "text: Аноним " + p.message().from().substring(4) + " №" + p.number());
        // Lines starting with ">" are greentext.
        add(page, "text: " + (p.text().startsWith(">") ? "&2" : "") + p.text());
    }

    /** Stores a post. Returns the address to show, or null if it was not stored. */
    static String post(ServerPlayer player, ServerRackBlockEntity rack, String address, String content, String text) {
        String[] view = address.split("~", -1);
        String board = view.length > 1 ? view[1].toLowerCase(Locale.ROOT) : "";
        if (!boards(content).containsKey(board)) return null;
        String key = key(rack, base(address), board);
        List<Post> posts = posts(rack, key);
        int number = posts.stream().mapToInt(Post::number).max().orElse(0) + 1;
        int thread = view.length > 2 && view[2].matches("\\d{1,9}") ? Integer.parseInt(view[2]) : number;
        int target = thread;
        if (thread != number && posts.stream().noneMatch(p -> p.thread() == target)) return null;
        String clean = clean(text);
        if (clean.length() > rack.stats().textLimit() - 24) {
            clean = clean.substring(0, Math.max(0, rack.stats().textLimit() - 24));
        }
        if (clean.isEmpty()) return null;
        // The id is the same for one person inside one thread and differs between threads.
        String id = "anon#" + String.format("%04x", Objects.hash(player.getUUID(), key, thread) & 0xFFFF);
        if (!rack.addMessage(new Message(System.currentTimeMillis(), id, key, "forum",
                number + "|" + thread + "|" + clean))) return null;
        if (posts.size() >= MAX_POSTS) {
            // Like on a real imageboard, the thread nobody has answered for longest goes away.
            Map<Integer, Long> bumped = new HashMap<>();
            for (Post p : posts) bumped.merge(p.thread(), p.message().time(), Math::max);
            bumped.remove(target);
            bumped.entrySet().stream().min(Map.Entry.comparingByValue()).ifPresent(old -> {
                Set<Message> doomed = new HashSet<>();
                for (Post p : posts) if (p.thread() == old.getKey()) doomed.add(p.message());
                rack.removeMessages(doomed::contains);
            });
        }
        return root(address) + "~" + board + "~" + thread;
    }
}
