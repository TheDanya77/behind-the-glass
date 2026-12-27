package dev.danya.behindtheglass.net;

import dev.danya.behindtheglass.BehindTheGlass;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** How close danger is, 0..1. Drives the heartbeat and the fog. */
public record DreadPayload(float level) implements CustomPacketPayload {
    public static final Type<DreadPayload> TYPE = new Type<>(BehindTheGlass.id("dread"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DreadPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, DreadPayload::level, DreadPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
