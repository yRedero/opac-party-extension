package redero.opacpartyextension.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * - Party member markers are rendered via Xaero/OPaC's native marker renderers.
 * - Party ping markers are synced into Xaero's standard temporary waypoint system (zero wiggle).
 * - Ticks the 3rd-person Ender Pearl teleport animation and handles deferred whisper chat opening.
 */
public final class ClientEventHandlers {
    private static String pendingWhisperTarget = null;
    private static int markerPruneCounter = 0;
    private static ResourceLocation lastClientDim = null;

    private ClientEventHandlers() {}

    /**
     * Defers opening ChatScreen("/msg <name> ") until the next client tick so closing
     * Xaero's right-click menu or OPAC's PartyScreen cannot immediately overwrite it.
     */
    public static void requestWhisper(String playerName) {
        if (playerName == null || playerName.isBlank()) return;
        pendingWhisperTarget = playerName;
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        pendingWhisperTarget = null;
        lastClientDim = null;
        TeleportPearlAnimator.clear();
        ClientPartyCache.clear();
    }

    @SubscribeEvent
    public static void onClientTickPost(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (pendingWhisperTarget != null && mc.player != null) {
            String target = pendingWhisperTarget;
            pendingWhisperTarget = null;
            mc.setScreen(new ChatScreen("/msg " + target + " "));
        }

        // Re-sync temporary Xaero waypoints immediately when switching dimensions
        if (mc.level != null) {
            ResourceLocation dim = mc.level.dimension().location();
            if (lastClientDim == null || !lastClientDim.equals(dim)) {
                lastClientDim = dim;
                ClientPartyCache.resyncWaypoints();
            }
        }

        // Tick active visual ender-pearl teleport animations
        TeleportPearlAnimator.tick();

        // Periodically prune expired temporary Xaero waypoints
        markerPruneCounter++;
        if (markerPruneCounter >= 20) {
            markerPruneCounter = 0;
            ClientPartyCache.getActiveMarkers();
        }
    }
}
