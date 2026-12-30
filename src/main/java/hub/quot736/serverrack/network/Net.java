package hub.quot736.serverrack.network;

import com.mrcrayfish.furniture.refurbished.blockentity.ComputerBlockEntity;
import com.mrcrayfish.furniture.refurbished.computer.Program;
import com.mrcrayfish.furniture.refurbished.electricity.IElectricityNode;
import com.mrcrayfish.furniture.refurbished.inventory.ComputerMenu;
import hub.quot736.serverrack.ServerRackBridge;
import hub.quot736.serverrack.access.Orgs;
import hub.quot736.serverrack.access.RackCommands;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity.Message;
import hub.quot736.serverrack.computer.MessengerProgram;
import hub.quot736.serverrack.computer.ServerRackProgram;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.*;

public final class Net {
    private static final Map<UUID, Long> LAST_MESSAGE = new HashMap<>();
    static final String NAME_KEY = "server_rack_bridge:pc_name";
    private static final String PREFS_KEY = "server_rack_bridge:prefs";
    /** Client side: theme + 10 * wallpaper + 100 * language, by computer position. */
    public static final Map<BlockPos, Integer> CLIENT_PREFS = new HashMap<>();

    /** Client to server. */
    public record Action(BlockPos computer, String action, BlockPos rack, String a, String b)
            implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Action> TYPE =
                new CustomPacketPayload.Type<>(ServerRackBridge.id("action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Action::computer,
                ByteBufCodecs.stringUtf8(16), Action::action,
                BlockPos.STREAM_CODEC, Action::rack,
                ByteBufCodecs.stringUtf8(128), Action::a,
                ByteBufCodecs.stringUtf8(8000), Action::b,
                Action::new);

        @Override
        public CustomPacketPayload.Type<Action> type() { return TYPE; }
    }

    /** Server to client. */
    public record Reply(BlockPos computer, String kind, String a, String b) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Reply> TYPE =
                new CustomPacketPayload.Type<>(ServerRackBridge.id("reply"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Reply> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Reply::computer,
                ByteBufCodecs.stringUtf8(16), Reply::kind,
                ByteBufCodecs.stringUtf8(64), Reply::a,
                ByteBufCodecs.stringUtf8(16000), Reply::b,
                Reply::new);

        @Override
        public CustomPacketPayload.Type<Reply> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("2");
        registrar.playToServer(Action.TYPE, Action.CODEC,
                (payload, context) -> context.enqueueWork(() -> onAction(payload, context)));
        registrar.playToClient(Reply.TYPE, Reply.CODEC,
                (payload, context) -> context.enqueueWork(() -> onReply(payload, context)));
    }

    private static List<IElectricityNode> search(IElectricityNode start) {
        // Also walk through generators, so star-shaped wiring works.
        return List.copyOf(IElectricityNode.searchNodes(start, 128, true,
                node -> node.isSourceNode() || node.canPowerTraverseNode(),
                node -> node instanceof ServerRackBlockEntity));
    }

    public static List<ServerRackBlockEntity> connectedRacks(IElectricityNode computer) {
        return search(computer).stream()
                .filter(ServerRackBlockEntity.class::isInstance)
                .map(ServerRackBlockEntity.class::cast)
                .filter(ServerRackBlockEntity::isNodePowered)
                .sorted(Comparator.comparingLong(rack -> rack.getBlockPos().asLong()))
                .toList();
    }

    static boolean allowed(ServerPlayer player, ServerRackBlockEntity rack) {
        return Orgs.canUse(player.level().getServer(), rack.owner(), player.getName().getString());
    }

    /** A wired rack is visible only to members, on computers of the same named network. */
    static boolean visible(ServerPlayer player, ComputerBlockEntity computer, ServerRackBlockEntity rack) {
        return allowed(player, rack)
                && rack.network().equals(computer.getPersistentData().getStringOr(RackCommands.NETWORK_KEY, ""));
    }

    private static void reply(ServerPlayer player, BlockPos computer, String kind, String a, String b) {
        PacketDistributor.sendToPlayer(player, new Reply(computer, kind, a, b));
    }

    private static String clean(String text, int max) {
        String result = text.replaceAll("[\\p{Cntrl}§]", " ").strip();
        return result.length() > max ? result.substring(0, max) : result;
    }

