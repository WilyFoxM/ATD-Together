package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record WrathCue(BlockPos post, int rotation, BlockPos impact, int target)
        implements CustomPacketPayload {
    public static final int REPAIR = 40, DURATION = 120;
    public static final Type<WrathCue> ID = new Type<>(AchieveToDoMod.getIdentifier("wrath_cue"));
    public static final StreamCodec<FriendlyByteBuf, WrathCue> CODEC =
            StreamCodec.ofMember(WrathCue::write, WrathCue::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(post);
        buf.writeByte(rotation);
        buf.writeBlockPos(impact);
        buf.writeVarInt(target);
    }

    private static WrathCue read(FriendlyByteBuf buf) {
        return new WrathCue(
                buf.readBlockPos(), buf.readByte(), buf.readBlockPos(), buf.readVarInt());
    }

    public Type<WrathCue> type() {
        return ID;
    }
}
