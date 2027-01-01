package hub.quot736.serverrack.network;

import com.mrcrayfish.furniture.refurbished.blockentity.ComputerBlockEntity;
import com.mrcrayfish.furniture.refurbished.electricity.IElectricityNode;
import com.mrcrayfish.furniture.refurbished.inventory.ComputerMenu;
import hub.quot736.serverrack.access.Orgs;
import hub.quot736.serverrack.blockentity.DataTerminalBlockEntity;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.*;

/**
 * Alarms. A building is everything wired together with the terminal or rack; a company is its members
 * and everyone at a computer wired to one of its racks.
 */
public final class Alarm {
    private static final Map<String, Long> LAST = new HashMap<>();

    /** A redstone signal reached a data terminal. */
    public static void fromTerminal(DataTerminalBlockEntity terminal) {
        if (!terminal.isNodePowered() || !(terminal.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) {
            return;
        }
        BlockPos pos = terminal.getBlockPos();
        String name = terminal.label().isEmpty() ? pos.toShortString() : terminal.label();
        if (send(level.getServer(), terminal.owner(), wired(terminal), level.dimension() + " " + pos.asLong(),
                "ALARM in building " + name + "!")) {
            level.playSound(null, pos, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 3, 1);
        }
    }

    /** "alarm [text]" in the rack console: the whole company. */
    static String command(ServerPlayer player, ServerRackBlockEntity rack, String args) {
        var server = player.level().getServer();
        String company = rack.owner();
        if (company.isEmpty() || !Orgs.canUse(server, company, player.getName().getString())) {
            return "Only members of the owner company can do this.";
        }
        Set<BlockPos> computers = new HashSet<>();
        for (ServerRackBlockEntity other : ServerRackBlockEntity.allServers(server)) {
            if (other.getLevel() == player.level() && other.owner().equals(company)) computers.addAll(wired(other));
        }
        String text = args.isBlank() ? "" : ": " + args.replace("§", "");
        return send(server, company, computers, "company " + company, "ALARM from " + company + text)
                ? "Alarm sent." : "Wait 10 seconds.";
    }

    private static Set<BlockPos> wired(IElectricityNode from) {
        Set<BlockPos> result = new HashSet<>();
        for (Object node : Net.search(from)) {
            if (node instanceof ComputerBlockEntity computer) result.add(computer.getComputerPos());
        }
        return result;
    }

    private static boolean send(net.minecraft.server.MinecraftServer server, String company, Set<BlockPos> computers,
            String source, String text) {
        long now = System.currentTimeMillis();
        if (now - LAST.getOrDefault(source, 0L) < 10_000) return false;
        LAST.put(source, now);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            boolean atComputer = player.containerMenu instanceof ComputerMenu menu
                    && menu.getComputer() instanceof ComputerBlockEntity computer
                    && computers.contains(computer.getComputerPos());
            boolean member = !company.isEmpty() && Orgs.canUse(server, company, player.getName().getString());
            if (!atComputer && !member) continue;
            player.sendSystemMessage(Component.literal("§c§l" + text));
            player.level().playSound(null, player.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1, 1);
        }
        return true;
    }
}
