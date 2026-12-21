package dev.momohub.store.runtime;

import dev.momohub.network.ServuxNbt;
import java.io.IOException;
import java.util.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Servux v2. Don't register a second codec on channels owned by another mod. */
public final class StoreServux {
    private static final Identifier LITE=Identifier.fromNamespaceAndPath("servux","litematics");
    private static final Identifier ENTITY=Identifier.fromNamespaceAndPath("servux","entity_data");
    private static final Map<Identifier,CustomPacketPayload.Type<Wire>> owned=new HashMap<>();
    private static volatile Identifier active;
    private static volatile long session;
    private static String bridge;
    private static boolean oldLite;
    private static final Deque<Identifier> candidates=new ArrayDeque<>();

    static void init() {
        var loader=FabricLoader.getInstance();
        if(!loader.isModLoaded("litematica")) register(LITE);
        else try {
            oldLite=Class.forName("fi.dy.masa.litematica.network.ServuxLitematicaPacket",false,
                StoreServux.class.getClassLoader()).getField("PROTOCOL_VERSION").getInt(null)<2;
        } catch(ReflectiveOperationException | LinkageError ignored) { oldLite=true; }
        if(!loader.isModLoaded("momohub_camera") && !loader.isModLoaded("minihud")) register(ENTITY);
    }
    private static void register(Identifier id) {
        var type=new CustomPacketPayload.Type<Wire>(id);
        StreamCodec<RegistryFriendlyByteBuf,Wire> codec=StreamCodec.ofMember(Wire::write,b->Wire.read(type,b));
        try {
            PayloadTypeRegistry.serverboundPlay().register(type,codec);
            PayloadTypeRegistry.clientboundPlay().register(type,codec);
            if(ClientPlayNetworking.registerGlobalReceiver(type,(packet,context)->{
                if(id.equals(active)) StoreClient.reply(packet.kind,packet.pos,packet.tag);
            })) owned.put(id,type);
        } catch(IllegalArgumentException ignored) { /* another client owns this channel */ }
    }

    static void stop() { active=null; session++; }
    static boolean start() {
        candidates.clear();
        candidates.addAll(oldLite?List.of(ENTITY,LITE):List.of(LITE,ENTITY));
        return nextChannel();
    }
    static boolean nextChannel() {
        stop();
        while(!candidates.isEmpty()) {
            var id=candidates.remove();
            if(!ClientPlayNetworking.canSend(id)) continue;
            bridge=owned.containsKey(id)?null:id.equals(LITE)?"fi.dy.masa.litematica.network.ServuxLitematicaPacket":
                FabricLoader.getInstance().isModLoaded("minihud")?"fi.dy.masa.minihud.network.ServuxEntitiesPacket":
                    "dev.momohub.camera.network.ServuxBlockEntityClient$ServuxPayload";
            active=id;
            if(request(null)) return true;
            stop();
        }
        return false;
    }

    static boolean request(BlockPos pos) {
        try {
            CompoundTag version=new CompoundTag();
            version.putInt("version",oldLite && LITE.equals(active)?1:2);
            CustomPacketPayload payload;
            if(bridge==null) payload=new Wire(owned.get(active),pos==null?2:3,pos,version);
            else {
                Class<?> owner=Class.forName(bridge);
                if(bridge.startsWith("dev.")) {
                    payload=(CustomPacketPayload)(pos==null?owner.getMethod("metadataRequest").invoke(null):
                        owner.getMethod("blockEntityRequest",BlockPos.class).invoke(null,pos));
                } else {
                    Object packet;
                    if(pos!=null) packet=owner.getMethod("BlockEntityRequest",BlockPos.class).invoke(null,pos);
                    else {
                        try { packet=owner.getMethod("MetadataRequest",CompoundTag.class).invoke(null,version); }
                        catch(NoSuchMethodException e) {
                            Class<?> compound=Class.forName("fi.dy.masa.malilib.util.data.tag.CompoundData");
                            Object data=compound.getConstructor().newInstance();
                            compound.getMethod("putInt",String.class,int.class).invoke(data,"version",2);
                            packet=owner.getMethod("MetadataRequest",compound).invoke(null,data);
                        }
                    }
                    payload=(CustomPacketPayload)Class.forName(bridge+"$Payload").getConstructor(owner).newInstance(packet);
                }
            }
            ClientPlayNetworking.send(payload);
            return true;
        } catch(ReflectiveOperationException | LinkageError | RuntimeException e) { return false; }
    }

