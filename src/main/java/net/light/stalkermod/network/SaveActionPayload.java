package net.light.stalkermod.network;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public record SaveActionPayload(int action, int slot, int mode) implements CustomPayload {
    public static final CustomPayload.Id<SaveActionPayload> ID = new CustomPayload.Id<>(Identifier.of("stalker-mod", "save_action"));

    public static final PacketCodec<RegistryByteBuf, SaveActionPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.INTEGER, SaveActionPayload::action,
            PacketCodecs.INTEGER, SaveActionPayload::slot,
            PacketCodecs.INTEGER, SaveActionPayload::mode,
            SaveActionPayload::new
    );

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}