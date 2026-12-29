package redero.opacpartyextension;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import redero.opacpartyextension.client.ClientPacketHandlers;
import redero.opacpartyextension.config.ClientConfig;
import redero.opacpartyextension.config.ServerConfig;
import redero.opacpartyextension.data.ModAttachments;
import redero.opacpartyextension.network.ModNetworking;
import redero.opacpartyextension.server.ModCommands;
import redero.opacpartyextension.server.ServerEventHandlers;

@Mod(OPaCPartyExtension.MOD_ID)
public class OPaCPartyExtension {
    public static final String MOD_ID = "opac_party_extension";
    public static final Logger LOGGER = LogUtils.getLogger();

    public OPaCPartyExtension(IEventBus modEventBus, ModContainer modContainer) {
        ModAttachments.ATTACHMENTS.register(modEventBus);
        modEventBus.addListener(ModNetworking::register);

        modContainer.registerConfig(ModConfig.Type.SERVER, ServerConfig.SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);

        NeoForge.EVENT_BUS.addListener(ModCommands::register);
        NeoForge.EVENT_BUS.register(ServerEventHandlers.class);

        if (FMLEnvironment.dist.isClient()) {
            ClientPacketHandlers.init(modEventBus, modContainer);
        }
    }
}
