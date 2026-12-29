package redero.opacpartyextension.server;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.PacketDistributor;
import redero.opacpartyextension.config.ServerConfig;
import redero.opacpartyextension.network.ModNetworking;
import redero.opacpartyextension.network.PartyPollData;
import xaero.pac.common.server.api.OpenPACServerAPI;
import xaero.pac.common.server.parties.party.api.IServerPartyAPI;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class PollManager {
    private static final Map<UUID, ActivePoll> ACTIVE_POLLS = new ConcurrentHashMap<>();

    private static final class ActivePoll {
        final UUID pollId = UUID.randomUUID();
        final UUID partyId;
        final String creatorName;
        final String question;
        final List<String> options;
        final Map<UUID, Integer> votes = new ConcurrentHashMap<>();
        final long expiresAtMs;

        ActivePoll(UUID partyId, String creatorName, String question, List<String> options, long expiresAtMs) {
            this.partyId = partyId;
            this.creatorName = creatorName;
            this.question = question;
            this.options = options;
            this.expiresAtMs = expiresAtMs;
        }

        PartyPollData toData(UUID viewerId, boolean active) {
            List<Integer> counts = new ArrayList<>(Collections.nCopies(options.size(), 0));
            for (int v : votes.values()) {
                if (v >= 0 && v < counts.size()) {
                    counts.set(v, counts.get(v) + 1);
                }
            }
            int myVote = votes.getOrDefault(viewerId, -1);
            return new PartyPollData(pollId, creatorName, question, options, counts, expiresAtMs, active, myVote);
        }
    }

    private PollManager() {}

    public static void startPoll(ServerPlayer creator, String question, List<String> rawOptions) {
        MinecraftServer server = creator.getServer();
        if (server == null) return;
        IServerPartyAPI party = OpenPACServerAPI.get(server).getPartyManager().getPartyByMember(creator.getUUID());
        if (party == null) {
            creator.sendSystemMessage(Component.literal("[Party] You must be in a party to start a poll.").withStyle(ChatFormatting.RED));
            return;
        }
        ActivePoll existing = ACTIVE_POLLS.get(party.getId());
        if (existing != null && existing.expiresAtMs > System.currentTimeMillis()) {
            creator.sendSystemMessage(Component.literal("[Poll] A poll is already active! Wait for it to end.")
                    .withStyle(ChatFormatting.YELLOW));
            return;
        }
        String q = (question == null || question.isBlank()) ? "Party Poll" : question.trim();
        List<String> options = new ArrayList<>();
        for (String opt : rawOptions) {
            if (opt != null && !opt.isBlank() && options.size() < 4) {
                options.add(opt.trim());
            }
        }
        if (options.size() < 2) {
            options = List.of("Yes", "No");
        }

        long expiresAt = System.currentTimeMillis() + ServerConfig.POLL_DURATION_SECONDS.get() * 1000L;
        ActivePoll poll = new ActivePoll(party.getId(), creator.getGameProfile().getName(), q, options, expiresAt);
        ACTIVE_POLLS.put(party.getId(), poll);

        broadcastPoll(party, poll, true);
        announcePollToParty(party, poll);
    }

    private static void announcePollToParty(IServerPartyAPI party, ActivePoll poll) {
        MutableComponent msg = Component.literal("[Party Poll] " + poll.creatorName + ": " + poll.question + " ")
                .withStyle(ChatFormatting.GOLD);
        for (int i = 0; i < poll.options.size(); i++) {
            final int idx = i;
            String opt = poll.options.get(i);
            MutableComponent btn = Component.literal("[" + opt + "]")
                    .withStyle(s -> s.withColor(idx == 0 ? ChatFormatting.GREEN : (idx == 1 ? ChatFormatting.RED : ChatFormatting.AQUA))
                            .withBold(true)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/pv " + idx))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to vote: " + opt))));
            if (i > 0) msg.append(" ");
            msg.append(btn);
        }
        party.getOnlineMemberStream().forEach(p -> {
            p.sendSystemMessage(msg);
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 0.45f, 1.35f);
        });
    }

    public static void vote(ServerPlayer voter, UUID pollId, int optionIndex) {
        MinecraftServer server = voter.getServer();
        if (server == null) return;
        IServerPartyAPI party = OpenPACServerAPI.get(server).getPartyManager().getPartyByMember(voter.getUUID());
        if (party == null) return;
        ActivePoll poll = ACTIVE_POLLS.get(party.getId());
        if (poll == null || poll.expiresAtMs <= System.currentTimeMillis()) return;
        if (pollId != null && !poll.pollId.equals(pollId)) return;
        if (optionIndex < 0 || optionIndex >= poll.options.size()) return;

        poll.votes.put(voter.getUUID(), optionIndex);
        broadcastPoll(party, poll, true);
    }

    public static void voteCurrent(ServerPlayer voter, int optionIndex) {
        vote(voter, null, optionIndex);
    }

    public static void syncToPlayer(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        IServerPartyAPI party = OpenPACServerAPI.get(server).getPartyManager().getPartyByMember(player.getUUID());
        if (party == null) return;
        ActivePoll poll = ACTIVE_POLLS.get(party.getId());
        if (poll != null && poll.expiresAtMs > System.currentTimeMillis()) {
            PacketDistributor.sendToPlayer(player,
                    new ModNetworking.SyncPollPayload(true, poll.toData(player.getUUID(), true)));
        }
    }

    public static void tick(MinecraftServer server) {
        long now = System.currentTimeMillis();
        var manager = OpenPACServerAPI.get(server).getPartyManager();
        Iterator<Map.Entry<UUID, ActivePoll>> it = ACTIVE_POLLS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, ActivePoll> e = it.next();
            ActivePoll poll = e.getValue();
            if (poll.expiresAtMs <= now) {
                it.remove();
                IServerPartyAPI party = manager.getPartyById(poll.partyId);
                if (party != null) {
                    broadcastPoll(party, poll, false);
                }
            }
        }
    }

    public static void clearAll() {
        ACTIVE_POLLS.clear();
    }

    private static void broadcastPoll(IServerPartyAPI party, ActivePoll poll, boolean active) {
        party.getOnlineMemberStream().forEach(p ->
                PacketDistributor.sendToPlayer(p, new ModNetworking.SyncPollPayload(true, poll.toData(p.getUUID(), active))));
    }
}
