package redero.opacpartyextension.server;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import redero.opacpartyextension.config.ServerConfig;
import redero.opacpartyextension.network.ModNetworking;
import redero.opacpartyextension.network.SharedMarkerData;
import xaero.pac.common.server.api.OpenPACServerAPI;
import xaero.pac.common.server.parties.party.api.IServerPartyAPI;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class MarkerManager {
    private static final Map<UUID, List<SharedMarkerData>> PARTY_MARKERS = new ConcurrentHashMap<>();

    private MarkerManager() {}

    public static void addMarker(ServerPlayer owner, ResourceLocation dim, int x, int y, int z, String label) {
        MinecraftServer server = owner.getServer();
        if (server == null) return;
        IServerPartyAPI party = OpenPACServerAPI.get(server).getPartyManager().getPartyByMember(owner.getUUID());
        if (party == null) {
            owner.sendSystemMessage(Component.literal("[Party] You must be in a party to mark locations.").withStyle(ChatFormatting.RED));
            return;
        }

        String safeLabel = (label == null || label.isBlank()) ? "Ping" : label.trim();
        if (safeLabel.length() > 32) safeLabel = safeLabel.substring(0, 32);

        long expiresAt = System.currentTimeMillis() + ServerConfig.MARKER_DURATION_SECONDS.get() * 1000L;
        SharedMarkerData marker = new SharedMarkerData(
                UUID.randomUUID(),
                owner.getUUID(),
                owner.getGameProfile().getName(),
                dim, x, y, z, safeLabel, expiresAt
        );

        List<SharedMarkerData> list = PARTY_MARKERS.computeIfAbsent(party.getId(), k -> Collections.synchronizedList(new ArrayList<>()));
        synchronized (list) {
            long now = System.currentTimeMillis();
            list.removeIf(m -> m.expiresAtEpochMs() <= now);
            int maxPer = ServerConfig.MAX_MARKERS_PER_PLAYER.get();
            while (list.stream().filter(m -> m.ownerId().equals(owner.getUUID())).count() >= maxPer) {
                for (int i = 0; i < list.size(); i++) {
                    if (list.get(i).ownerId().equals(owner.getUUID())) {
                        list.remove(i);
                        break;
                    }
                }
            }
            list.add(marker);
        }

        broadcastToParty(party, list);
    }

    public static void sendCurrentLocation(ServerPlayer owner) {
        addMarker(owner, owner.level().dimension().location(),
                owner.getBlockX(), owner.getBlockY(), owner.getBlockZ(), "Here");
    }

    public static void clearPlayerMarkers(ServerPlayer owner) {
        MinecraftServer server = owner.getServer();
        if (server == null) return;
        IServerPartyAPI party = OpenPACServerAPI.get(server).getPartyManager().getPartyByMember(owner.getUUID());
        if (party == null) return;
        List<SharedMarkerData> list = PARTY_MARKERS.get(party.getId());
        if (list == null) return;
        synchronized (list) {
            list.removeIf(m -> m.ownerId().equals(owner.getUUID()));
        }
        broadcastToParty(party, list);
    }

    public static void syncToPlayer(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        IServerPartyAPI party = OpenPACServerAPI.get(server).getPartyManager().getPartyByMember(player.getUUID());
        if (party == null) {
            PacketDistributor.sendToPlayer(player, new ModNetworking.SyncMarkersPayload(List.of()));
            return;
        }
        List<SharedMarkerData> list = PARTY_MARKERS.get(party.getId());
        if (list == null) {
            PacketDistributor.sendToPlayer(player, new ModNetworking.SyncMarkersPayload(List.of()));
            return;
        }
        long now = System.currentTimeMillis();
        List<SharedMarkerData> snapshot;
        synchronized (list) {
            list.removeIf(m -> m.expiresAtEpochMs() <= now);
            snapshot = new ArrayList<>(list);
        }
        PacketDistributor.sendToPlayer(player, new ModNetworking.SyncMarkersPayload(snapshot));
    }

    public static void tick(MinecraftServer server) {
        long now = System.currentTimeMillis();
        var manager = OpenPACServerAPI.get(server).getPartyManager();
        Iterator<Map.Entry<UUID, List<SharedMarkerData>>> it = PARTY_MARKERS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, List<SharedMarkerData>> e = it.next();
            List<SharedMarkerData> list = e.getValue();
            boolean changed;
            boolean empty;
            synchronized (list) {
                changed = list.removeIf(m -> m.expiresAtEpochMs() <= now);
                empty = list.isEmpty();
            }
            if (changed) {
                IServerPartyAPI party = manager.getPartyById(e.getKey());
                if (party != null) broadcastToParty(party, list);
            }
            if (empty) {
                it.remove();
            }
        }
    }

    public static void clearAll() {
        PARTY_MARKERS.clear();
    }

    private static void broadcastToParty(IServerPartyAPI party, List<SharedMarkerData> list) {
        List<SharedMarkerData> snapshot;
        synchronized (list) {
            snapshot = new ArrayList<>(list);
        }
        ModNetworking.SyncMarkersPayload payload = new ModNetworking.SyncMarkersPayload(snapshot);
        party.getOnlineMemberStream().forEach(p -> PacketDistributor.sendToPlayer(p, payload));
    }
}
