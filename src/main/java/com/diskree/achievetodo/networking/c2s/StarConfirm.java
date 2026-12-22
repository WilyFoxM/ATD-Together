package com.diskree.achievetodo.networking.c2s;

import com.diskree.achievetodo.AchieveToDoMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record StarConfirm(long token) implements CustomPacketPayload {
    public static final Type<StarConfirm> ID =
            new Type<>(AchieveToDoMod.getIdentifier("star_confirm"));
    public static final StreamCodec<FriendlyByteBuf, StarConfirm> CODEC =
            StreamCodec.ofMember(StarConfirm::write, StarConfirm::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeLong(token);
    }

    private static StarConfirm read(FriendlyByteBuf buf) {
        return new StarConfirm(buf.readLong());
    }

    public Type<StarConfirm> type() {
        return ID;
    }
}
