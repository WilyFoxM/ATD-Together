package com.diskree.achievetodo.networking.s2c;

import com.diskree.achievetodo.AchieveToDoMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record TogetherHudPayload(String kind, String team, String actor, Component title, int earned, int total)
        implements CustomPacketPayload {
    public static final Type<TogetherHudPayload> ID = new Type<>(AchieveToDoMod.getIdentifier("together_hud"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TogetherHudPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8, TogetherHudPayload::kind,
        ByteBufCodecs.STRING_UTF8, TogetherHudPayload::team,
        ByteBufCodecs.STRING_UTF8, TogetherHudPayload::actor,
        ComponentSerialization.STREAM_CODEC, TogetherHudPayload::title,
        ByteBufCodecs.VAR_INT, TogetherHudPayload::earned,
        ByteBufCodecs.VAR_INT, TogetherHudPayload::total,
        TogetherHudPayload::new);

    @Override public Type<TogetherHudPayload> type() { return ID; }
}