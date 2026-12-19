package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record TeamView(
        int sequence,
        boolean ok,
        String message,
        String teamId,
        String name,
        List<Person> members,
        String inviteTeam,
        String inviter,
        String token,
        List<Person> candidates)
        implements CustomPacketPayload {
    public record Person(UUID id, String name, boolean leader, boolean online) {}

    public static final Type<TeamView> ID = new Type<>(AchieveToDoMod.getIdentifier("team_view"));
    public static final StreamCodec<FriendlyByteBuf, TeamView> CODEC =
            StreamCodec.ofMember(
                    TeamView::write,
                    b ->
                            new TeamView(
                                    b.readVarInt(),
                                    b.readBoolean(),
                                    b.readUtf(),
                                    b.readUtf(36),
                                    b.readUtf(),
                                    people(b, 4),
                                    b.readUtf(),
                                    b.readUtf(),
                                    b.readUtf(36),
                                    people(b, 10000)));

    private void write(FriendlyByteBuf b) {
        b.writeVarInt(sequence);
        b.writeBoolean(ok);
        b.writeUtf(message);
        b.writeUtf(teamId);
        b.writeUtf(name);
        writePeople(b, members);
        b.writeUtf(inviteTeam);
        b.writeUtf(inviter);
        b.writeUtf(token);
        writePeople(b, candidates);
    }

    static void writePeople(FriendlyByteBuf b, List<Person> people) {
        b.writeVarInt(people.size());
        for (Person p : people) {
            b.writeUUID(p.id);
            b.writeUtf(p.name);
            b.writeBoolean(p.leader);
            b.writeBoolean(p.online);
        }
    }

    static List<Person> people(FriendlyByteBuf b, int limit) {
        int count = b.readVarInt();
        if (count < 0 || count > limit)
            throw new IllegalArgumentException("Invalid team view size");
        var result = new ArrayList<Person>(count);
        for (int i = 0; i < count; i++) {
            result.add(new Person(b.readUUID(), b.readUtf(64), b.readBoolean(), b.readBoolean()));
        }
        return List.copyOf(result);
    }

    @Override
    public Type<TeamView> type() {
        return ID;
    }
}
