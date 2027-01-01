package hub.quot736.serverrack.blockentity;

import com.mojang.serialization.Codec;
import com.mrcrayfish.furniture.refurbished.blockentity.ElectricityModuleBlockEntity;
import hub.quot736.serverrack.access.Owned;
import hub.quot736.serverrack.block.GlobalServerRackBlock;
import hub.quot736.serverrack.block.ServerRackBlock;
import hub.quot736.serverrack.menu.RackMenu;
import hub.quot736.serverrack.menu.RackStats;
import hub.quot736.serverrack.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.tags.FluidTags;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

import java.util.*;

public final class ServerRackBlockEntity extends ElectricityModuleBlockEntity implements Owned {
    private String owner = "";
    private String label = "";
    private String network = "";
    private int heat;
    private int ticks;

    public static final int MAX_KEY_LENGTH = 64;

    public record Message(long time, String from, String to, String pc, String text) {}

    public enum WriteResult { STORED, FULL, INVALID_KEY, INVALID_VALUE }

    /** Loaded server racks, used to find global servers. Server thread only. */
    private static final Set<ServerRackBlockEntity> LOADED = Collections.newSetFromMap(new WeakHashMap<>());

    private final Map<String, String> entries = new LinkedHashMap<>();
    private final ArrayDeque<Message> messages = new ArrayDeque<>();
    private final SimpleContainer parts = new SimpleContainer(RackMenu.SIZE) {
        @Override
        public void setChanged() {
            super.setChanged();
            ServerRackBlockEntity.this.setChanged();
        }

        @Override
        public boolean stillValid(Player player) {
            return Container.stillValidBlockEntity(ServerRackBlockEntity.this, player);
        }
    };

