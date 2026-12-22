package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record StarFlight(BlockPos post, int rotation, int sector) implements CustomPacketPayload {
    public static final Type<StarFlight> ID =
            new Type<>(AchieveToDoMod.getIdentifier("star_flight"));
    public static final StreamCodec<FriendlyByteBuf, StarFlight> CODEC =
            StreamCodec.ofMember(StarFlight::write, StarFlight::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(post);
        buf.writeVarInt(rotation);
        buf.writeVarInt(sector);
    }

    private static StarFlight read(FriendlyByteBuf buf) {
        return new StarFlight(buf.readBlockPos(), buf.readVarInt(), buf.readVarInt());
    }

    public Type<StarFlight> type() {
        return ID;
    }
}
