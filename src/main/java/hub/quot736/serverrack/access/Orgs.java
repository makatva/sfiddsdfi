package hub.quot736.serverrack.access;

import com.mojang.serialization.Codec;
import hub.quot736.serverrack.ServerRackBridge;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.function.Supplier;

/** Buildings and companies, saved with the world. Each entry is [kind, admin, member...]. */
public final class Orgs {
    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, ServerRackBridge.MOD_ID);
    private static final Supplier<AttachmentType<Map<String, List<String>>>> ORGS = TYPES.register("orgs",
            () -> AttachmentType.<Map<String, List<String>>>builder(() -> new HashMap<>())
                    .serialize(Codec.unboundedMap(Codec.STRING, Codec.STRING.listOf()).fieldOf("orgs"))
                    .build());

    /** Network name to password hash. */
    private static final Supplier<AttachmentType<Map<String, String>>> NETWORKS = TYPES.register("networks",
            () -> AttachmentType.<Map<String, String>>builder(() -> new HashMap<>())
                    .serialize(Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("networks"))
                    .build());

    /** True if the password fits. The first one to use a network name sets its password. */
    public static boolean joinNetwork(MinecraftServer server, String network, String password) {
        String hash = hash(key(network), password);
        Map<String, String> known = server.overworld().getData(NETWORKS.get());
        String stored = known.get(key(network));
        if (stored != null) return stored.equals(hash);
        Map<String, String> copy = new HashMap<>(known);
        copy.put(key(network), hash);
        server.overworld().setData(NETWORKS.get(), copy);
        return true;
    }

    private static String hash(String salt, String password) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((salt + ":" + password).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Domain name to the company or building that reserved it. */
    private static final Supplier<AttachmentType<Map<String, String>>> DOMAINS = TYPES.register("domains",
            () -> AttachmentType.<Map<String, String>>builder(() -> new HashMap<>())
                    .serialize(Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("domains"))
                    .build());

    public static String domainOwner(MinecraftServer server, String domain) {
        return server.overworld().getData(DOMAINS.get()).getOrDefault(key(domain), "");
    }

    public static void reserveDomain(MinecraftServer server, String domain, String owner) {
        Map<String, String> copy = new HashMap<>(server.overworld().getData(DOMAINS.get()));
        copy.put(key(domain), owner);
        server.overworld().setData(DOMAINS.get(), copy);
    }

    /** Extra mail address (name@domain) to the player who created it. */
    private static final Supplier<AttachmentType<Map<String, String>>> MAILBOXES = TYPES.register("mailboxes",
            () -> AttachmentType.<Map<String, String>>builder(() -> new HashMap<>())
                    .serialize(Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("mailboxes"))
                    .build());

    public static Map<String, String> mailboxes(MinecraftServer server) {
        return server.overworld().getData(MAILBOXES.get());
    }

    /** A null player removes the address. */
    public static void setMailbox(MinecraftServer server, String address, String player) {
        Map<String, String> copy = new HashMap<>(mailboxes(server));
        if (player == null) copy.remove(key(address));
        else copy.put(key(address), player);
        server.overworld().setData(MAILBOXES.get(), copy);
    }

    /** Coins waiting for an offline owner: iron, gold, diamond, netherite. */
    private static final Supplier<AttachmentType<Map<String, List<Integer>>>> PAYOUTS = TYPES.register("payouts",
            () -> AttachmentType.<Map<String, List<Integer>>>builder(() -> new HashMap<>())
                    .serialize(Codec.unboundedMap(Codec.STRING, Codec.INT.listOf()).fieldOf("payouts"))
                    .build());

    /** "provider, pc, player, query" separated by tabs; the newest 300 entries. */
    private static final Supplier<AttachmentType<List<String>>> SEARCHES = TYPES.register("searches",
            () -> AttachmentType.<List<String>>builder(() -> new ArrayList<>())
                    .serialize(Codec.STRING.listOf().fieldOf("searches"))
                    .build());

    public static void addPayout(MinecraftServer server, String player, int[] coins) {
        Map<String, List<Integer>> copy = new HashMap<>(server.overworld().getData(PAYOUTS.get()));
        List<Integer> old = copy.getOrDefault(key(player), List.of(0, 0, 0, 0));
        List<Integer> sum = new ArrayList<>();
        for (int i = 0; i < 4; i++) sum.add(old.get(i) + coins[i]);
        copy.put(key(player), sum);
        server.overworld().setData(PAYOUTS.get(), copy);
    }

    public static List<Integer> takePayout(MinecraftServer server, String player) {
        Map<String, List<Integer>> copy = new HashMap<>(server.overworld().getData(PAYOUTS.get()));
        List<Integer> coins = copy.remove(key(player));
        if (coins != null) server.overworld().setData(PAYOUTS.get(), copy);
        return coins;
    }

    public static List<String> searches(MinecraftServer server) {
        return server.overworld().getData(SEARCHES.get());
    }

    public static void logSearch(MinecraftServer server, String entry) {
        List<String> copy = new ArrayList<>(searches(server));
        copy.add(entry);
        while (copy.size() > 300) copy.remove(0);
        server.overworld().setData(SEARCHES.get(), copy);
    }

    /** Moderation and ads: blocked "company\tdomain", paid ad views of a domain, ad price of a company. */
    private static final Supplier<AttachmentType<Map<String, Integer>>> MARKET = TYPES.register("market",
            () -> AttachmentType.<Map<String, Integer>>builder(() -> new HashMap<>())
                    .serialize(Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("market"))
                    .build());

    public static Map<String, Integer> market(MinecraftServer server) {
        return server.overworld().getData(MARKET.get());
    }

    /** Zero removes the record. */
    public static void setMarket(MinecraftServer server, String record, int value) {
        Map<String, Integer> copy = new HashMap<>(market(server));
        if (value == 0) copy.remove(record);
        else copy.put(record, value);
        server.overworld().setData(MARKET.get(), copy);
    }

    /** AI chat histories and today's question counts. */
    private static final Supplier<AttachmentType<Map<String, String>>> CHATS = TYPES.register("chats",
            () -> AttachmentType.<Map<String, String>>builder(() -> new HashMap<>())
                    .serialize(Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("chats"))
                    .build());

    public static Map<String, String> chats(MinecraftServer server) {
        return server.overworld().getData(CHATS.get());
    }

    public static void setChats(MinecraftServer server, Map<String, String> value) {
        server.overworld().setData(CHATS.get(), new HashMap<>(value));
    }

    public static void register(IEventBus bus) { TYPES.register(bus); }

    public static String key(String name) { return name.strip().toLowerCase(Locale.ROOT); }

    public static List<String> get(MinecraftServer server, String name) {
        return server.overworld().getData(ORGS.get()).getOrDefault(key(name), List.of());
    }

    public static void put(MinecraftServer server, String name, List<String> entry) {
        Map<String, List<String>> copy = new HashMap<>(server.overworld().getData(ORGS.get()));
        copy.put(key(name), List.copyOf(entry));
        server.overworld().setData(ORGS.get(), copy);
    }

    public static boolean member(MinecraftServer server, String name, String player) {
        List<String> entry = get(server, name);
        return entry.stream().skip(1).anyMatch(player::equalsIgnoreCase);
    }

    public static boolean admin(MinecraftServer server, String name, String player) {
        List<String> entry = get(server, name);
        return entry.size() > 1 && entry.get(1).equalsIgnoreCase(player);
    }

    /** Blocks without an owner are open to everyone. */
    public static boolean canUse(MinecraftServer server, String owner, String player) {
        return owner.isEmpty() || member(server, owner, player);
    }
}
