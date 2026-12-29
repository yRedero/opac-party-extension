package redero.opacpartyextension.server;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import redero.opacpartyextension.config.ServerConfig;
import redero.opacpartyextension.data.ModAttachments;
import redero.opacpartyextension.data.PartyRole;
import redero.opacpartyextension.network.ModNetworking;
import redero.opacpartyextension.network.PartyMemberStatusData;
import xaero.pac.common.server.api.OpenPACServerAPI;
import xaero.pac.common.server.parties.party.api.IPartyManagerAPI;
import xaero.pac.common.server.parties.party.api.IServerPartyAPI;

import java.util.*;

public final class StatusManager {
    private StatusManager() {}

    public static void recordVisitedDimension(ServerPlayer player, ResourceKey<Level> dimension) {
        if (dimension == null) return;
        Set<ResourceLocation> visited = new HashSet<>(player.getData(ModAttachments.VISITED_DIMENSIONS));
        if (visited.add(dimension.location())) {
            player.setData(ModAttachments.VISITED_DIMENSIONS, visited);
        }
    }

    public static boolean hasVisitedDimension(ServerPlayer player, ResourceKey<Level> dimension) {
        if (dimension == null) return true;
        if (dimension.equals(Level.OVERWORLD)) return true;
        return player.getData(ModAttachments.VISITED_DIMENSIONS).contains(dimension.location());
    }

    public static PartyRole getRole(ServerPlayer player) {
        return PartyRole.fromId(player.getData(ModAttachments.PLAYER_ROLE));
    }

    public static String getRoleId(ServerPlayer player) {
        String id = player.getData(ModAttachments.PLAYER_ROLE);
        return (id == null || id.isBlank()) ? "none" : id;
    }

    public static void setRole(ServerPlayer player, PartyRole role) {
        setRoleId(player, role.id());
    }

    public static void setRoleId(ServerPlayer player, String roleId) {
        String safe = (roleId == null || roleId.isBlank()) ? "none" : roleId.trim();
        player.setData(ModAttachments.PLAYER_ROLE, safe);
        syncPartyForPlayer(player);
    }

    public static boolean areSameParty(MinecraftServer server, UUID a, UUID b) {
        IPartyManagerAPI manager = OpenPACServerAPI.get(server).getPartyManager();
        IServerPartyAPI partyA = manager.getPartyByMember(a);
        if (partyA == null) return false;
        return partyA.getMemberInfo(b) != null;
    }

    public static boolean areAllies(MinecraftServer server, UUID a, UUID b) {
        IPartyManagerAPI manager = OpenPACServerAPI.get(server).getPartyManager();
        IServerPartyAPI partyA = manager.getPartyByMember(a);
        IServerPartyAPI partyB = manager.getPartyByMember(b);
        if (partyA == null || partyB == null) return false;
        if (partyA.getId().equals(partyB.getId())) return true;
        return partyA.isAlly(partyB.getId()) || partyB.isAlly(partyA.getId());
    }

    public static PartyMemberStatusData buildStatus(ServerPlayer player) {
        float hp = player.getHealth();
        float maxHp = Math.max(1.0f, player.getMaxHealth());
        boolean lowHp = ServerConfig.SHARE_LOW_HP.get() && (hp / maxHp <= ServerConfig.LOW_HP_THRESHOLD.get());
        boolean inCombat = ServerConfig.SHARE_COMBAT.get() && CombatTracker.isInCombat(player.getUUID());
        String biomeId = "";
        if (ServerConfig.SHARE_BIOME.get()) {
            biomeId = player.serverLevel().getBiome(player.blockPosition())
                    .unwrapKey()
                    .map(k -> k.location().toString())
                    .orElse("");
        }
        String roleId = ServerConfig.SHARE_ROLE.get() ? getRoleId(player) : PartyRole.NONE.id();

        return new PartyMemberStatusData(
                player.getUUID(),
                player.getGameProfile().getName(),
                player.level().dimension().location(),
                player.getX(),
                player.getY(),
                player.getZ(),
                hp,
                maxHp,
                lowHp,
                inCombat,
                biomeId,
                roleId
        );
    }

    public static void syncAllParties(MinecraftServer server) {
        IPartyManagerAPI manager = OpenPACServerAPI.get(server).getPartyManager();
        Set<UUID> syncedPlayers = new HashSet<>();

        manager.getAllStream().forEach(party -> {
            List<ServerPlayer> online = party.getOnlineMemberStream().toList();
            if (online.isEmpty()) return;
            List<PartyMemberStatusData> statuses = new ArrayList<>(online.size());
            for (ServerPlayer p : online) {
                statuses.add(buildStatus(p));
                syncedPlayers.add(p.getUUID());
            }
            ModNetworking.SyncPartyStatusPayload payload = new ModNetworking.SyncPartyStatusPayload(statuses);
            for (ServerPlayer p : online) {
                PacketDistributor.sendToPlayer(p, payload);
            }
        });

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!syncedPlayers.contains(p.getUUID())) {
                PacketDistributor.sendToPlayer(p, new ModNetworking.SyncPartyStatusPayload(List.of()));
            }
        }
    }

    public static void syncPartyForPlayer(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        IServerPartyAPI party = OpenPACServerAPI.get(server).getPartyManager().getPartyByMember(player.getUUID());
        if (party == null) {
            PacketDistributor.sendToPlayer(player, new ModNetworking.SyncPartyStatusPayload(List.of()));
            return;
        }
        List<ServerPlayer> online = party.getOnlineMemberStream().toList();
        List<PartyMemberStatusData> statuses = online.stream().map(StatusManager::buildStatus).toList();
        ModNetworking.SyncPartyStatusPayload payload = new ModNetworking.SyncPartyStatusPayload(statuses);
        for (ServerPlayer p : online) {
            PacketDistributor.sendToPlayer(p, payload);
        }
    }
}
