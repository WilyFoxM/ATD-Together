package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.networking.s2c.TeamView.Person;
import com.diskree.achievetodo.together.Team;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record RankingView(
        int screen, int revision, long now, long start, long end, List<Entry> entries)
        implements CustomPacketPayload {
    public record Entry(UUID id, String name, int points, boolean solo, List<Person> members) {}

    public static final Type<RankingView> ID =
            new Type<>(AchieveToDoMod.getIdentifier("ranking_view"));
    public static final StreamCodec<FriendlyByteBuf, RankingView> CODEC =
            StreamCodec.ofMember(RankingView::write, RankingView::read);

    @Override
    public Type<RankingView> type() {
        return ID;
    }

    private void write(FriendlyByteBuf b) {
        b.writeVarInt(screen);
        b.writeVarInt(revision);
        b.writeLong(now);
        b.writeLong(start);
        b.writeLong(end);
        b.writeVarInt(entries.size());
        for (var e : entries) {
            b.writeUUID(e.id());
            b.writeUtf(e.name(), 64);
            b.writeVarInt(e.points());
            b.writeBoolean(e.solo());
            TeamView.writePeople(b, e.members());
        }
    }

    private static RankingView read(FriendlyByteBuf b) {
        int screen = b.readVarInt(), revision = b.readVarInt();
        long now = b.readLong(), start = b.readLong(), end = b.readLong();
        int n = b.readVarInt();
        if (n < 0 || n > 10000) throw new IllegalArgumentException("Invalid ranking size");
        var entries = new ArrayList<Entry>(n);
        for (int i = 0; i < n; i++) {
            entries.add(
                    new Entry(
                            b.readUUID(),
                            b.readUtf(64),
                            b.readVarInt(),
                            b.readBoolean(),
                            TeamView.people(b, Team.MAX_MEMBERS)));
        }
        return new RankingView(screen, revision, now, start, end, List.copyOf(entries));
    }
}
