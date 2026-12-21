package dev.momohub.store.runtime;

import java.io.*;
import dev.momohub.network.ServuxNbt;
import java.util.zip.GZIPOutputStream;
import net.minecraft.nbt.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StoreWireTest {
    @Test void namedAndNetworkRootsWithOrWithoutGzip() throws Exception {
        CompoundTag barrel=new CompoundTag();
        barrel.putString("id","minecraft:barrel");
        barrel.putInt("x",-23728);
        ListTag items=new ListTag();
        CompoundTag item=new CompoundTag();
        item.putString("id","minecraft:diamond");
        item.putInt("count",42);
        items.add(item);
        barrel.put("Items",items);
        for(boolean gzip:new boolean[]{false,true}) for(boolean named:new boolean[]{false,true}) {
            var bytes=new ByteArrayOutputStream();
            try(var out=new DataOutputStream(gzip?new GZIPOutputStream(bytes):bytes)) {
                if(named) NbtIo.write(barrel,out);
                else NbtIo.writeAnyTag(barrel,out);
            }
            assertEquals(barrel,ServuxNbt.decode(bytes.toByteArray()));
        }
    }
    @Test void malformedRootRejected() {
        assertThrows(IOException.class,()->ServuxNbt.decode(new byte[]{2,0,1}));
        assertThrows(IOException.class,()->ServuxNbt.decode(new byte[]{10,0,4,1}));
        assertThrows(IOException.class,()->ServuxNbt.decode(new byte[ServuxNbt.MAX_WIRE_BYTES+1]));
    }
}
