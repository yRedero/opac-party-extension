package redero.opacpartyextension.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

public record SharedMarkerData(
        UUID markerId,
        UUID ownerId,
        String ownerName,
        ResourceLocation dimension,
        int x,
        int y,
        int z,
        String label,
        long expiresAtEpochMs
) {
    public static final StreamCodec<FriendlyByteBuf, SharedMarkerData> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public SharedMarkerData decode(FriendlyByteBuf buf) {
            return new SharedMarkerData(
                    buf.readUUID(),
                    buf.readUUID(),
                    buf.readUtf(64),
                    buf.readResourceLocation(),
                    buf.readInt(),
                    buf.readInt(),
                    buf.readInt(),
                    buf.readUtf(64),
                    buf.readLong()
            );
        }

        @Override
        public void encode(FriendlyByteBuf buf, SharedMarkerData data) {
            buf.writeUUID(data.markerId());
            buf.writeUUID(data.ownerId());
            buf.writeUtf(data.ownerName(), 64);
            buf.writeResourceLocation(data.dimension());
            buf.writeInt(data.x());
            buf.writeInt(data.y());
            buf.writeInt(data.z());
            buf.writeUtf(data.label(), 64);
            buf.writeLong(data.expiresAtEpochMs());
        }
    };
}
