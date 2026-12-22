package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record EagleArea(BlockPos post, boolean present) implements CustomPacketPayload {
    public static final Type<EagleArea> ID = new Type<>(AchieveToDoMod.getIdentifier("eagle_area"));
    public static final StreamCodec<FriendlyByteBuf, EagleArea> CODEC =
            StreamCodec.ofMember(EagleArea::write, EagleArea::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(post);
        buf.writeBoolean(present);
    }

    private static EagleArea read(FriendlyByteBuf buf) {
        return new EagleArea(buf.readBlockPos(), buf.readBoolean());
    }

    public Type<EagleArea> type() {
        return ID;
    }
}
