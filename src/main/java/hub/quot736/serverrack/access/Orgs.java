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
