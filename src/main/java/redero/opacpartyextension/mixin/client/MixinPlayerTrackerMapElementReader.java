package redero.opacpartyextension.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import redero.opacpartyextension.client.ClientEventHandlers;
import redero.opacpartyextension.client.ClientPartyCache;
import redero.opacpartyextension.config.ClientConfig;
import redero.opacpartyextension.network.ModNetworking;
import redero.opacpartyextension.network.PartyMemberStatusData;
import xaero.map.gui.IRightClickableElement;
import xaero.map.gui.dropdown.rightclick.RightClickOption;
import xaero.map.radar.tracker.PlayerTrackerMapElement;
import xaero.map.radar.tracker.PlayerTrackerMapElementReader;
import xaero.map.radar.tracker.PlayerTrackerMapElementRenderContext;

import java.util.ArrayList;
import java.util.UUID;

@Mixin(value = PlayerTrackerMapElementReader.class, remap = false)
public abstract class MixinPlayerTrackerMapElementReader {

    @Inject(method = "isHidden(Lxaero/map/radar/tracker/PlayerTrackerMapElement;Lxaero/map/radar/tracker/PlayerTrackerMapElementRenderContext;)Z",
            at = @At("HEAD"), cancellable = true)
    private void opacPartyExt$hideOtherDimensions(PlayerTrackerMapElement<?> element,
                                                  PlayerTrackerMapElementRenderContext context,
                                                  CallbackInfoReturnable<Boolean> cir) {
        if (ClientConfig.SHOW_OTHER_DIMENSIONS.get()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || element == null) return;
        ResourceKey<Level> elementDim = element.getDimension();
        if (elementDim != null && !mc.level.dimension().equals(elementDim)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "getRightClickOptions(Lxaero/map/radar/tracker/PlayerTrackerMapElement;Lxaero/map/gui/IRightClickableElement;)Ljava/util/ArrayList;",
            at = @At("RETURN"))
    private void opacPartyExt$addPartyMemberOptions(PlayerTrackerMapElement<?> element,
                                                    IRightClickableElement target,
                                                    CallbackInfoReturnable<ArrayList<RightClickOption>> cir) {
        ArrayList<RightClickOption> options = cir.getReturnValue();
        if (options == null || element == null) return;

        UUID targetId = element.getPlayerId();
        LocalPlayer self = Minecraft.getInstance().player;
        if (targetId == null || self == null || self.getUUID().equals(targetId)) return;

        PartyMemberStatusData status = ClientPartyCache.getStatus(targetId);
        String name = status != null ? status.username() : "Player";

        options.add(new RightClickOption("opac_party_extension.map.request_tp", options.size(), target) {
            @Override
            public void onAction(Screen screen) {
                PacketDistributor.sendToServer(new ModNetworking.RequestTeleportPayload(targetId, false));
            }
        }.setNameFormatArgs(name));

        options.add(new RightClickOption("opac_party_extension.map.invite_tp", options.size(), target) {
            @Override
            public void onAction(Screen screen) {
                PacketDistributor.sendToServer(new ModNetworking.RequestTeleportPayload(targetId, true));
            }
        }.setNameFormatArgs(name));

        options.add(new RightClickOption("opac_party_extension.map.whisper", options.size(), target) {
            @Override
            public void onAction(Screen screen) {
                ClientEventHandlers.requestWhisper(name);
            }
        }.setNameFormatArgs(name));
    }
}
