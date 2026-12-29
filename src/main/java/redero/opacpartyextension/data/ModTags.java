package redero.opacpartyextension.data;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import redero.opacpartyextension.OPaCPartyExtension;

public final class ModTags {
    public static final TagKey<EntityType<?>> COMBAT_TRIGGERS = TagKey.create(
            Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(OPaCPartyExtension.MOD_ID, "combat_triggers")
    );
    public static final TagKey<EntityType<?>> COMBAT_IGNORE = TagKey.create(
            Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(OPaCPartyExtension.MOD_ID, "combat_ignore")
    );

    private ModTags() {}
}
