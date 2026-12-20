package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Public appearance only. An empty name removes a disbanded team. */
public record TeamBadge(UUID id, String name, String design, int tier)
        implements CustomPacketPayload {
    public static final Type<TeamBadge> ID = new Type<>(AchieveToDoMod.getIdentifier("team_badge"));
    public static final StreamCodec<FriendlyByteBuf, TeamBadge> CODEC =
            StreamCodec.ofMember(
                    TeamBadge::write,
                    b -> new TeamBadge(b.readUUID(), b.readUtf(32), b.readUtf(15), b.readVarInt()));

    private void write(FriendlyByteBuf b) {
        b.writeUUID(id);
        b.writeUtf(name, 32);
        b.writeUtf(design, 15);
        b.writeVarInt(tier);
    }

    @Override
    public Type<TeamBadge> type() {
        return ID;
    }
}
