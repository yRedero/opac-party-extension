package redero.opacpartyextension.client;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import redero.opacpartyextension.client.gui.ModConfigScreen;
import redero.opacpartyextension.data.CustomRoleData;
import redero.opacpartyextension.network.PartyMemberStatusData;
import redero.opacpartyextension.network.PartyPollData;
import redero.opacpartyextension.network.SharedMarkerData;
import redero.opacpartyextension.network.TpPricingSnapshot;

import java.util.List;

public final class ClientPacketHandlers {
    private ClientPacketHandlers() {}

    public static void init(IEventBus modEventBus, ModContainer modContainer) {
        NeoForge.EVENT_BUS.register(ClientEventHandlers.class);
        NeoForge.EVENT_BUS.addListener(TeleportPearlAnimator::onRenderLevelStage);
        NeoForge.EVENT_BUS.addListener(TeleportPearlAnimator::onRenderPlayerPre);
        NeoForge.EVENT_BUS.addListener(TeleportPearlAnimator::onCalculateCameraDistance);
        NeoForge.EVENT_BUS.addListener(TeleportPearlAnimator::onMovementInputUpdate);
        NeoForge.EVENT_BUS.addListener(TeleportPearlAnimator::onInteractionKey);
        modContainer.registerExtensionPoint(IConfigScreenFactory.class,
                (container, parent) -> new ModConfigScreen(parent));
    }

    public static void handleStatuses(List<PartyMemberStatusData> statuses) {
        ClientPartyCache.setStatuses(statuses);
    }

    public static void handleMarkers(List<SharedMarkerData> markers) {
        ClientPartyCache.setMarkers(markers);
    }

    public static void handlePoll(boolean present, PartyPollData poll) {
        ClientPartyCache.setActivePoll(present ? poll : null);
    }

    public static void handleTpPricing(TpPricingSnapshot pricing) {
        ClientPartyCache.setTpPricing(pricing);
    }

    public static void handleRoles(List<CustomRoleData> roles) {
        ClientPartyCache.setRoles(roles);
    }

    public static void handleTeleportAnim(java.util.UUID playerId, byte phase, int durationTicks, double x, double y, double z) {
        TeleportPearlAnimator.trigger(playerId, phase, durationTicks, x, y, z);
    }
}
