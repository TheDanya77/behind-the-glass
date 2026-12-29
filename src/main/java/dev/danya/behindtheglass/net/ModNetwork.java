package dev.danya.behindtheglass.net;

import dev.danya.behindtheglass.client.ScareClient;
import dev.danya.behindtheglass.client.SilenceClient;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetwork {
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("5");
        // The lambdas only touch client classes when a packet arrives, so a dedicated server never loads them.
        registrar.playToClient(ScarePayload.TYPE, ScarePayload.CODEC, (payload, context) -> context.enqueueWork(() -> ScareClient.scare(payload)));
        registrar.playToClient(DreadPayload.TYPE, DreadPayload.CODEC, (payload, context) -> context.enqueueWork(() -> ScareClient.dread(payload)));
        registrar.playToClient(SilencePayload.TYPE, SilencePayload.CODEC, (payload, context) -> context.enqueueWork(() -> SilenceClient.begin(payload)));
    }

    private ModNetwork() {}
}
