package me.zer0m1nd.thaumacont.base.migration;

import java.io.*;
import net.minecraft.nbt.*;

/** Preserve the storage envelope while changing identifiers inside the root compound. */
record WorldNbt(byte[] rootName, CompoundTag value, byte[] trailing) {
    static WorldNbt read(DataInputStream in) throws IOException {
        if (in.readUnsignedByte() != Tag.TAG_COMPOUND) throw new IOException("Expected a compound NBT root");
        byte[] name = new byte[in.readUnsignedShort()];
        in.readFully(name);
        CompoundTag value = CompoundTag.TYPE.load(in, 0, NbtAccounter.UNLIMITED);
        return new WorldNbt(name, value, in.readAllBytes());
    }

    void write(Tag updated, DataOutputStream out) throws IOException {
        out.writeByte(Tag.TAG_COMPOUND);
        out.writeShort(rootName.length);
        out.write(rootName);
        updated.write(out);
        out.write(trailing);
    }
}
