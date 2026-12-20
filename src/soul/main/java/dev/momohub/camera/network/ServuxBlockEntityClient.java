package dev.momohub.camera.network;

import dev.momohub.camera.SoulOutPlus;
import dev.momohub.camera.render.ReadOnlyContainerScreen;
import fi.dy.masa.malilib.interfaces.IDataSyncer;
import fi.dy.masa.malilib.network.IClientPayloadData;
import fi.dy.masa.malilib.util.data.tag.BaseData;
import fi.dy.masa.malilib.util.data.tag.CompoundData;
import fi.dy.masa.malilib.util.data.tag.converter.DataConverterNbt;
import fi.dy.masa.malilib.util.data.tag.util.DataByteBufUtils;
import fi.dy.masa.malilib.util.data.tag.util.DataFileUtils;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;

/**
 * Client for Servux {@code servux:entity_data} Protocol v2 (and MiniHUD/Litematica fallback)
 * to fetch BlockEntity NBT for read-only container previews with 1-tick live refresh.
 */
public final class ServuxBlockEntityClient {
    public static final Identifier CHANNEL_ID = Identifier.fromNamespaceAndPath("servux", "entity_data");

    private static final int PROTOCOL_VERSION = 2;
    private static final int PACKET_S2C_METADATA = 1;
    private static final int PACKET_C2S_METADATA_REQUEST = 2;
    private static final int PACKET_C2S_BLOCK_ENTITY_REQUEST = 3;
    private static final int PACKET_S2C_BLOCK_NBT_RESPONSE_SIMPLE = 5;

    private static final int MAX_METADATA_BYTES = 16 * 1024;
    private static final int MAX_WIRE_BYTES = 1024 * 1024;
    private static final int MAX_NBT_BYTES = 4 * 1024 * 1024;
    private static final long REQUEST_TIMEOUT_MS = 2000L;

    private static final Map<BlockPos, CompoundTag> CACHE = new ConcurrentHashMap<>();
    private static BlockPos pendingPrimaryPos;
    private static @Nullable BlockPos pendingPairedPos;
    private static long pendingSinceMs;
    private static boolean metadataRequested;
    private static boolean channelOwned;
    private static boolean initialized;
    private static boolean miniHudLookedUp;
    private static @Nullable MiniHudChannel miniHud;

    private ServuxBlockEntityClient() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;

        // Avoid colliding with MiniHUD on the same servux:entity_data channel.
        if (FabricLoader.getInstance().isModLoaded("minihud")) {
            channelOwned = false;
            return;
        }

