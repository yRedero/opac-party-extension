package redero.opacpartyextension.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record PartyPollData(
        UUID pollId,
        String creatorName,
        String question,
        List<String> options,
        List<Integer> voteCounts,
        long expiresAtEpochMs,
        boolean active,
        int myVoteIndex
) {
    public static final StreamCodec<FriendlyByteBuf, PartyPollData> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public PartyPollData decode(FriendlyByteBuf buf) {
            UUID pollId = buf.readUUID();
            String creator = buf.readUtf(64);
            String question = buf.readUtf(128);
            int count = buf.readVarInt();
            List<String> options = new ArrayList<>(count);
            List<Integer> votes = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                options.add(buf.readUtf(64));
                votes.add(buf.readVarInt());
            }
            long expires = buf.readLong();
            boolean active = buf.readBoolean();
            int myVote = buf.readVarInt() - 1;
            return new PartyPollData(pollId, creator, question, options, votes, expires, active, myVote);
        }

        @Override
        public void encode(FriendlyByteBuf buf, PartyPollData data) {
            buf.writeUUID(data.pollId());
            buf.writeUtf(data.creatorName(), 64);
            buf.writeUtf(data.question(), 128);
            int count = data.options().size();
            buf.writeVarInt(count);
            for (int i = 0; i < count; i++) {
                buf.writeUtf(data.options().get(i), 64);
                int v = i < data.voteCounts().size() ? data.voteCounts().get(i) : 0;
                buf.writeVarInt(v);
            }
            buf.writeLong(data.expiresAtEpochMs());
            buf.writeBoolean(data.active());
            buf.writeVarInt(data.myVoteIndex() + 1);
        }
    };
}
