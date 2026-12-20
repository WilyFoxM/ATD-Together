package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record EventCue(Phase phase, int seconds, List<Place> podium, int rank, int score)
        implements CustomPacketPayload {
    public enum Phase {
        COUNTDOWN,
        START,
        FINISH
    }

    public record Place(UUID id, String name, boolean solo, int points) {}

    public static final Type<EventCue> ID = new Type<>(AchieveToDoMod.getIdentifier("event_cue"));
    public static final StreamCodec<FriendlyByteBuf, EventCue> CODEC =
            StreamCodec.ofMember(EventCue::write, EventCue::read);

    public EventCue {
        podium = List.copyOf(podium);
        if (podium.size() > 3 || seconds < 0 || seconds > 5 || score < 0 || rank < 0)
            throw new IllegalArgumentException("Invalid event cue");
    }

    private void write(FriendlyByteBuf b) {
        b.writeEnum(phase);
        b.writeVarInt(seconds);
        b.writeVarInt(podium.size());
        for (var place : podium) {
            b.writeUUID(place.id);
            b.writeUtf(place.name, 64);
            b.writeBoolean(place.solo);
            b.writeVarInt(place.points);
        }
        b.writeVarInt(rank);
        b.writeVarInt(score);
    }

    private static EventCue read(FriendlyByteBuf b) {
        var phase = b.readEnum(Phase.class);
        int seconds = b.readVarInt(), size = b.readVarInt();
        if (size < 0 || size > 3) throw new IllegalArgumentException("Invalid podium");
        var podium = new ArrayList<Place>(size);
        for (int i = 0; i < size; i++)
            podium.add(new Place(b.readUUID(), b.readUtf(64), b.readBoolean(), b.readVarInt()));
        return new EventCue(phase, seconds, podium, b.readVarInt(), b.readVarInt());
    }

    @Override
    public Type<EventCue> type() {
        return ID;
    }
}
