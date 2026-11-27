package net.light.stalkermod.network;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public record SyncSavesPayload(int mode, String s1, String s2, String s3, String s4, String s5) implements CustomPayload {
    public static final CustomPayload.Id<SyncSavesPayload> ID = new CustomPayload.Id<>(Identifier.of("stalker-mod", "sync_saves"));

    public static final PacketCodec<RegistryByteBuf, SyncSavesPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.INTEGER, SyncSavesPayload::mode,
            PacketCodecs.STRING, SyncSavesPayload::s1,
            PacketCodecs.STRING, SyncSavesPayload::s2,
            PacketCodecs.STRING, SyncSavesPayload::s3,
            PacketCodecs.STRING, SyncSavesPayload::s4,
            PacketCodecs.STRING, SyncSavesPayload::s5,
            SyncSavesPayload::new
    );

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}