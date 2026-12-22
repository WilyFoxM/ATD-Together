package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record GriffinCue(BlockPos post, int rotation, int age) implements CustomPacketPayload {
    public static final int REMOVE = -1,
            PREVIEW = -2,
            OFFERING = -3,
            STAR = -4,
            DURATION = 240,
            RADIUS = 144;
    public static final Type<GriffinCue> ID =
            new Type<>(AchieveToDoMod.getIdentifier("griffin_cue"));
    public static final StreamCodec<FriendlyByteBuf, GriffinCue> CODEC =
            StreamCodec.ofMember(GriffinCue::write, GriffinCue::read);

    private void write(FriendlyByteBuf out) {
        out.writeBlockPos(post);
        out.writeByte(rotation);
        out.writeInt(age);
    }

    private static GriffinCue read(FriendlyByteBuf in) {
        return new GriffinCue(in.readBlockPos(), in.readUnsignedByte(), in.readInt());
    }

    public Type<GriffinCue> type() {
        return ID;
    }
}
