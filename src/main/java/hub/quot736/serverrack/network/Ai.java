package hub.quot736.serverrack.network;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import hub.quot736.serverrack.access.Orgs;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A real chat bot on a site: the page line "ai: hint|button|instructions". The API key lives only in
 * config/server_rack_bridge_ai.properties on the server. Chats are saved with the world. Server thread only,
 * except the HTTP request itself.
 */
final class Ai {
    private static final Pattern LINE = Pattern.compile("(?im)^\\s*ai\\s*:(.*)$");
    private static final int HISTORY = 10;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private record Turn(String role, String text) {}

    private static final Set<String> WAITING = new HashSet<>();

    private static List<Turn> load(MinecraftServer server, String key) {
        List<Turn> turns = new ArrayList<>();
        String stored = Orgs.chats(server).get(key);
        if (stored != null) {
            for (var item : JsonParser.parseString(stored).getAsJsonArray()) {
                var turn = item.getAsJsonObject();
                turns.add(new Turn(turn.get("role").getAsString(), turn.get("content").getAsString()));
            }
        }
        return turns;
    }

    private static void save(MinecraftServer server, String key, List<Turn> turns) {
        Map<String, String> all = new HashMap<>(Orgs.chats(server));
        JsonArray array = new JsonArray();
        for (Turn turn : turns) array.add(message(turn.role(), turn.text()));
        if (turns.isEmpty()) all.remove(key);
        else all.put(key, array.toString());
        Orgs.setChats(server, all);
    }

    private static String lines(String content) {
        return content.replace("\\n", "\n");
    }

    static boolean used(String content) {
        return content != null && LINE.matcher(lines(content)).find();
    }

    private static String key(ServerPlayer player, String address) {
        return player.getUUID() + " " + Forum.base(address);
    }

    /** The owner's page with the input and the chat (newest first) in place of the "ai:" line. */
    static String render(ServerPlayer player, String address, String content) {
        String key = key(player, address);
        if (address.endsWith("~new") && !WAITING.contains(key)) save(player.level().getServer(), key, List.of());
        Matcher found = LINE.matcher(lines(content));
        if (!found.find()) return content;
        String[] parts = found.group(1).strip().split("\\|", 3);
        StringBuilder chat = new StringBuilder("input: " + (parts[0].isEmpty() ? "Ask something" : parts[0])
                + "|" + (parts.length > 1 ? parts[1] : "Send"));
        String root = Forum.root(address);
        if (WAITING.contains(key)) chat.append("\ncenter: Thinking...\nbutton: Refresh|").append(root).append('~');
        List<Turn> turns = load(player.level().getServer(), key);
        // Each question stays above its answer while the pairs go from new to old.
        int end = turns.size();
        for (int i = turns.size() - 1; i >= 0; i--) {
            if (!turns.get(i).role().equals("user")) continue;
            chat.append("\nline:");
            for (Turn turn : turns.subList(i, end)) {
                String who = turn.role().equals("user") ? "&9You: " : "&6AI: ";
                for (String line : turn.text().split("\n")) {
                    String clean = Forum.clean(line.replace('[', '(').replace(']', ')'));
                    if (clean.isEmpty()) continue;
                    chat.append("\ntext: ").append(who).append(clean);
                    who = "";
                }
            }
            end = i;
        }
        if (!turns.isEmpty()) chat.append("\nbutton: New chat|").append(root).append("~new");
        StringBuilder page = new StringBuilder();
        boolean placed = false;
        for (String line : lines(content).split("\n")) {
            if (LINE.matcher(line).matches()) {
                if (!placed) page.append(chat).append('\n');
                placed = true;
            } else if (!line.strip().toLowerCase(Locale.ROOT).startsWith("input")) {
                page.append(line).append('\n');
            }
        }
        return page.toString().stripTrailing().replace("\n", "\\n");
    }

