package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record GustCue(BlockPos impact) implements CustomPacketPayload {
    public static final int DURATION = 44;
    public static final Type<GustCue> ID = new Type<>(AchieveToDoMod.getIdentifier("gust_cue"));
    public static final StreamCodec<FriendlyByteBuf, GustCue> CODEC =
            StreamCodec.composite(BlockPos.STREAM_CODEC, GustCue::impact, GustCue::new);

    @Override
    public Type<GustCue> type() {
        return ID;
    }
}
