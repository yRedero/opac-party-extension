package redero.opacpartyextension.data;

public enum PartyRole {
    NONE("none", "opac_party_extension.role.none", 0xFFAAAAAA),
    TANK("tank", "opac_party_extension.role.tank", 0xFF55AAFF),
    WARRIOR("warrior", "opac_party_extension.role.warrior", 0xFFFF6655),
    ROGUE("rogue", "opac_party_extension.role.rogue", 0xFFCC88FF),
    ARCHER("archer", "opac_party_extension.role.archer", 0xFF66DD66),
    MAGE("mage", "opac_party_extension.role.mage", 0xFF55FFFF),
    SUPPORT("support", "opac_party_extension.role.support", 0xFFFFDD55);

    private final String id;
    private final String translationKey;
    private final int color;

    PartyRole(String id, String translationKey, int color) {
        this.id = id;
        this.translationKey = translationKey;
        this.color = color;
    }

    public String id() {
        return id;
    }

    public String translationKey() {
        return translationKey;
    }

    public int color() {
        return color;
    }

    public PartyRole next() {
        PartyRole[] values = values();
        return values[(this.ordinal() + 1) % values.length];
    }

    public static PartyRole fromId(String id) {
        if (id == null) return NONE;
        for (PartyRole role : values()) {
            if (role.id.equalsIgnoreCase(id)) return role;
        }
        return NONE;
    }
}
