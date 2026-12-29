package redero.opacpartyextension.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import redero.opacpartyextension.data.PartyRole;

import java.util.UUID;

public record PartyMemberStatusData(
        UUID playerId,
        String username,
        ResourceLocation dimension,
        double x,
        double y,
        double z,
        float health,
        float maxHealth,
        boolean lowHp,
        boolean inCombat,
        String biomeId,
        String roleId
) {
    public static final StreamCodec<FriendlyByteBuf, PartyMemberStatusData> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public PartyMemberStatusData decode(FriendlyByteBuf buf) {
            return new PartyMemberStatusData(
                    buf.readUUID(),
                    buf.readUtf(64),
                    buf.readResourceLocation(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readUtf(128),
                    buf.readUtf(32)
            );
        }

        @Override
        public void encode(FriendlyByteBuf buf, PartyMemberStatusData data) {
            buf.writeUUID(data.playerId());
            buf.writeUtf(data.username(), 64);
            buf.writeResourceLocation(data.dimension());
            buf.writeDouble(data.x());
            buf.writeDouble(data.y());
            buf.writeDouble(data.z());
            buf.writeFloat(data.health());
            buf.writeFloat(data.maxHealth());
            buf.writeBoolean(data.lowHp());
            buf.writeBoolean(data.inCombat());
            buf.writeUtf(data.biomeId(), 128);
            buf.writeUtf(data.roleId(), 32);
        }
    };

    public PartyRole role() {
        return PartyRole.fromId(roleId);
    }

    public String prettyBiome() {
        if (biomeId == null || biomeId.isEmpty()) return "";
        String path = biomeId.contains(":") ? biomeId.substring(biomeId.indexOf(':') + 1) : biomeId;
        String[] parts = path.split("[_/]");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) sb.append(p.substring(1));
        }
        return sb.toString();
    }
}
