package net.light.stalkermod.network;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public record LoadingScreenPayload(int mode, String levelName) implements CustomPayload {
    public static final CustomPayload.Id<LoadingScreenPayload> ID = new CustomPayload.Id<>(Identifier.of("stalker-mod", "loading_screen"));
    public static final PacketCodec<PacketByteBuf, LoadingScreenPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.INTEGER, LoadingScreenPayload::mode,
            PacketCodecs.STRING, LoadingScreenPayload::levelName,
            LoadingScreenPayload::new
    );

    @Override
    public Id<? extends CustomPayload> getId() { return ID; }
}