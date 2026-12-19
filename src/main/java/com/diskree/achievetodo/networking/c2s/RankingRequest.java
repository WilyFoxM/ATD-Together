package com.diskree.achievetodo.networking.c2s;

import com.diskree.achievetodo.AchieveToDoMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record RankingRequest(int screen, int revision) implements CustomPacketPayload {
    public static final Type<RankingRequest> ID =
            new Type<>(AchieveToDoMod.getIdentifier("ranking_request"));
    public static final StreamCodec<FriendlyByteBuf, RankingRequest> CODEC =
            StreamCodec.ofMember(
                    RankingRequest::write, b -> new RankingRequest(b.readVarInt(), b.readVarInt()));

    private void write(FriendlyByteBuf b) {
        b.writeVarInt(screen);
        b.writeVarInt(revision);
    }

    @Override
    public Type<RankingRequest> type() {
        return ID;
    }
}
