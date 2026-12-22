package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Ages in ticks. Send on entering range and on transitions, never per frame. */
public record AngelCue(BlockPos altar, int rotation, int age, int wrath, int ritual, boolean first)
        implements CustomPacketPayload {
    public static final int SLEEP = -1, REMOVE = -2, BREAK = 6000, RADIUS = 192;
    public static final Type<AngelCue> ID = new Type<>(AchieveToDoMod.getIdentifier("angel_cue"));
    public static final StreamCodec<FriendlyByteBuf, AngelCue> CODEC =
            StreamCodec.ofMember(AngelCue::write, AngelCue::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(altar);
        buf.writeByte(rotation);
        buf.writeInt(age);
        buf.writeInt(wrath);
        buf.writeInt(ritual);
        buf.writeBoolean(first);
    }

    private static AngelCue read(FriendlyByteBuf buf) {
        return new AngelCue(
                buf.readBlockPos(),
                buf.readUnsignedByte(),
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readBoolean());
    }

    public Type<AngelCue> type() {
        return ID;
    }
}
