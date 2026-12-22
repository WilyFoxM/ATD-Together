package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** World bearing in radians. A silent compass never reveals destination coordinates. */
public record WindCue(BlockPos post, int rotation, float bearing, boolean awakening)
        implements CustomPacketPayload {
    public static final float NONE = 10;
    public static final int DURATION = 200;
    public static final Type<WindCue> ID = new Type<>(AchieveToDoMod.getIdentifier("wind_cue"));
    public static final StreamCodec<FriendlyByteBuf, WindCue> CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC,
                    WindCue::post,
                    ByteBufCodecs.VAR_INT,
                    WindCue::rotation,
                    ByteBufCodecs.FLOAT,
                    WindCue::bearing,
                    ByteBufCodecs.BOOL,
                    WindCue::awakening,
                    WindCue::new);

    public Type<WindCue> type() {
        return ID;
    }
}
