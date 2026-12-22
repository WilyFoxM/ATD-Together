package com.diskree.achievetodo.networking.c2s;

import com.diskree.achievetodo.AchieveToDoMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record TeamRequest(int sequence, Action action, String teamId, String value)
        implements CustomPacketPayload {
    public enum Action {
        VIEW,
        PLAYERS,
        CREATE,
        INVITE,
        ACCEPT,
        DECLINE,
        RENAME,
        TRANSFER,
        KICK,
        LEAVE,
        CREST,
        REVIVE,
        BLESS,
        ANGEL_PREVIEW
    }

    public static final Type<TeamRequest> ID =
            new Type<>(AchieveToDoMod.getIdentifier("team_request"));
    public static final StreamCodec<FriendlyByteBuf, TeamRequest> CODEC =
            StreamCodec.ofMember(
                    TeamRequest::write,
                    b ->
                            new TeamRequest(
                                    b.readVarInt(),
                                    b.readEnum(Action.class),
                                    b.readUtf(36),
                                    b.readUtf(80)));

    private void write(FriendlyByteBuf b) {
        b.writeVarInt(sequence);
        b.writeEnum(action);
        b.writeUtf(teamId, 36);
        b.writeUtf(value, 80);
    }

    @Override
    public Type<TeamRequest> type() {
        return ID;
    }
}
