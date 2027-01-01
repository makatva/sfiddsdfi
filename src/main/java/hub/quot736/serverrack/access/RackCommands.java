package hub.quot736.serverrack.access;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mrcrayfish.furniture.refurbished.blockentity.ComputerBlockEntity;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.ArrayList;
import java.util.List;

/** /srb: buildings and companies, names and networks. Block commands act on the block you look at. */
public final class RackCommands {
    public static final String NETWORK_KEY = "server_rack_bridge:network";

    private interface Action {
        String run(ServerPlayer player, CommandContext<CommandSourceStack> context);
    }

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("srb")
                .then(Commands.literal("create")
                        .then(create("company"))
                        .then(create("building")))
                .then(Commands.literal("member")
                        .then(member("add", true))
                        .then(member("remove", false)))
                .then(Commands.literal("owner").then(Commands.argument("player", StringArgumentType.word())
                        .then(Commands.argument("org", StringArgumentType.greedyString())
                                .executes(c -> run(c, (p, x) -> owner(p, StringArgumentType.getString(x, "player"),
                                        StringArgumentType.getString(x, "org")))))))
                .then(text("claim", "org", (p, c) -> claim(p, StringArgumentType.getString(c, "org"))))
                .then(Commands.literal("release").executes(c -> run(c, (p, x) -> claim(p, ""))))
                .then(text("name", "text", (p, c) -> name(p, StringArgumentType.getString(c, "text"))))
                .then(text("network", "net", (p, c) -> network(p, StringArgumentType.getString(c, "net"))))
                .then(Commands.literal("info").executes(c -> run(c, (p, x) -> info(p)))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> text(String literal, String arg, Action action) {
        return Commands.literal(literal).then(Commands.argument(arg, StringArgumentType.greedyString())
                .executes(c -> run(c, action)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> create(String kind) {
        return text(kind, "org", (p, c) -> {
            String org = StringArgumentType.getString(c, "org");
            if (!Orgs.get(p.level().getServer(), org).isEmpty()) return "This name is already taken";
            Orgs.put(p.level().getServer(), org, List.of(kind, p.getName().getString()));
            return "Created: " + org + ". Now look at a rack: /srb claim " + org;
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> member(String literal, boolean add) {
        return Commands.literal(literal).then(Commands.argument("player", StringArgumentType.word())
                .then(Commands.argument("org", StringArgumentType.greedyString()).executes(c -> run(c, (p, x) -> {
                    var server = p.level().getServer();
                    String org = StringArgumentType.getString(x, "org");
                    String who = StringArgumentType.getString(x, "player");
                    if (!Orgs.admin(server, org, p.getName().getString())) return "Only the creator can do this";
                    List<String> entry = new ArrayList<>(Orgs.get(server, org));
                    if (add && !Orgs.member(server, org, who)) entry.add(who);
                    if (!add) {
                        if (who.equalsIgnoreCase(entry.get(1))) return "The creator cannot be removed";
                        for (int i = entry.size() - 1; i > 1; i--) {
                            if (entry.get(i).equalsIgnoreCase(who)) entry.remove(i);
                        }
                    }
                    Orgs.put(server, org, entry);
                    return "Members: " + String.join(", ", entry.subList(1, entry.size()));
                }))));
    }

    private static int run(CommandContext<CommandSourceStack> context, Action action) throws CommandSyntaxException {
        String result = action.run(context.getSource().getPlayerOrException(), context);
        context.getSource().sendSuccess(() -> Component.literal(result), false);
        return 1;
    }

    private static BlockEntity target(ServerPlayer player) {
        if (!(player.pick(6.0, 1.0F, false) instanceof BlockHitResult hit)) return null;
        BlockPos pos = hit.getBlockPos();
        BlockEntity entity = player.level().getBlockEntity(pos);
        // The upper half of a rack has no block entity of its own.
        if (entity == null && player.level().getBlockEntity(pos.below()) instanceof ServerRackBlockEntity rack) {
            return rack;
        }
        return entity;
    }

    private static boolean allowed(ServerPlayer player, Owned owned) {
        return Orgs.canUse(player.level().getServer(), owned.owner(), player.getName().getString());
    }

    /** Makes another player the owner of a company: they manage members and receive the payments. */
    private static String owner(ServerPlayer player, String who, String org) {
        var server = player.level().getServer();
        if (!Orgs.admin(server, org, player.getName().getString())) return "Only the owner can do this";
        List<String> entry = new ArrayList<>(Orgs.get(server, org));
        for (int i = entry.size() - 1; i > 0; i--) {
            if (entry.get(i).equalsIgnoreCase(who)) entry.remove(i);
        }
        entry.add(1, who);
        Orgs.put(server, org, entry);
        return "New owner " + org + ": " + who;
    }

    private static String claim(ServerPlayer player, String org) {
        BlockEntity entity = target(player);
        if (!(entity instanceof Owned owned)) return "Look at a rack or a terminal";
        if (!allowed(player, owned)) return "This block belongs to others: " + owned.owner();
        if (!org.isEmpty() && !Orgs.member(player.level().getServer(), org, player.getName().getString())) {
            return "You are not a member of: " + org;
        }
        owned.setOwner(org.isEmpty() ? "" : Orgs.key(org));
        entity.setChanged();
        return org.isEmpty() ? "Owner removed" : "Owner: " + org;
    }

    private static String name(ServerPlayer player, String label) {
        BlockEntity entity = target(player);
        if (!(entity instanceof Owned owned) || !allowed(player, owned)) return "No accessible rack in front of you";
        owned.setLabel(label.length() > 32 ? label.substring(0, 32) : label);
        entity.setChanged();
        return "Name: " + owned.label();
    }

    private static String network(ServerPlayer player, String value) {
        String[] parts = value.strip().split(" ", 2);
        String network = parts[0].equals("-") ? "" : Orgs.key(parts[0]);
        if (!network.isEmpty() && parts.length < 2) return "/srb network <network> <password>";
        BlockEntity entity = target(player);
        boolean mine = entity instanceof ComputerBlockEntity
                || entity instanceof Owned block && allowed(player, block);
        if (!mine) return "Look at your rack or computer";
        // The password is checked for computers and racks alike, or it could be bypassed.
        if (!network.isEmpty() && !Orgs.joinNetwork(player.level().getServer(), network, parts[1])) {
            return "Wrong network password";
        }
        if (entity instanceof ComputerBlockEntity computer) {
            computer.getPersistentData().putString(NETWORK_KEY, network);
        } else if (entity instanceof Owned owned && allowed(player, owned)) {
            owned.setNetwork(network);
        } else {
            return "Look at your rack or computer";
        }
        entity.setChanged();
        return network.isEmpty() ? "Network reset" : "Network: " + network;
    }

    private static String info(ServerPlayer player) {
        BlockEntity entity = target(player);
        if (entity instanceof ComputerBlockEntity computer) {
            return "Computer network: " + computer.getPersistentData().getStringOr(NETWORK_KEY, "");
        }
        if (!(entity instanceof Owned owned) || !allowed(player, owned)) return "No accessible rack in front of you";
        String text = "Name: " + owned.label() + ", owner: " + owned.owner() + ", network: " + owned.network();
        if (entity instanceof ServerRackBlockEntity rack) {
            text += ", disk: " + rack.used() + "/" + rack.stats().records() + ", heat: " + rack.heat() + "%";
        }
        return text;
    }
}
