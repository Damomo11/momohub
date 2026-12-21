package dev.momohub.network;

import java.io.*;
import java.util.zip.GZIPInputStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;

/** Servux sends both named file NBT and unnamed network NBT, with optional gzip. */
public final class ServuxNbt {
    private ServuxNbt() {}
    public static final int MAX_WIRE_BYTES=1<<20;
    private static final int MAX_NBT_BYTES=4<<20;

    public static CompoundTag decode(byte[] bytes) throws IOException {
        if(bytes.length>MAX_WIRE_BYTES) throw new IOException("Oversized Servux payload");
        var raw=new ByteArrayInputStream(bytes);
        boolean gzip=bytes.length>1 && bytes[0]==31 && bytes[1]==-117;
        try(var body=new PushbackInputStream(gzip?new GZIPInputStream(raw):raw);
            var input=new DataInputStream(body)) {
            if(input.readUnsignedByte()!=10) throw new IOException("Expected compound root");
            int first=input.readUnsignedByte();
            if(first==0) {
                // Empty network root or the high byte of a short root name.
                int length=input.read();
                if(length<0) return new CompoundTag();
                input.skipNBytes(length);
            } else body.unread(first);
            return CompoundTag.TYPE.load(input,NbtAccounter.create(MAX_NBT_BYTES));
        }
    }
}