    /** Starts a request. Returns a problem to show, or null; "done" runs on the server thread. */
    static String ask(ServerPlayer player, String address, String content, String text, Consumer<ServerPlayer> done) {
        String key = key(player, address);
        String question = Forum.clean(text);
        if (question.isEmpty()) return "Type a question";
        if (WAITING.contains(key)) return "Wait for the previous answer";
        Properties config;
        try {
            config = config();
        } catch (IOException e) {
            return "Cannot read the AI config";
        }
        String apiKey = config.getProperty("api_key", "").strip();
        if (apiKey.isEmpty()) return "No api_key in config/server_rack_bridge_ai.properties";
        String today = LocalDate.now() + " " + player.getUUID();
        String set = config.getProperty("daily_limit", "").strip();
        int limit = set.matches("\\d{1,6}") ? Integer.parseInt(set) : 50;
        MinecraftServer server = player.level().getServer();
        int used = Integer.parseInt(Orgs.chats(server).getOrDefault("used " + today, "0"));
        if (used >= limit) return "Daily limit reached";

        Matcher found = LINE.matcher(lines(content));
        String[] parts = found.find() ? found.group(1).strip().split("\\|", 3) : new String[0];
        String system = "You are a chat assistant on a website inside the game Minecraft. Answer briefly, "
                + "in plain text without markdown, in the user's language. "
                + (parts.length > 2 ? parts[2] : "");

        List<Turn> turns = load(server, key);
        turns.add(new Turn("user", question));
        while (turns.size() > HISTORY || !turns.getFirst().role().equals("user")) turns.removeFirst();

        boolean claude = apiKey.startsWith("sk-ant-");
        boolean router = apiKey.startsWith("sk-or-");
        String model = config.getProperty("model", "").strip();
        if (model.isEmpty()) model = claude ? "claude-haiku-5-5" : router ? "openrouter/free" : "gpt-oss-120b";
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        JsonArray messages = new JsonArray();
        if (claude) body.addProperty("system", system);
        else messages.add(message("system", system));
        for (Turn turn : turns) messages.add(message(turn.role(), turn.text()));
        body.add("messages", messages);
        body.addProperty(claude || router ? "max_tokens" : "max_completion_tokens", claude ? 500 : 2000);

        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(claude
                        ? "https://api.anthropic.com/v1/messages" : router ? "https://openrouter.ai/api/v1/chat/completions"
                        : "https://api.cerebras.ai/v1/chat/completions"))
                .timeout(Duration.ofSeconds(60))
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()));
        if (claude) request.header("x-api-key", apiKey).header("anthropic-version", "2023-06-01");
        else request.header("authorization", "Bearer " + apiKey);

        WAITING.add(key);
        save(server, key, turns);
        Map<String, String> all = new HashMap<>(Orgs.chats(server));
        all.keySet().removeIf(k -> k.startsWith("used ") && !k.startsWith("used " + LocalDate.now()));
        all.put("used " + today, Integer.toString(used + 1));
        Orgs.setChats(server, all);
        UUID id = player.getUUID();
        HTTP.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString())
                .handle((response, error) -> answer(claude, response, error))
                .thenAccept(answer -> server.execute(() -> {
                    WAITING.remove(key);
                    List<Turn> latest = load(server, key);
                    latest.add(new Turn("assistant", answer));
                    save(server, key, latest);
                    ServerPlayer online = server.getPlayerList().getPlayer(id);
                    if (online != null) done.accept(online);
                }));
        return null;
    }

    private static JsonObject message(String role, String text) {
        JsonObject result = new JsonObject();
        result.addProperty("role", role);
        result.addProperty("content", text);
        return result;
    }

    private static String answer(boolean claude, HttpResponse<String> response, Throwable error) {
        if (error != null) return "Error: no connection to the AI service.";
        if (response.statusCode() == 429) return "The free limit of the AI service is used up, try later.";
        if (response.statusCode() != 200) return "Error " + response.statusCode() + ": check the key and model.";
        try {
            JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
            String text = "";
            if (claude) {
                for (var block : json.getAsJsonArray("content")) {
                    var part = block.getAsJsonObject();
                    if (part.get("type").getAsString().equals("text")) text += part.get("text").getAsString();
                }
            } else {
                text = json.getAsJsonArray("choices").get(0).getAsJsonObject()
                        .getAsJsonObject("message").get("content").getAsString();
            }
            if (text.isBlank()) return "Empty answer, try again.";
            return text.length() > 1500 ? text.substring(0, 1500) + "..." : text;
        } catch (RuntimeException e) {
            return "Error: unexpected answer from the AI service.";
        }
    }

    private static Properties config() throws IOException {
        Path file = FMLPaths.CONFIGDIR.get().resolve("server_rack_bridge_ai.properties");
        if (Files.notExists(file)) {
            Files.writeString(file, "# OpenRouter (sk-or-...), Claude (sk-ant-...) or Cerebras key. Never publish this file.\n"
                    + "api_key=\n# empty = openrouter/free, claude-haiku-5-5 or gpt-oss-120b\nmodel=\n"
                    + "# questions per player per day\ndaily_limit=50\n");
        }
        Properties result = new Properties();
        try (var reader = Files.newBufferedReader(file)) {
            result.load(reader);
        }
        return result;
    }
}