    public ServerRackBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.SERVER_RACK_ENTITY.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, ServerRackBlockEntity rack) {
        if (level.isClientSide()) return;
        LOADED.add(rack);
        if (++rack.ticks % 20 == 0) {
            if (rack.isGlobal()) rack.forceChunks(true);
            rack.updateHeat();
        }
    }

    /** A 3x3 area, so that a generator next to the rack stays loaded too. */
    private void forceChunks(boolean force) {
        if (!(this.level instanceof ServerLevel server)) return;
        int centerX = this.worldPosition.getX() >> 4;
        int centerZ = this.worldPosition.getZ() >> 4;
        for (int x = centerX - 1; x <= centerX + 1; x++) {
            for (int z = centerZ - 1; z <= centerZ + 1; z++) {
                if (force || !this.neededByAnother(x, z)) server.setChunkForced(x, z, force);
            }
        }
    }

    private boolean neededByAnother(int x, int z) {
        return LOADED.stream().anyMatch(other -> other != this && !other.isRemoved() && other.level == this.level
                && other.isGlobal() && Math.abs((other.worldPosition.getX() >> 4) - x) <= 1
                && Math.abs((other.worldPosition.getZ() >> 4) - z) <= 1);
    }

    /** Ice, snow blocks and water next to the rack cool it. It stops at 100% and restarts at 50%. */
    private void updateHeat() {
        int cooling = 0;
        for (BlockPos half : new BlockPos[] {this.worldPosition, this.worldPosition.above()}) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos next = half.relative(side);
                BlockState state = this.level.getBlockState(next);
                if (state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE)
                        || state.is(Blocks.SNOW_BLOCK) || this.level.getFluidState(next).is(FluidTags.WATER)) {
                    cooling++;
                }
            }
        }
        if (cooling > 0) this.addHeat(-2 * cooling);
        else if (!this.isWorking()) this.addHeat(-2);
        else if (this.ticks % 100 == 0) this.addHeat(1);
        else this.addHeat(0);
    }

    public boolean hasCreativePart() {
        for (int i = 0; i < this.parts.getContainerSize(); i++) {
            var item = this.parts.getItem(i).getItem();
            if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getPath().endsWith("creative")) {
                return true;
            }
        }
        return false;
    }

    private void addHeat(int amount) {
        // Creative parts never heat up, and installing one cools the rack at once.
        if (this.hasCreativePart()) amount = -100;
        this.heat = Math.max(0, Math.min(100, this.heat + amount));
        this.setChanged();
        boolean hot = this.getBlockState().getValue(ServerRackBlock.OVERHEATED);
        if (!hot && this.heat >= 100) this.setBoth(ServerRackBlock.OVERHEATED, true);
        else if (hot && this.heat <= 50) this.setBoth(ServerRackBlock.OVERHEATED, false);
    }

    private void setBoth(net.minecraft.world.level.block.state.properties.BooleanProperty property, boolean value) {
        BlockPos above = this.worldPosition.above();
        BlockState upper = this.level.getBlockState(above);
        this.level.setBlock(this.worldPosition, this.getBlockState().setValue(property, value), Block.UPDATE_ALL);
        if (upper.is(this.getBlockState().getBlock())) {
            this.level.setBlock(above, upper.setValue(property, value), Block.UPDATE_ALL);
        }
    }

    public int heat() { return this.heat; }
    public int used() { return this.entries.size() + this.messages.size(); }

    @Override public String owner() { return this.owner; }
    @Override public String label() { return this.label; }
    @Override public String network() { return this.network; }
    @Override public void setOwner(String value) { this.owner = value; }
    @Override public void setLabel(String value) { this.label = value; }
    @Override public void setNetwork(String value) { this.network = value; }

    /** Powered global servers with all parts installed, in every dimension. */
    public static List<ServerRackBlockEntity> globalServers(MinecraftServer server) {
        return LOADED.stream()
                .filter(rack -> !rack.isRemoved() && rack.level instanceof ServerLevel level
                        && level.getServer() == server && rack.isGlobal() && rack.isWorking())
                .sorted(Comparator.comparingLong(rack -> rack.getBlockPos().asLong()))
                .toList();
    }

    /** Every loaded working rack, local and global, whether wired together or not. */
    public static List<ServerRackBlockEntity> allServers(MinecraftServer server) {
        return LOADED.stream()
                .filter(rack -> !rack.isRemoved() && rack.level instanceof ServerLevel level
                        && level.getServer() == server && rack.isWorking())
                .sorted(Comparator.comparingLong(rack -> rack.getBlockPos().asLong()))
                .toList();
    }

    public boolean isGlobal() { return this.getBlockState().getBlock() instanceof GlobalServerRackBlock; }
    public boolean isWorking() { return this.isNodePowered() && this.stats().ready()
            && !this.getBlockState().getValue(ServerRackBlock.OVERHEATED); }
    public RackStats stats() { return RackStats.of(this.parts); }
    public Container parts() { return this.parts; }
    public Map<String, String> entries() { return Collections.unmodifiableMap(this.entries); }
    public Iterable<Message> messages() { return this.messages; }

    /** The wrench target covers the whole lower half, so it is easy to click. */
    @Override
    public AABB getNodeInteractBox() {
        return new AABB(-0.01, -0.01, -0.01, 1.01, 1.01, 1.01);
    }

    @Override
    public boolean isNodePowered() {
        return this.getBlockState().getValue(BlockStateProperties.POWERED);
    }

    @Override
    public void setNodePowered(boolean powered) {
        if (this.level == null || this.level.isClientSide() || this.isNodePowered() == powered) return;
        this.level.setBlock(this.worldPosition,
                this.getBlockState().setValue(BlockStateProperties.POWERED, powered), Block.UPDATE_ALL);
        BlockPos above = this.worldPosition.above();
        BlockState upper = this.level.getBlockState(above);
        if (upper.is(this.getBlockState().getBlock())) {
            this.level.setBlock(above, upper.setValue(BlockStateProperties.POWERED, powered), Block.UPDATE_ALL);
        }
    }

    public Optional<String> getValue(String key) {
        return Optional.ofNullable(this.entries.get(key));
    }

    public WriteResult writeEntry(String key, String value) {
        RackStats stats = this.stats();
        if (key.isBlank() || key.length() > MAX_KEY_LENGTH) return WriteResult.INVALID_KEY;
        if (value.length() > stats.textLimit()) return WriteResult.INVALID_VALUE;
        if (!this.entries.containsKey(key) && this.entries.size() >= stats.records()) return WriteResult.FULL;
        this.entries.put(key, value);
        this.trimMessages();
        this.addHeat(2);
        this.setChanged();
        return WriteResult.STORED;
    }

    public boolean deleteEntry(String key) {
        boolean removed = this.entries.remove(key) != null;
        if (removed) this.setChanged();
        return removed;
    }

    /** Returns false when stored data has filled every record. */
    public boolean addMessage(Message message) {
        if (this.entries.size() >= this.stats().records()) return false;
        this.messages.addLast(message);
        this.trimMessages();
        this.addHeat(2);
        this.setChanged();
        return true;
    }

    /** Moves the letters of a mail address to a new one; a null new address deletes them. */
    public void moveMail(String from, String to) {
        List<Message> kept = new ArrayList<>();
        for (Message m : this.messages) {
            if (!m.pc().equals("mail") || !m.to().equalsIgnoreCase(from)) kept.add(m);
            else if (to != null) kept.add(new Message(m.time(), m.from(), to, m.pc(), m.text()));
        }
        this.messages.clear();
        this.messages.addAll(kept);
        this.setChanged();
    }

    public void removeMessages(java.util.function.Predicate<Message> filter) {
        if (this.messages.removeIf(filter)) this.setChanged();
    }

    private void trimMessages() {
        int free = Math.max(0, this.stats().records() - this.entries.size());
        while (this.messages.size() > free) this.messages.removeFirst();
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (this.level instanceof ServerLevel && this.isGlobal()) this.forceChunks(false);
        if (this.level != null) {
            for (int i = 0; i < this.parts.getContainerSize(); i++) {
                Containers.dropItemStack(this.level, pos.getX(), pos.getY(), pos.getZ(), this.parts.removeItemNoUpdate(i));
            }
        }
    }

    /** Stored data and private messages must never be sent to clients with the block. */
    /** Optional console password; empty means none. Never sent to clients. */
    private String password = "";

    public String password() { return this.password; }

    public void setPassword(String value) {
        this.password = value;
        this.setChanged();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        CompoundTag tag = super.getUpdateTag(provider);
        tag.remove("RackEntries");
        tag.remove("Password");
        tag.remove("Messages");
        tag.remove("Items");
        return tag;
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.owner = input.getStringOr("Owner", "");
        this.label = input.getStringOr("Label", "");
        this.network = input.getStringOr("Network", "");
        this.password = input.getStringOr("Password", "");
        this.heat = input.getIntOr("Heat", 0);
        this.parts.getItems().clear();
        ContainerHelper.loadAllItems(input, this.parts.getItems());
        this.entries.clear();
        Iterator<String> stored = input.listOrEmpty("RackEntries", Codec.STRING).iterator();
        while (stored.hasNext()) {
            String key = stored.next();
            if (!stored.hasNext()) break;
            this.entries.put(key, stored.next());
        }
        this.messages.clear();
        List<String> flat = new ArrayList<>();
        input.listOrEmpty("Messages", Codec.STRING).forEach(flat::add);
        for (int i = 0; i + 4 < flat.size(); i += 5) {
            long time;
            try {
                time = Long.parseLong(flat.get(i));
            } catch (NumberFormatException e) {
                continue;
            }
            this.messages.addLast(new Message(time, flat.get(i + 1), flat.get(i + 2), flat.get(i + 3), flat.get(i + 4)));
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("Owner", this.owner);
        output.putString("Label", this.label);
        output.putString("Network", this.network);
        output.putString("Password", this.password);
        output.putInt("Heat", this.heat);
        ContainerHelper.saveAllItems(output, this.parts.getItems(), true);
        ValueOutput.TypedOutputList<String> stored = output.list("RackEntries", Codec.STRING);
        this.entries.forEach((key, value) -> {
            stored.add(key);
            stored.add(value);
        });
        ValueOutput.TypedOutputList<String> chat = output.list("Messages", Codec.STRING);
        for (Message m : this.messages) {
            chat.add(Long.toString(m.time()));
            chat.add(m.from());
            chat.add(m.to());
            chat.add(m.pc());
            chat.add(m.text());
        }
    }
}
