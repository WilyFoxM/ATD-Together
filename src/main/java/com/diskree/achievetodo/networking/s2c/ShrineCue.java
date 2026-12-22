package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ShrineCue(BlockPos pos, boolean wrath) implements CustomPacketPayload {
    public static final int RITUAL = 240, WRATH = 100, REPAIR = 71;
    public static final Type<ShrineCue> ID = new Type<>(AchieveToDoMod.getIdentifier("shrine_cue"));
    public static final StreamCodec<FriendlyByteBuf, ShrineCue> CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC,
                    ShrineCue::pos,
                    ByteBufCodecs.BOOL,
                    ShrineCue::wrath,
                    ShrineCue::new);

    public Type<ShrineCue> type() {
        return ID;
    }

    public int duration() {
        return wrath ? WRATH : RITUAL;
    }
}