    private static void onAction(Action packet, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)
                || !(player.containerMenu instanceof ComputerMenu menu)
                || !(menu.getComputer() instanceof ComputerBlockEntity computer)
                || !computer.getComputerPos().equals(packet.computer())
                || !computer.isValid(player)) {
            return;
        }
        BlockPos pos = packet.computer();
        var data = computer.getPersistentData();
        String action = packet.action();
        if (action.equals("hello")) {
            reply(player, pos, "prefs", Integer.toString(data.getIntOr(PREFS_KEY, 0)), "");
            return;
        }
        if (!computer.isNodePowered()) {
            reply(player, pos, "status", "computer_unpowered", "");
            if (action.startsWith("chat")) reply(player, pos, "chat", "", "!off");
            return;
        }
        boolean console = computer.getProgram() instanceof ServerRackProgram;
        boolean messenger = computer.getProgram() instanceof MessengerProgram;

        if (messenger && action.equals("rename")) {
            data.putString(NAME_KEY, clean(packet.a(), 16));
            computer.setChanged();
        } else if (messenger && action.equals("prefs")) {
            try {
                int value = Math.floorMod(Integer.parseInt(packet.a()), 1000);
                data.putInt(PREFS_KEY, value);
                computer.setChanged();
                reply(player, pos, "prefs", Integer.toString(value), "");
            } catch (NumberFormatException ignored) {
                // Not sent by this mod's client.
            }
        } else if (messenger && action.startsWith("chat")) {
            chat(player, computer, packet);
        } else if (console && action.startsWith("kv")) {
            command(player, computer, packet);
        }
    }

    private static String cut(String text) {
        return text.length() > 15_000 ? text.substring(0, 15_000) : text;
    }

    /** a = "" or "srv", rack = the connected server, b = the command line. */
    private static void command(ServerPlayer player, ComputerBlockEntity computer, Action packet) {
        String line = packet.b().strip();
        boolean connecting = packet.a().isEmpty() && line.toLowerCase(Locale.ROOT).startsWith("connect ");
        if (packet.a().startsWith("pay:")) {
            reply(player, packet.computer(), "status", "cmd",
                    cut(Web.purchase(player, computer, packet.a().substring(4), line)));
            return;
        }
        if (packet.a().startsWith("mail:")) {
            String[] parts = packet.a().split(":", 3);
            reply(player, packet.computer(), "status", "cmd", cut(Web.mailApp(player, computer,
                    parts.length > 1 ? parts[1] : "", parts.length > 2 ? parts[2] : "", line)));
            return;
        }
        if (packet.a().startsWith("form:")) {
            reply(player, packet.computer(), "status", "cmd",
                    cut(Web.form(player, computer, packet.a().substring(5), line)));
            return;
        }
        if (packet.a().startsWith("web:")) {
            reply(player, packet.computer(), "status", "cmd",
                    cut(Web.browse(player, computer, line)));
            return;
        }
        if (packet.a().startsWith("edit:")) {
            reply(player, packet.computer(), "status", "cmd",
                    cut(Web.edit(player, computer, packet.a().substring(5), line)));
            return;
        }
        String result = connecting ? Shell.connect(player, computer, line.substring(8).strip())
                : Shell.run(player, computer, packet.a(), packet.rack(), line);
        reply(player, packet.computer(), "status", "cmd", cut(result));
    }

    /** a = "local", "global" or "dm:nickname"; b = text for chat_send. */
    private static void chat(ServerPlayer player, ComputerBlockEntity computer, Action packet) {
        ServerLevel level = player.level();
        String me = player.getName().getString();
        String pcName = computer.getPersistentData().getStringOr(NAME_KEY, "");
        if (pcName.isEmpty()) pcName = "PC-" + Math.floorMod(packet.computer().hashCode(), 10000);

        List<ServerRackBlockEntity> local = connectedRacks(computer).stream()
                .filter(rack -> !rack.isGlobal() && rack.isWorking() && visible(player, computer, rack)).toList();
        List<ServerRackBlockEntity> global = ServerRackBlockEntity.globalServers(level.getServer())
                .stream().filter(rack -> allowed(player, rack)).toList();

        boolean dm = packet.a().startsWith("dm:");
        boolean wide = packet.a().equals("global");
        String target = dm ? clean(packet.a().substring(3), 16) : "";

        // Private messages prefer the global server, so they reach other buildings.
        List<ServerRackBlockEntity> route = wide || (dm && !global.isEmpty()) ? global : local;

        String problem = "";
        if (route.isEmpty()) {
            problem = wide ? "!noglobal" : "!noserver";
        } else if (packet.action().equals("chat_send")) {
            int limit = route.stream().mapToInt(r -> r.stats().textLimit()).max().orElse(0);
            int cooldown = route.stream().mapToInt(r -> r.stats().cooldown()).min().orElse(0);
            String text = clean(packet.b(), Math.min(limit, 500));
            long now = System.currentTimeMillis();
            if (!text.isEmpty() && (!dm || !target.isEmpty())
                    && now - LAST_MESSAGE.getOrDefault(player.getUUID(), 0L) >= cooldown) {
                Message message = new Message(now, me, target, pcName, text);
                if (route.stream().anyMatch(r -> r.addMessage(message))) LAST_MESSAGE.put(player.getUUID(), now);
                else problem = "!full";
            }
        }

        List<ServerRackBlockEntity> sources = new ArrayList<>(wide ? global : local);
        if (dm) sources.addAll(global);
        List<Message> visible = new ArrayList<>();
        for (ServerRackBlockEntity rack : sources) {
            for (Message m : rack.messages()) {
                boolean mine = m.from().equalsIgnoreCase(me) || m.to().equalsIgnoreCase(me);
                if (dm ? !m.to().isEmpty() && mine : m.to().isEmpty()) visible.add(m);
            }
        }
        visible.sort(Comparator.comparingLong(Message::time));

        StringBuilder log = new StringBuilder(problem);
        for (Message m : visible.subList(Math.max(0, visible.size() - 20), visible.size())) {
            if (!log.isEmpty()) log.append('\n');
            if (dm) log.append(m.from()).append(" > ").append(m.to());
            else log.append(m.pc()).append(" (").append(m.from()).append(')');
            log.append(": ").append(m.text());
        }
        reply(player, packet.computer(), "chat", pcName, log.toString());
    }

    private static void onReply(Reply packet, IPayloadContext context) {
        if (packet.kind().equals("prefs")) {
            CLIENT_PREFS.put(packet.computer(), Integer.parseInt(packet.a()));
            return;
        }
        if (!(context.player().containerMenu instanceof ComputerMenu menu)
                || !menu.getComputer().getComputerPos().equals(packet.computer())) {
            return;
        }
        Program program = menu.getComputer().getProgram();
        if (packet.kind().equals("chat") && program instanceof MessengerProgram messenger) {
            messenger.pcName = packet.a();
            messenger.log = packet.b();
        } else if (packet.kind().equals("status") && program instanceof ServerRackProgram console) {
            console.status = packet.a();
            console.value = packet.b();
            console.replies++;
        }
    }
}
