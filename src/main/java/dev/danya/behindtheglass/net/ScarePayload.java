package dev.danya.behindtheglass.net;

import dev.danya.behindtheglass.BehindTheGlass;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Tells one client: this entity is in your face, look at it. */
public record ScarePayload(int entityId, int duration) implements CustomPacketPayload {
    public static final Type<ScarePayload> TYPE = new Type<>(BehindTheGlass.id("scare"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScarePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ScarePayload::entityId, ByteBufCodecs.VAR_INT, ScarePayload::duration, ScarePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
