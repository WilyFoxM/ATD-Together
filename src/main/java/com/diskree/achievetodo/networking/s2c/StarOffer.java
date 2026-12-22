package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record StarOffer(BlockPos post, int rotation, long token, boolean free)
        implements CustomPacketPayload {
    public static final Type<StarOffer> ID = new Type<>(AchieveToDoMod.getIdentifier("star_offer"));
    public static final StreamCodec<FriendlyByteBuf, StarOffer> CODEC =
            StreamCodec.ofMember(StarOffer::write, StarOffer::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(post);
        buf.writeVarInt(rotation);
        buf.writeLong(token);
        buf.writeBoolean(free);
    }

    private static StarOffer read(FriendlyByteBuf buf) {
        return new StarOffer(
                buf.readBlockPos(), buf.readVarInt(), buf.readLong(), buf.readBoolean());
    }

    public Type<StarOffer> type() {
        return ID;
    }
}