        boolean c2s = false;
        boolean s2c = false;
        try {
            PayloadTypeRegistry.serverboundPlay().register(ServuxPayload.TYPE, ServuxPayload.CODEC);
            c2s = true;
        } catch (IllegalArgumentException e) {
            SoulOutPlus.LOGGER.warn("servux:entity_data C2S payload already registered: {}", e.getMessage());
        }
        try {
            PayloadTypeRegistry.clientboundPlay().register(ServuxPayload.TYPE, ServuxPayload.CODEC);
            s2c = true;
        } catch (IllegalArgumentException e) {
            SoulOutPlus.LOGGER.warn("servux:entity_data S2C payload already registered: {}", e.getMessage());
        }
        channelOwned = c2s && s2c;
        if (channelOwned) {
            try {
                ClientPlayNetworking.registerGlobalReceiver(ServuxPayload.TYPE, (payload, context) ->
                        context.client().execute(() -> handlePayload(context.client(), payload))
                );
            } catch (IllegalArgumentException e) {
                channelOwned = false;
                SoulOutPlus.LOGGER.warn("servux:entity_data receiver already registered: {}", e.getMessage());
            }
        }
    }

    public static void requestAndOpenContainer(BlockPos pos, @Nullable BlockPos pairedPos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        BlockPos primary = pos.immutable();
        BlockPos paired = pairedPos != null ? pairedPos.immutable() : null;

        if (channelOwned && ClientPlayNetworking.canSend(ServuxPayload.TYPE)) {
            if (!metadataRequested) {
                metadataRequested = true;
                ClientPlayNetworking.send(ServuxPayload.metadataRequest());
            }
            CACHE.remove(primary);
            if (paired != null) {
                CACHE.remove(paired);
            }
            pendingPrimaryPos = primary;
            pendingPairedPos = paired;
            pendingSinceMs = System.currentTimeMillis();
            ClientPlayNetworking.send(ServuxPayload.blockEntityRequest(primary));
            if (paired != null) {
                ClientPlayNetworking.send(ServuxPayload.blockEntityRequest(paired));
            }
            return;
        }

        MiniHudChannel bridge = getMiniHudChannel();
        if (bridge != null && ClientPlayNetworking.canSend(bridge.id)) {
            if (!metadataRequested) {
                metadataRequested = bridge.requestMetadata();
            }
            CACHE.remove(primary);
            if (paired != null) {
                CACHE.remove(paired);
            }
            pendingPrimaryPos = primary;
            pendingPairedPos = paired;
            pendingSinceMs = System.currentTimeMillis();
            bridge.requestBlock(primary);
            if (paired != null) {
                bridge.requestBlock(paired);
            }
            return;
        }

        IDataSyncer syncer = findExternalSyncer();
        if (syncer != null) {
            CompoundTag primaryNbt = requestExternal(syncer, mc, primary);
            CompoundTag pairedNbt = paired != null ? requestExternal(syncer, mc, paired) : null;
            if (primaryNbt != null && (paired == null || pairedNbt != null)) {
                ReadOnlyContainerScreen.open(mc, primary, paired, primaryNbt, pairedNbt);
                return;
            }
            pendingPrimaryPos = primary;
            pendingPairedPos = paired;
            pendingSinceMs = System.currentTimeMillis();
            return;
        }

        openCachedOrWarn(mc, primary, paired);
    }

    public static void tick(Minecraft mc) {
        if (!dev.momohub.camera.camera.CameraState.isActive() || mc.player == null || mc.level == null) {
            clear();
            ReadOnlyContainerScreen.clearState();
            return;
        }
        if (channelOwned && !metadataRequested && ClientPlayNetworking.canSend(ServuxPayload.TYPE)) {
            metadataRequested = true;
            ClientPlayNetworking.send(ServuxPayload.metadataRequest());
        } else if (!channelOwned && !metadataRequested) {
            MiniHudChannel bridge = getMiniHudChannel();
            if (bridge != null && ClientPlayNetworking.canSend(bridge.id)) {
                metadataRequested = bridge.requestMetadata();
            }
        }
        if (ReadOnlyContainerScreen.isOpen(mc)) {
            tickLiveContainer(mc);
        }
        if (pendingPrimaryPos == null) {
            return;
        }
        if (!channelOwned && getMiniHudChannel() == null) {
            IDataSyncer syncer = findExternalSyncer();
            if (syncer != null) {
                pollExternal(syncer, pendingPrimaryPos);
                if (pendingPairedPos != null) {
                    pollExternal(syncer, pendingPairedPos);
                }
                if (tryOpenPending(mc)) {
                    return;
                }
            }
        }
        if (System.currentTimeMillis() - pendingSinceMs > REQUEST_TIMEOUT_MS) {
            BlockPos primary = pendingPrimaryPos;
            BlockPos paired = pendingPairedPos;
            pendingPrimaryPos = null;
            pendingPairedPos = null;
            openCachedOrWarn(mc, primary, paired);
        }
    }

    private static void tickLiveContainer(Minecraft mc) {
        BlockPos primary = ReadOnlyContainerScreen.getActivePrimaryPos();
        if (primary == null) {
            return;
        }
        BlockPos paired = ReadOnlyContainerScreen.getActivePairedPos();

        if (channelOwned && ClientPlayNetworking.canSend(ServuxPayload.TYPE)) {
            ClientPlayNetworking.send(ServuxPayload.blockEntityRequest(primary));
            if (paired != null) {
                ClientPlayNetworking.send(ServuxPayload.blockEntityRequest(paired));
            }
            return;
        }

        MiniHudChannel bridge = getMiniHudChannel();
        if (bridge != null && ClientPlayNetworking.canSend(bridge.id)) {
            bridge.requestBlock(primary);
            if (paired != null) {
                bridge.requestBlock(paired);
            }
            return;
        }

        IDataSyncer syncer = findExternalSyncer();
        if (syncer == null) {
            return;
        }
        if (syncer.hasSingleplayerServer()) {
            syncer.getCache().removeFromCache(primary);
            CompoundTag primaryNbt = requestExternal(syncer, null, primary);
            CompoundTag pairedNbt = null;
            if (paired != null) {
                syncer.getCache().removeFromCache(paired);
                pairedNbt = requestExternal(syncer, null, paired);
            }
            if (primaryNbt != null && (paired == null || pairedNbt != null)) {
                ReadOnlyContainerScreen.refresh(mc, primary, primaryNbt, pairedNbt);
            }
            return;
        }

        CompoundTag primaryNbt = syncer.getFromBlockEntityCacheNbt(primary);
        if (primaryNbt != null) {
            CACHE.put(primary, primaryNbt);
        }
        CompoundTag pairedNbt = null;
        if (paired != null) {
            pairedNbt = syncer.getFromBlockEntityCacheNbt(paired);
            if (pairedNbt != null) {
                CACHE.put(paired, pairedNbt);
            }
        }
        if (primaryNbt != null && (paired == null || pairedNbt != null)) {
            ReadOnlyContainerScreen.refresh(mc, primary, primaryNbt, pairedNbt);
        }
        if (syncer.isEnabled() || syncer.isBackupEnabled()) {
            if (!syncer.getRequestTracker().hasScheduledBlockEntity(primary)) {
                syncer.getRequestTracker().schedulePendingBlockEntity(primary);
            }
            if (paired != null && !syncer.getRequestTracker().hasScheduledBlockEntity(paired)) {
                syncer.getRequestTracker().schedulePendingBlockEntity(paired);
            }
        }
    }

    public static void observeMiniHudPacket(Identifier channel, IClientPayloadData packet) {
        if (!CHANNEL_ID.equals(channel) || packet == null) {
            return;
        }
        MiniHudChannel bridge = getMiniHudChannel();
        if (bridge == null) {
            return;
        }
        try {
            if (packet.getPacketType() == PACKET_S2C_METADATA) {
                CompoundData data = bridge.data(packet);
                SoulOutPlus.LOGGER.debug("Observed Servux entity_data metadata via MiniHUD: {}", data);
            } else if (packet.getPacketType() == PACKET_S2C_BLOCK_NBT_RESPONSE_SIMPLE) {
                BlockPos pos = bridge.blockPosition(packet);
                CompoundData data = bridge.data(packet);
                if (pos != null && data != null) {
                    CompoundTag nbt = DataConverterNbt.toVanillaCompound(data);
                    if (nbt != null) {
                        Minecraft mc = Minecraft.getInstance();
                        mc.execute(() -> acceptBlockNbtResponse(mc, pos.immutable(), nbt));
                    }
                }
            }
        } catch (ReflectiveOperationException e) {
            SoulOutPlus.LOGGER.debug("Failed to read Servux packet via MiniHUD bridge", e);
        }
    }

    public static void clear() {
        CACHE.clear();
        pendingPrimaryPos = null;
        pendingPairedPos = null;
        metadataRequested = false;
    }

    private static @Nullable MiniHudChannel getMiniHudChannel() {
        if (!FabricLoader.getInstance().isModLoaded("minihud")) {
            return null;
        }
        if (!miniHudLookedUp) {
            miniHud = MiniHudChannel.connect();
            miniHudLookedUp = true;
        }
        return miniHud;
    }

    private static @Nullable CompoundTag requestExternal(IDataSyncer syncer, @Nullable Minecraft mc, BlockPos pos) {
        Pair<BlockEntity, CompoundTag> pair = syncer.requestBlockEntityNbt(mc != null ? mc.level : null, pos);
        if (pair != null && pair.getRight() != null) {
            CACHE.put(pos, pair.getRight());
            return pair.getRight();
        }
        return null;
    }

    private static void pollExternal(IDataSyncer syncer, BlockPos pos) {
        if (CACHE.containsKey(pos)) {
            return;
        }
        CompoundTag nbt = syncer.getFromBlockEntityCacheNbt(pos);
        if (nbt != null) {
            CACHE.put(pos, nbt);
        }
    }

    private static boolean tryOpenPending(Minecraft mc) {
        if (pendingPrimaryPos == null) {
            return false;
        }
        CompoundTag primaryNbt = CACHE.get(pendingPrimaryPos);
        if (primaryNbt == null) {
            return false;
        }
        CompoundTag pairedNbt = null;
        if (pendingPairedPos != null) {
            pairedNbt = CACHE.get(pendingPairedPos);
            if (pairedNbt == null) {
                return false;
            }
        }
        BlockPos primary = pendingPrimaryPos;
        BlockPos paired = pendingPairedPos;
        pendingPrimaryPos = null;
        pendingPairedPos = null;
        ReadOnlyContainerScreen.open(mc, primary, paired, primaryNbt, pairedNbt);
        return true;
    }

    private static IDataSyncer findExternalSyncer() {
        IDataSyncer miniHudSyncer = getSyncer("minihud", "fi.dy.masa.minihud.data.EntitiesDataManager");
        if (miniHudSyncer != null && miniHudSyncer.isEnabled()) {
            return miniHudSyncer;
        }
        IDataSyncer litematica = getSyncer("litematica", "fi.dy.masa.litematica.data.EntityDataManager");
        if (litematica != null && litematica.isEnabled()) {
            return litematica;
        }
        return miniHudSyncer != null ? miniHudSyncer : litematica;
    }

    private static IDataSyncer getSyncer(String modId, String className) {
        if (!FabricLoader.getInstance().isModLoaded(modId)) {
            return null;
        }
        try {
            Object instance = Class.forName(className).getMethod("getInstance").invoke(null);
            if (instance instanceof IDataSyncer syncer) {
                return syncer;
            }
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
        return null;
    }

    private static void openCachedOrWarn(Minecraft mc, BlockPos primary, @Nullable BlockPos paired) {
        CompoundTag primaryNbt = CACHE.get(primary);
        CompoundTag pairedNbt = paired != null ? CACHE.get(paired) : null;
        if (primaryNbt != null && (paired == null || pairedNbt != null)) {
            ReadOnlyContainerScreen.open(mc, primary, paired, primaryNbt, pairedNbt);
        } else if (mc.player != null) {
            SoulOutPlus.LOGGER.warn("Servux unavailable for {}: channelOwned={}, canSend={}, miniHud={}",
                    primary, channelOwned,
                    channelOwned && ClientPlayNetworking.canSend(ServuxPayload.TYPE),
                    getMiniHudChannel() != null);
            mc.player.sendOverlayMessage(Component.translatable("momohub_camera.message.servux_unavailable"));
        }
    }

    private static void handlePayload(Minecraft mc, ServuxPayload payload) {
        if (payload.packetType == PACKET_S2C_METADATA) {
            SoulOutPlus.LOGGER.info("Received Servux entity_data metadata: {}", payload.nbt);
            return;
        }
        if (payload.packetType == PACKET_S2C_BLOCK_NBT_RESPONSE_SIMPLE && payload.pos != null && payload.nbt != null) {
            acceptBlockNbtResponse(mc, payload.pos.immutable(), payload.nbt);
        }
    }

    private static void acceptBlockNbtResponse(Minecraft mc, BlockPos responsePos, CompoundTag nbt) {
        CACHE.put(responsePos, nbt);
        if (!tryOpenPending(mc) && ReadOnlyContainerScreen.isOpen(mc)) {
            BlockPos activePrimary = ReadOnlyContainerScreen.getActivePrimaryPos();
            BlockPos activePaired = ReadOnlyContainerScreen.getActivePairedPos();
            if (responsePos.equals(activePrimary) || responsePos.equals(activePaired)) {
                CompoundTag primaryNbt = CACHE.get(activePrimary);
                CompoundTag pairedNbt = activePaired != null ? CACHE.get(activePaired) : null;
                ReadOnlyContainerScreen.refresh(mc, activePrimary, primaryNbt, pairedNbt);
            }
        }
    }

    public static final class ServuxPayload implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<ServuxPayload> TYPE = new CustomPacketPayload.Type<>(CHANNEL_ID);
        public static final StreamCodec<RegistryFriendlyByteBuf, ServuxPayload> CODEC =
                StreamCodec.ofMember(ServuxPayload::write, ServuxPayload::read);

        final int packetType;
        final BlockPos pos;
        final CompoundTag nbt;

        private ServuxPayload(int packetType, BlockPos pos, CompoundTag nbt) {
            this.packetType = packetType;
            this.pos = pos;
            this.nbt = nbt;
        }

        public static ServuxPayload metadataRequest() {
            CompoundTag metadata = new CompoundTag();
            metadata.putInt("version", PROTOCOL_VERSION);
            return new ServuxPayload(PACKET_C2S_METADATA_REQUEST, null, metadata);
        }

        public static ServuxPayload blockEntityRequest(BlockPos pos) {
            return new ServuxPayload(PACKET_C2S_BLOCK_ENTITY_REQUEST, pos, null);
        }

        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(this.packetType);
            switch (this.packetType) {
                case PACKET_C2S_METADATA_REQUEST -> buf.writeNbt(this.nbt != null ? this.nbt : new CompoundTag());
                case PACKET_C2S_BLOCK_ENTITY_REQUEST -> buf.writeBlockPos(this.pos);
                default -> {
                }
            }
        }

        private static ServuxPayload read(RegistryFriendlyByteBuf buf) {
            int type = buf.readVarInt();
            switch (type) {
                case PACKET_S2C_METADATA -> {
                    CompoundTag tag = readMetadata(buf);
                    return new ServuxPayload(type, null, tag);
                }
                case PACKET_S2C_BLOCK_NBT_RESPONSE_SIMPLE -> {
                    BlockPos pos = buf.readBlockPos();
                    CompoundTag tag = readBlockNbt(buf);
                    return new ServuxPayload(type, pos, tag);
                }
                default -> {
                    skipRemaining(buf);
                    return new ServuxPayload(type, null, null);
                }
            }
        }

        private static @Nullable CompoundTag readMetadata(FriendlyByteBuf buf) {
            if (buf.readableBytes() > MAX_METADATA_BYTES) {
                skipRemaining(buf);
                return null;
            }
            int start = buf.readerIndex();
            try {
                return buf.readNbt();
            } catch (RuntimeException ignored) {
                buf.readerIndex(start);
                CompoundTag legacy = readLegacyData(buf);
                skipRemaining(buf);
                return legacy;
            }
        }

        private static @Nullable CompoundTag readBlockNbt(FriendlyByteBuf buf) {
            int start = buf.readerIndex();
            try {
                if (buf.readableBytes() >= 4) {
                    int size = buf.readInt();
                    if (size > 0 && size <= MAX_WIRE_BYTES && size == buf.readableBytes()) {
                        byte[] data = new byte[size];
                        buf.readBytes(data);
                        return decodeNbtStream(data);
                    }
                }
            } catch (RuntimeException ignored) {
            }

            buf.readerIndex(start);
            try {
                return buf.readNbt();
            } catch (RuntimeException ignored) {
            }

            buf.readerIndex(start);
            CompoundTag legacy = readLegacyData(buf);
            skipRemaining(buf);
            return legacy;
        }

        private static @Nullable CompoundTag decodeNbtStream(byte[] data) {
            try (ByteArrayInputStream bytes = new ByteArrayInputStream(data);
                 InputStream decompressed = decompress(bytes, data);
                 DataInputStream input = new DataInputStream(decompressed)) {
                BaseData parsed = DataFileUtils.readFromNbtStream(input, MAX_NBT_BYTES);
                if (parsed instanceof CompoundData compoundData) {
                    return DataConverterNbt.toVanillaCompound(compoundData);
                }
            } catch (IOException | RuntimeException e) {
                SoulOutPlus.LOGGER.debug("Discarding invalid Servux block NBT response", e);
            }
            return null;
        }

        private static InputStream decompress(ByteArrayInputStream bytes, byte[] data) throws IOException {
            if (data.length > 1 && data[0] == 0x1f && (data[1] & 0xff) == 0x8b) {
                return new GZIPInputStream(bytes);
            }
            return bytes;
        }

        private static @Nullable CompoundTag readLegacyData(ByteBuf buf) {
            try {
                Optional<BaseData> data = DataByteBufUtils.fromByteBuf(buf);
                return data.filter(d -> d instanceof CompoundData)
                        .map(d -> DataConverterNbt.toVanillaCompound((CompoundData) d))
                        .orElse(null);
            } catch (RuntimeException ignored) {
                return null;
            }
        }

        private static void skipRemaining(ByteBuf buf) {
            int readable = buf.readableBytes();
            if (readable > 0) {
                buf.skipBytes(readable);
            }
        }

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private record MiniHudChannel(
            CustomPacketPayload.Type<CustomPacketPayload> id,
            Constructor<?> payload,
            Method metadataRequest,
            Method blockRequest,
            Method unwrap,
            Method pos,
            Method compound
    ) {
        @SuppressWarnings("unchecked")
        static @Nullable MiniHudChannel connect() {
            try {
                Class<?> packet = Class.forName("fi.dy.masa.minihud.network.ServuxEntitiesPacket");
                Class<?> payload = Class.forName(packet.getName() + "$Payload");
                CustomPacketPayload.Type<CustomPacketPayload> id =
                        (CustomPacketPayload.Type<CustomPacketPayload>) payload.getField("ID").get(null);
                return new MiniHudChannel(
                        id,
                        payload.getConstructor(packet),
                        packet.getMethod("MetadataRequest", CompoundData.class),
                        packet.getMethod("BlockEntityRequest", BlockPos.class),
                        payload.getMethod("data"),
                        packet.getMethod("getPos"),
                        packet.getMethod("getCompound")
                );
            } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
                SoulOutPlus.LOGGER.warn("Could not attach to MiniHUD Servux packet codec", e);
                return null;
            }
        }

        boolean requestMetadata() {
            CompoundData metadata = new CompoundData();
            metadata.putInt("version", PROTOCOL_VERSION);
            return send(this.metadataRequest, metadata);
        }

        void requestBlock(BlockPos pos) {
            send(this.blockRequest, pos);
        }

        private boolean send(Method factory, Object argument) {
            try {
                ClientPlayNetworking.send((CustomPacketPayload) this.payload.newInstance(factory.invoke(null, argument)));
                return true;
            } catch (ReflectiveOperationException e) {
                SoulOutPlus.LOGGER.debug("Could not send through MiniHUD Servux codec", e);
                return false;
            }
        }

        BlockPos blockPosition(IClientPayloadData packet) throws ReflectiveOperationException {
            return (BlockPos) this.pos.invoke(packet);
        }

        CompoundData data(IClientPayloadData packet) throws ReflectiveOperationException {
            return (CompoundData) this.compound.invoke(packet);
        }
    }
}
