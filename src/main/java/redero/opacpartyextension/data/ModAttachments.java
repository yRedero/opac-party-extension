package redero.opacpartyextension.data;

import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import redero.opacpartyextension.OPaCPartyExtension;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, OPaCPartyExtension.MOD_ID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<String>> PLAYER_ROLE =
            ATTACHMENTS.register("player_role", () ->
                    AttachmentType.builder(() -> PartyRole.NONE.id())
                            .serialize(Codec.STRING)
                            .copyOnDeath()
                            .build()
            );

    private static final Codec<Set<ResourceLocation>> DIMENSION_SET_CODEC =
            ResourceLocation.CODEC.listOf().xmap(HashSet::new, ArrayList::new);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Set<ResourceLocation>>> VISITED_DIMENSIONS =
            ATTACHMENTS.register("visited_dimensions", () ->
                    AttachmentType.builder(() -> (Set<ResourceLocation>) new HashSet<ResourceLocation>(List.of(
                                    ResourceLocation.withDefaultNamespace("overworld"))))
                            .serialize(DIMENSION_SET_CODEC)
                            .copyOnDeath()
                            .build()
            );

    private ModAttachments() {}
}
