package net.light.stalkermod.network;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public record CloseScreenPayload(int dummy) implements CustomPayload {
    public static final CustomPayload.Id<CloseScreenPayload> ID = new CustomPayload.Id<>(Identifier.of("stalker-mod", "close_screen"));
    public static final PacketCodec<PacketByteBuf, CloseScreenPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.INTEGER, CloseScreenPayload::dummy,
            CloseScreenPayload::new
    );

    @Override
    public Id<? extends CustomPayload> getId() { return ID; }
}