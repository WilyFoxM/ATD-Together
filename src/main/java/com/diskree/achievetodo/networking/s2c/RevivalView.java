package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.together.Team;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Matches the preceding TeamView. -1 means alive, 0 means eligible, positive values are seconds
 * left.
 */
public record RevivalView(int sequence, long start, int hearts, int mask, List<Integer> delays)
        implements CustomPacketPayload {
    // The low bits describe the twelve trophies. Keep the existing packet layout.
    public static final int REMOTE_RITUAL = 1 << 16;

    public boolean remoteRitual() {
        return (mask & REMOTE_RITUAL) != 0;
    }

    public static final Type<RevivalView> ID = new Type<>(AchieveToDoMod.getIdentifier("revival"));
    public static final StreamCodec<FriendlyByteBuf, RevivalView> CODEC =
            StreamCodec.ofMember(RevivalView::write, RevivalView::read);

    public RevivalView {
        delays = List.copyOf(delays);
        if (delays.size() > Team.MAX_MEMBERS || hearts < 0 || hearts > 15)
            throw new IllegalArgumentException("Invalid revival view");
    }

    private void write(FriendlyByteBuf b) {
        b.writeVarInt(sequence);
        b.writeLong(start);
        b.writeVarInt(hearts);
        b.writeVarInt(mask);
        b.writeVarInt(delays.size());
        for (int delay : delays) b.writeVarInt(delay + 1);
    }

    private static RevivalView read(FriendlyByteBuf b) {
        int seq = b.readVarInt();
        long start = b.readLong();
        int hearts = b.readVarInt(), mask = b.readVarInt(), count = b.readVarInt();
        if (count < 0 || count > Team.MAX_MEMBERS)
            throw new IllegalArgumentException("Invalid roster size");
        var delays = new ArrayList<Integer>(count);
        for (int i = 0; i < count; i++) delays.add(b.readVarInt() - 1);
        return new RevivalView(seq, start, hearts, mask, delays);
    }

    @Override
    public Type<RevivalView> type() {
        return ID;
    }
}
