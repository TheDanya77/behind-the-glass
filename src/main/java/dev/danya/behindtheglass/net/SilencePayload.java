package dev.danya.behindtheglass.net;

import dev.danya.behindtheglass.BehindTheGlass;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The world goes silent for one client, for this many ticks. */
public record SilencePayload(int duration) implements CustomPacketPayload {
    public static final Type<SilencePayload> TYPE = new Type<>(BehindTheGlass.id("silence"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SilencePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SilencePayload::duration, SilencePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
