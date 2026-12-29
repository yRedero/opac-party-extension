package redero.opacpartyextension.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import redero.opacpartyextension.data.CustomRoleData;
import redero.opacpartyextension.network.PartyMemberStatusData;
import redero.opacpartyextension.network.PartyPollData;
import redero.opacpartyextension.network.SharedMarkerData;
import redero.opacpartyextension.network.TpPricingSnapshot;
import xaero.pac.client.api.OpenPACClientAPI;
import xaero.pac.client.gui.party.PartyScreen;
import xaero.pac.client.parties.party.IClientPartyStorage;
import xaero.pac.client.parties.party.api.IClientPartyStorageAPI;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class ClientPartyCache {
    private static final Map<UUID, PartyMemberStatusData> MEMBER_STATUSES = new ConcurrentHashMap<>();
    private static final List<SharedMarkerData> MARKERS = new ArrayList<>();
    private static PartyPollData activePoll = null;
    private static UUID lastAnnouncedPollId = null;
    private static int pollRevision = 0;
    private static TpPricingSnapshot tpPricing = TpPricingSnapshot.DEFAULT;
    private static List<CustomRoleData> roles = CustomRoleData.builtInRoles();
    private static int roleRevision = 0;

    private ClientPartyCache() {}

    public static void setStatuses(List<PartyMemberStatusData> statuses) {
        MEMBER_STATUSES.clear();
        for (PartyMemberStatusData s : statuses) {
            MEMBER_STATUSES.put(s.playerId(), s);
        }
    }

    public static PartyMemberStatusData getStatus(UUID playerId) {
        return MEMBER_STATUSES.get(playerId);
    }

    public static Collection<PartyMemberStatusData> getAllStatuses() {
        return Collections.unmodifiableCollection(MEMBER_STATUSES.values());
    }

    public static synchronized void setMarkers(List<SharedMarkerData> markers) {
        MARKERS.clear();
        MARKERS.addAll(markers);
        XaeroWaypointBridge.syncMarkers(MARKERS);
    }

    public static synchronized List<SharedMarkerData> getActiveMarkers() {
        long now = System.currentTimeMillis();
        boolean removed = MARKERS.removeIf(m -> m.expiresAtEpochMs() <= now);
        if (removed) {
            XaeroWaypointBridge.syncMarkers(MARKERS);
        }
        return new ArrayList<>(MARKERS);
    }

    public static void setActivePoll(PartyPollData poll) {
        pollRevision++;
        if (poll != null && poll.active()) {
            boolean isNew = !poll.pollId().equals(lastAnnouncedPollId);
            activePoll = poll;
            if (isNew) {
                lastAnnouncedPollId = poll.pollId();
                pushToPartyChat(Component.literal("[Poll] " + poll.creatorName() + ": " + poll.question())
                        .withStyle(ChatFormatting.GOLD));
            }
        } else {
            if (poll != null && !poll.active() && poll.pollId().equals(lastAnnouncedPollId)) {
                StringBuilder sb = new StringBuilder("[Poll Ended] ").append(poll.question()).append(" -> ");
                for (int i = 0; i < poll.options().size(); i++) {
                    if (i > 0) sb.append(" | ");
                    int votes = i < poll.voteCounts().size() ? poll.voteCounts().get(i) : 0;
                    sb.append(poll.options().get(i)).append(": ").append(votes);
                }
                pushToPartyChat(Component.literal(sb.toString()).withStyle(ChatFormatting.YELLOW));
            }
            lastAnnouncedPollId = null;
            activePoll = null;
        }
    }

    public static int getPollRevision() {
        return pollRevision;
    }

    public static TpPricingSnapshot getTpPricing() {
        return tpPricing;
    }

    public static void setTpPricing(TpPricingSnapshot pricing) {
        tpPricing = pricing != null ? pricing : TpPricingSnapshot.DEFAULT;
    }

    public static synchronized void resyncWaypoints() {
        XaeroWaypointBridge.syncMarkers(MARKERS);
    }

    public static synchronized List<CustomRoleData> getRoles() {
        return new ArrayList<>(roles);
    }

    public static synchronized void setRoles(List<CustomRoleData> list) {
        roles = (list == null || list.isEmpty()) ? CustomRoleData.builtInRoles() : new ArrayList<>(list);
        roleRevision++;
    }

    public static int getRoleRevision() {
        return roleRevision;
    }

    public static synchronized CustomRoleData resolveRole(String roleId) {
        if (roleId != null) {
            for (CustomRoleData r : roles) {
                if (r.id().equalsIgnoreCase(roleId)) return r;
            }
        }
        return roles.isEmpty() ? new CustomRoleData("none", "None", "", 0xFFAAAAAA, true) : roles.get(0);
    }

    public static void pushToPartyChat(Component line) {
        try {
            IClientPartyStorageAPI api = OpenPACClientAPI.get().getClientPartyStorage();
            if (api instanceof IClientPartyStorage<?, ?, ?> storage && storage.getChat() != null) {
                int before = storage.getChat().getLineCount();
                storage.getChat().addLines(line);
                if (Minecraft.getInstance().screen instanceof PartyScreen ps) {
                    ps.onChatUpdate(before);
                }
            }
        } catch (Throwable ignored) {}
    }

    public static PartyPollData getActivePoll() {
        if (activePoll != null && activePoll.expiresAtEpochMs() <= System.currentTimeMillis()) {
            activePoll = null;
        }
        return activePoll;
    }

    public static synchronized void clear() {
        MEMBER_STATUSES.clear();
        MARKERS.clear();
        XaeroWaypointBridge.clearAll();
        activePoll = null;
        lastAnnouncedPollId = null;
        pollRevision++;
        tpPricing = TpPricingSnapshot.DEFAULT;
    }
}
