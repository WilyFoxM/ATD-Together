package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record StarGuide(int sector, int band, int seconds) implements CustomPacketPayload {
    public static final Type<StarGuide> ID = new Type<>(AchieveToDoMod.getIdentifier("star_guide"));
    public static final StreamCodec<FriendlyByteBuf, StarGuide> CODEC =
            StreamCodec.ofMember(StarGuide::write, StarGuide::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeVarInt(sector);
        buf.writeVarInt(band);
        buf.writeVarInt(seconds);
    }

    private static StarGuide read(FriendlyByteBuf buf) {
        return new StarGuide(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }

    public Type<StarGuide> type() {
        return ID;
    }
}
