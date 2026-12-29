package redero.opacpartyextension.data;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;

public record CustomRoleData(
        String id,
        String name,
        String abbreviation,
        int color,
        boolean builtIn
) {
    public static final StreamCodec<FriendlyByteBuf, CustomRoleData> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public CustomRoleData decode(FriendlyByteBuf buf) {
            return new CustomRoleData(
                    buf.readUtf(32),
                    buf.readUtf(32),
                    buf.readUtf(3),
                    buf.readInt(),
                    buf.readBoolean()
            );
        }

        @Override
        public void encode(FriendlyByteBuf buf, CustomRoleData r) {
            buf.writeUtf(r.id(), 32);
            buf.writeUtf(r.name(), 32);
            buf.writeUtf(truncateAbbr(r.abbreviation()), 3);
            buf.writeInt(r.color());
            buf.writeBoolean(r.builtIn());
        }
    };

    public static String truncateAbbr(String raw) {
        if (raw == null) return "";
        String cleaned = raw.trim().toUpperCase();
        return cleaned.length() > 3 ? cleaned.substring(0, 3) : cleaned;
    }

    public static List<CustomRoleData> builtInRoles() {
        List<CustomRoleData> list = new ArrayList<>();
        list.add(new CustomRoleData("none", "None", "", 0xFFAAAAAA, true));
        list.add(new CustomRoleData("tank", "Tank", "TNK", 0xFF55AAFF, true));
        list.add(new CustomRoleData("warrior", "Warrior", "WAR", 0xFFFF6655, true));
        list.add(new CustomRoleData("rogue", "Rogue", "ROG", 0xFFCC88FF, true));
        list.add(new CustomRoleData("archer", "Archer", "ARC", 0xFF66DD66, true));
        list.add(new CustomRoleData("mage", "Mage", "MAG", 0xFF55FFFF, true));
        list.add(new CustomRoleData("support", "Support", "SUP", 0xFFFFDD55, true));
        return list;
    }
}
