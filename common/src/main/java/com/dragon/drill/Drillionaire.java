package com.dragon.drill;

import com.dragon.drill.content.DrillContent;
import com.dragon.drill.network.ClientSink;

/**
 * Drillionaire. The loader entry points are com.dragon.drill.forge.DrillionaireForge (Forge / NeoForge) and
 * com.dragon.drill.fabric.DrillionaireFabric (Fabric); everything they share lives in this source tree.
 * <p>
 * Server logic: game.AbyssGame. Client: client.DrillClient (only ever loaded on the client).
 */
public final class Drillionaire {
    public static final String MODID = "drillionaire";

    /**
     * Where packets for the client go. A no-op on the dedicated server; the client entry points replace it.
     * (So the shared packet code never names a client-only class.)
     */
    public static volatile ClientSink client = ClientSink.NONE;

    private Drillionaire() {}

    /** Called once by each loader's entry point: registers blocks and items. */
    public static void init() {
        DrillContent.init();
    }
}
