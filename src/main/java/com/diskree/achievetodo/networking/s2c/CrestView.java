package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record CrestView(String teamId, String design) implements CustomPacketPayload {
    public static final Type<CrestView> ID = new Type<>(AchieveToDoMod.getIdentifier("crest"));
    public static final StreamCodec<FriendlyByteBuf, CrestView> CODEC =
            StreamCodec.ofMember(
                    CrestView::write, b -> new CrestView(b.readUtf(36), b.readUtf(15)));

    private void write(FriendlyByteBuf b) {
        b.writeUtf(teamId, 36);
        b.writeUtf(design, 15);
    }

    @Override
    public Type<CrestView> type() {
        return ID;
    }
}