    // Snapshot the shared payload before its owner can clear it. Never consume or alter their packet.
    public static void shared(CustomPacketPayload payload) {
        long token=session;
        Identifier id=active;
        if(id==null || payload instanceof Wire || !id.equals(payload.type().id())) return;
        try {
            Class<?> type=payload.getClass();
            int kind;
            BlockPos pos;
            Object data;
            if(type.getName().equals("dev.momohub.camera.network.ServuxBlockEntityClient$ServuxPayload")) {
                var k=type.getDeclaredField("packetType");
                var p=type.getDeclaredField("pos");
                var n=type.getDeclaredField("nbt");
                k.setAccessible(true); p.setAccessible(true); n.setAccessible(true);
                kind=k.getInt(payload); pos=(BlockPos)p.get(payload); data=n.get(payload);
            } else {
                Object packet=type.getMethod("data").invoke(payload);
                var owner=packet.getClass();
                kind=(int)owner.getMethod("getPacketType").invoke(packet);
                if(kind!=1 && kind!=5) return;
                pos=(BlockPos)owner.getMethod("getPos").invoke(packet);
                data=owner.getMethod("getCompound").invoke(packet);
                if(data!=null && !(data instanceof CompoundTag)) {
                    Class<?> converter=Class.forName("fi.dy.masa.malilib.util.data.tag.converter.DataConverterNbt");
                    data=converter.getMethod("toVanillaCompound",data.getClass()).invoke(null,data);
                }
            }
            CompoundTag tag=data instanceof CompoundTag c?c.copy():null;
            Minecraft.getInstance().execute(()->{
                if(session==token && id.equals(active)) StoreClient.reply(kind,pos,tag);
            });
        } catch(ReflectiveOperationException | LinkageError | RuntimeException ignored) { /* timeout falls back to opening */ }
    }

    record Wire(CustomPacketPayload.Type<Wire> type,int kind,BlockPos pos,CompoundTag tag) implements CustomPacketPayload {
        void write(RegistryFriendlyByteBuf b) {
            b.writeVarInt(kind);
            if(kind==1 || kind==2) b.writeNbt(tag);
            else if(kind==3) b.writeBlockPos(pos);
            else if(kind==5) {
                b.writeBlockPos(pos);
                int start=b.writerIndex();
                b.writeInt(0);
                b.writeNbt(tag);
                b.setInt(start,b.writerIndex()-start-4);
            }
        }
        static Wire read(CustomPacketPayload.Type<Wire> type,RegistryFriendlyByteBuf b) {
            try {
                int k=b.readVarInt();
                if(k==3) return new Wire(type,k,b.readBlockPos(),null);
                if(k==2) return new Wire(type,k,null,b.readNbt());
                if(k!=5) return new Wire(type,k,null,null);
                BlockPos p=b.readBlockPos();
                if(b.readableBytes()>=4 && b.getInt(b.readerIndex())==b.readableBytes()-4) b.readInt();
                if(b.readableBytes()>ServuxNbt.MAX_WIRE_BYTES) return new Wire(type,0,null,null);
                byte[] raw=new byte[b.readableBytes()];
                b.readBytes(raw);
                return new Wire(type,5,p,ServuxNbt.decode(raw));
            } catch(IOException | RuntimeException invalid) { return new Wire(type,0,null,null); }
            finally { b.skipBytes(b.readableBytes()); }
        }
    }
}
