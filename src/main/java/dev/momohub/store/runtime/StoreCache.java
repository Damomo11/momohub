package dev.momohub.store.runtime;

import java.io.*;
import java.util.zip.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemContainerContents;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;

/** Serialized disk operations, so reconnecting cannot load an older snapshot over a pending save. */
final class StoreCache {
    private static final ExecutorService DISK=Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"MomoHub barrel cache");
        t.setDaemon(true);
        return t;
    });
    record Barrel(long warehouse,List<ItemStack> stacks,List<CompoundTag> unresolved) {}
    private final Path file;
    private final HolderLookup.Provider registries;
    final Map<BlockPos,Barrel> barrels=new HashMap<>();
    private final Map<Long,StoreIndex> indexes=new HashMap<>();
    StoreIndex index(long warehouse) { return indexes.computeIfAbsent(warehouse,w->new StoreIndex()); }
    final CompletableFuture<Map<BlockPos,Barrel>> loading;
    private boolean dirty;
    private volatile boolean failed;
    private final AtomicReference<Map<BlockPos,Barrel>> pending=new AtomicReference<>();
    private int unavailable;
    int unavailable() { return unavailable; }

    // Keep the previous inventory usable until both Servux and local reads finish.
    final class Scan {
        final StoreIndex index=new StoreIndex();
        private final Map<BlockPos,Barrel> read=new HashMap<>();
        private final Set<BlockPos> removed=new HashSet<>();
        private final long warehouse;

        Scan(long warehouse) {
            this.warehouse=warehouse;
        }

        void missing(BlockPos pos) {
            removed.add(pos);
        }

        void record(BlockPos pos,List<ItemStack> stacks) {
            var previous=read.put(pos,new Barrel(warehouse,stacks,List.of()));
            if(previous!=null) index.change(pos,previous.stacks(),0,-1);
            index.change(pos,stacks,0,1);
        }

        void commit() {
            // Drop the entire old index, including barrels outside the new radius.
            barrels.values().removeIf(barrel->{
                if(barrel.warehouse()!=warehouse) return false;
                unavailable-=barrel.unresolved().size();
                return true;
            });
            removed.forEach(StoreCache.this::remove);
            // A larger scan can also take over individual barrels from another warehouse.
            read.keySet().forEach(StoreCache.this::remove);
            barrels.putAll(read);
            indexes.put(warehouse,index);
            dirty=true;
        }
    }

    StoreCache(Path dir,String identity,HolderLookup.Provider registries) {
        file=dir.resolve(UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8))+".nbt");
        this.registries=registries;
        loading=CompletableFuture.supplyAsync(this::load,DISK);
    }

    static List<ItemStack> items(HolderLookup.Provider registries,CompoundTag data) {
        if(!(data.get("Items") instanceof ListTag items) || items.size()>27)
            throw new IllegalArgumentException("Invalid barrel inventory");
        var ops=registries.createSerializationContext(NbtOps.INSTANCE);
        var result=new ArrayList<ItemStack>();
        for(Tag tag:items) {
            var stack=ItemStack.CODEC.parse(ops,tag).getOrThrow();
            if(!stack.isEmpty()) result.add(stack);
        }
        return List.copyOf(result);
    }

    // Original gzip NBT layout: unnamed root compound, Barrels list, then TAG_End.
    // Limit each record independently, so a large warehouse never needs a full NBT tree in memory.
    private static final String CONTAINER="minecraft:container";
    private static final int MAX_BARRELS=500_000;
    private Map<BlockPos,Barrel> load() {
        Map<BlockPos,Barrel> data=new HashMap<>();
        if(Files.notExists(file)) return data;
        try(var fileIn=Files.newInputStream(file);
            var in=new DataInputStream(new BufferedInputStream(new GZIPInputStream(fileIn,65536)))) {
            if(in.readUnsignedByte()!=10 || !in.readUTF().isEmpty() || in.readUnsignedByte()!=9 ||
                !"Barrels".equals(in.readUTF())) throw new IOException("Invalid barrel cache header");
            int type=in.readUnsignedByte(), count=in.readInt();
            if(count<0 || count>MAX_BARRELS || (type!=10 && !(type==0 && count==0)))
                throw new IOException("Invalid barrel list");
            var containers=new HashMap<Tag,ItemContainerContents>();
            var ops=registries.createSerializationContext(NbtOps.INSTANCE);
            for(int i=0;i<count;i++) {
                var barrel=CompoundTag.TYPE.load(in,NbtAccounter.create(32L<<20));
                var pos=BlockPos.of(barrel.getLong("Pos").orElseThrow());
                long warehouse=barrel.getLong("Warehouse").orElseThrow();
                if(!(barrel.get("Items") instanceof ListTag list) || list.size()>27)
                    throw new IOException("Invalid barrel inventory at record "+i);
                var stacks=new ArrayList<ItemStack>(list.size());
                var unresolved=new ArrayList<CompoundTag>();
                for(Tag tag:list) {
                    // Decode identical container payloads once. All other components remain per stack.
                    var components=((CompoundTag)tag).getCompoundOrEmpty("components");
                    var payload=components.remove(CONTAINER);
                    try {
                        var stack=ItemStack.CODEC.parse(ops,tag).getOrThrow();
                        if(payload!=null) {
                            if(containers.size()>=2048) containers.clear();
                            stack.set(DataComponents.CONTAINER,containers.computeIfAbsent(payload,
                                t->ItemContainerContents.CODEC.parse(ops,t).getOrThrow()));
                        }
                        if(stack.isEmpty()) throw new IllegalStateException("Empty cache entry");
                        stacks.add(stack);
                    } catch(IllegalStateException missingRegistryEntry) {
                        // Preserve the complete slot, including server-only enchantments, for a later session.
                        if(payload!=null) components.put(CONTAINER,payload);
                        unresolved.add((CompoundTag)tag);
                        unavailable++;
                    }
                }
                if(data.put(pos,new Barrel(warehouse,List.copyOf(stacks),List.copyOf(unresolved)))!=null)
                    throw new IOException("Duplicate barrel at record "+i);
                index(warehouse).change(pos,stacks,unresolved.size(),1);
            }
            if(in.readUnsignedByte()!=0 || in.read()!=-1) throw new IOException("Invalid barrel cache trailer");
            if(unavailable>0) System.err.println("MomoHub preserved "+unavailable+" unavailable barrel slots in "+file);
        } catch(IOException | RuntimeException e) {
            System.err.println("MomoHub could not read barrel cache "+file+" after "+data.size()+" records");
            e.printStackTrace();
            indexes.clear();
            throw new CompletionException(e);
        }
        return data;
    }
    void update(BlockPos pos,long warehouse,List<ItemStack> stacks) {
        remove(pos);
        barrels.put(pos,new Barrel(warehouse,stacks,List.of()));
        index(warehouse).change(pos,stacks,0,1);
        dirty=true;
    }
    void remove(BlockPos pos) {
        var old=barrels.remove(pos);
        if(old!=null) {
            unavailable-=old.unresolved().size();
            index(old.warehouse()).change(pos,old.stacks(),old.unresolved().size(),-1);
            dirty=true;
        }
    }
    boolean hadError() {
        if(!failed) return false;
        failed=false;
        dirty=true;
        return true;
    }
    private void write(Path tmp,Map<BlockPos,Barrel> snapshot) throws IOException {
        if(snapshot.size()>MAX_BARRELS) throw new IOException("Too many barrels");
        try(var fileOut=Files.newOutputStream(tmp);
            var out=new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(fileOut,65536)))) {
            out.writeByte(10); out.writeUTF(""); out.writeByte(9); out.writeUTF("Barrels");
            out.writeByte(10); out.writeInt(snapshot.size());
            var ops=registries.createSerializationContext(NbtOps.INSTANCE);
            var containers=new HashMap<ItemContainerContents,Tag>();
            for(var e:snapshot.entrySet()) {
                CompoundTag tag=new CompoundTag();
                tag.putLong("Pos",e.getKey().asLong());
                tag.putLong("Warehouse",e.getValue().warehouse());
                ListTag items=new ListTag();
                for(var item:e.getValue().stacks()) {
                    var payload=item.get(DataComponents.CONTAINER);
                    if(payload==null || payload.equals(ItemContainerContents.EMPTY)) {
                        items.add(ItemStack.CODEC.encodeStart(ops,item).getOrThrow());
                        continue;
                    }
                    var shell=item.copy();
                    shell.remove(DataComponents.CONTAINER);
                    var encoded=(CompoundTag)ItemStack.CODEC.encodeStart(ops,shell).getOrThrow();
                    var components=encoded.getCompoundOrEmpty("components");
                    components.remove("!"+CONTAINER);
                    if(containers.size()>=2048) containers.clear();
                    components.put(CONTAINER,containers.computeIfAbsent(payload,
                        c->ItemContainerContents.CODEC.encodeStart(ops,c).getOrThrow()));
                    encoded.put("components",components);
                    items.add(encoded);
                }
                items.addAll(e.getValue().unresolved());
                tag.put("Items",items);
                tag.write(out);
            }
            out.writeByte(0);
        }
    }
    void save() {
        if(!dirty) return;
        dirty=false;
        // While a large file is being compressed, keep only the newest complete snapshot.
        if(pending.getAndSet(Map.copyOf(barrels))!=null) return;
        DISK.execute(()->{
            var snapshot=pending.getAndSet(null);
            try {
                Files.createDirectories(file.getParent());
                var tmp=file.resolveSibling(file.getFileName()+".tmp");
                write(tmp,snapshot);
                Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            } catch(IOException | RuntimeException ex) {
                failed=true;
                System.err.println("MomoHub could not save barrels: "+ex);
            }
        });
    }
    static void flush() {
        try { DISK.submit(()->{}).get(15,TimeUnit.SECONDS); }
        catch(InterruptedException e) { Thread.currentThread().interrupt(); }
        catch(ExecutionException | TimeoutException e) { System.err.println("MomoHub barrel flush: "+e); }
    }
}
