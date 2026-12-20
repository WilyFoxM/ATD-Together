package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.together.Team;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Counts in the exact roster order of the preceding TeamView with the same sequence. */
public record ContributionView(int sequence, List<Integer> points, int former, int unknown)
        implements CustomPacketPayload {
    public static final Type<ContributionView> ID =
            new Type<>(AchieveToDoMod.getIdentifier("contributions"));
    public static final StreamCodec<FriendlyByteBuf, ContributionView> CODEC =
            StreamCodec.ofMember(ContributionView::write, ContributionView::read);

    public ContributionView {
        points = List.copyOf(points);
        if (points.size() > Team.MAX_MEMBERS
                || former < 0
                || unknown < 0
                || points.stream().anyMatch(n -> n < 0))
            throw new IllegalArgumentException("Invalid contributions");
    }

    private void write(FriendlyByteBuf b) {
        b.writeVarInt(sequence);
        b.writeVarInt(points.size());
        for (int count : points) b.writeVarInt(count);
        b.writeVarInt(former);
        b.writeVarInt(unknown);
    }

    private static ContributionView read(FriendlyByteBuf b) {
        int seq = b.readVarInt(), size = b.readVarInt();
        if (size < 0 || size > Team.MAX_MEMBERS)
            throw new IllegalArgumentException("Invalid roster size");
        var points = new ArrayList<Integer>(size);
        for (int i = 0; i < size; i++) points.add(b.readVarInt());
        return new ContributionView(seq, points, b.readVarInt(), b.readVarInt());
    }

    public int total() {
        int total = unknown + former;
        for (int n : points) total += n;
        return total;
    }

    public int percent(int slot) {
        int total = total();
        return total == 0 ? 0 : Math.round(100f * points.get(slot) / total);
    }

    @Override
    public Type<ContributionView> type() {
        return ID;
    }
}
