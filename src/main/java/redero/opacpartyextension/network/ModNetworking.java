package redero.opacpartyextension.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import redero.opacpartyextension.OPaCPartyExtension;
import redero.opacpartyextension.client.ClientPacketHandlers;
import redero.opacpartyextension.data.CustomRoleData;
import redero.opacpartyextension.server.MarkerManager;
import redero.opacpartyextension.server.PollManager;
import redero.opacpartyextension.server.RoleManager;
import redero.opacpartyextension.server.StatusManager;
import redero.opacpartyextension.server.TeleportManager;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class ModNetworking {
    private ModNetworking() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar reg = event.registrar(OPaCPartyExtension.MOD_ID).versioned("1");

        // S2C
        reg.playToClient(SyncPartyStatusPayload.TYPE, SyncPartyStatusPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientPacketHandlers.handleStatuses(payload.statuses())));

        reg.playToClient(SyncMarkersPayload.TYPE, SyncMarkersPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientPacketHandlers.handleMarkers(payload.markers())));

        reg.playToClient(SyncPollPayload.TYPE, SyncPollPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientPacketHandlers.handlePoll(payload.present(), payload.poll())));

        reg.playToClient(SyncTpConfigPayload.TYPE, SyncTpConfigPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientPacketHandlers.handleTpPricing(payload.pricing())));

        reg.playToClient(SyncRolesPayload.TYPE, SyncRolesPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientPacketHandlers.handleRoles(payload.roles())));

        reg.playToClient(TeleportAnimPayload.TYPE, TeleportAnimPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> ClientPacketHandlers.handleTeleportAnim(
                        payload.playerId(), payload.phase(), payload.durationTicks(),
                        payload.x(), payload.y(), payload.z())));

        // C2S
        reg.playToServer(RequestTeleportPayload.TYPE, RequestTeleportPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer player) {
                        TeleportManager.sendRequest(player, payload.targetId(), payload.isInvite());
                    }
                }));

        reg.playToServer(SetRolePayload.TYPE, SetRolePayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer player) {
                        StatusManager.setRoleId(player, payload.roleId());
                    }
                }));

        reg.playToServer(CreateCustomRolePayload.TYPE, CreateCustomRolePayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer player && player.getServer() != null) {
                        RoleManager.createCustomRole(player.getServer(), payload.name(), payload.abbreviation(), payload.color());
                    }
                }));

        reg.playToServer(DeleteCustomRolePayload.TYPE, DeleteCustomRolePayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer player && player.getServer() != null) {
                        RoleManager.deleteCustomRole(player.getServer(), payload.roleId());
                    }
                }));

        reg.playToServer(MarkLocationPayload.TYPE, MarkLocationPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer player) {
                        MarkerManager.addMarker(player, payload.dimension(), payload.x(), payload.y(), payload.z(), payload.label());
                    }
                }));

        reg.playToServer(ClearMarkersPayload.TYPE, ClearMarkersPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer player) {
                        MarkerManager.clearPlayerMarkers(player);
                    }
                }));

        reg.playToServer(SendLocationPayload.TYPE, SendLocationPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer player) {
                        MarkerManager.sendCurrentLocation(player);
                    }
                }));

        reg.playToServer(StartPollPayload.TYPE, StartPollPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer player) {
                        PollManager.startPoll(player, payload.question(), payload.options());
                    }
                }));

        reg.playToServer(VotePollPayload.TYPE, VotePollPayload.STREAM_CODEC, (payload, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer player) {
                        PollManager.vote(player, payload.pollId(), payload.optionIndex());
                    }
                }));
    }

    // --- S2C Payloads ---

    public record SyncPartyStatusPayload(List<PartyMemberStatusData> statuses) implements CustomPacketPayload {
        public static final Type<SyncPartyStatusPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(OPaCPartyExtension.MOD_ID, "sync_party_status"));
        public static final StreamCodec<FriendlyByteBuf, SyncPartyStatusPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public SyncPartyStatusPayload decode(FriendlyByteBuf buf) {
                int n = buf.readVarInt();
                List<PartyMemberStatusData> list = new ArrayList<>(n);
                for (int i = 0; i < n; i++) list.add(PartyMemberStatusData.STREAM_CODEC.decode(buf));
                return new SyncPartyStatusPayload(list);
            }

            @Override
            public void encode(FriendlyByteBuf buf, SyncPartyStatusPayload p) {
                buf.writeVarInt(p.statuses().size());
                for (PartyMemberStatusData d : p.statuses()) PartyMemberStatusData.STREAM_CODEC.encode(buf, d);
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SyncMarkersPayload(List<SharedMarkerData> markers) implements CustomPacketPayload {
        public static final Type<SyncMarkersPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(OPaCPartyExtension.MOD_ID, "sync_markers"));
        public static final StreamCodec<FriendlyByteBuf, SyncMarkersPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public SyncMarkersPayload decode(FriendlyByteBuf buf) {
                int n = buf.readVarInt();
                List<SharedMarkerData> list = new ArrayList<>(n);
                for (int i = 0; i < n; i++) list.add(SharedMarkerData.STREAM_CODEC.decode(buf));
                return new SyncMarkersPayload(list);
            }

            @Override
            public void encode(FriendlyByteBuf buf, SyncMarkersPayload p) {
                buf.writeVarInt(p.markers().size());
                for (SharedMarkerData d : p.markers()) SharedMarkerData.STREAM_CODEC.encode(buf, d);
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SyncPollPayload(boolean present, PartyPollData poll) implements CustomPacketPayload {
        public static final Type<SyncPollPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(OPaCPartyExtension.MOD_ID, "sync_poll"));
        public static final StreamCodec<FriendlyByteBuf, SyncPollPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public SyncPollPayload decode(FriendlyByteBuf buf) {
                boolean present = buf.readBoolean();
                PartyPollData data = present ? PartyPollData.STREAM_CODEC.decode(buf) : null;
                return new SyncPollPayload(present, data);
            }

            @Override
            public void encode(FriendlyByteBuf buf, SyncPollPayload p) {
                buf.writeBoolean(p.present() && p.poll() != null);
                if (p.present() && p.poll() != null) {
                    PartyPollData.STREAM_CODEC.encode(buf, p.poll());
                }
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SyncTpConfigPayload(TpPricingSnapshot pricing) implements CustomPacketPayload {
        public static final Type<SyncTpConfigPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(OPaCPartyExtension.MOD_ID, "sync_tp_config"));
        public static final StreamCodec<FriendlyByteBuf, SyncTpConfigPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public SyncTpConfigPayload decode(FriendlyByteBuf buf) {
                return new SyncTpConfigPayload(TpPricingSnapshot.STREAM_CODEC.decode(buf));
            }

            @Override
            public void encode(FriendlyByteBuf buf, SyncTpConfigPayload p) {
                TpPricingSnapshot.STREAM_CODEC.encode(buf, p.pricing());
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SyncRolesPayload(List<CustomRoleData> roles) implements CustomPacketPayload {
        public static final Type<SyncRolesPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(OPaCPartyExtension.MOD_ID, "sync_roles"));
        public static final StreamCodec<FriendlyByteBuf, SyncRolesPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public SyncRolesPayload decode(FriendlyByteBuf buf) {
                int n = buf.readVarInt();
                List<CustomRoleData> list = new ArrayList<>(n);
                for (int i = 0; i < n; i++) list.add(CustomRoleData.STREAM_CODEC.decode(buf));
                return new SyncRolesPayload(list);
            }

            @Override
            public void encode(FriendlyByteBuf buf, SyncRolesPayload p) {
                buf.writeVarInt(p.roles().size());
                for (CustomRoleData r : p.roles()) CustomRoleData.STREAM_CODEC.encode(buf, r);
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record TeleportAnimPayload(UUID playerId, byte phase, int durationTicks, double x, double y, double z)
            implements CustomPacketPayload {
        public static final Type<TeleportAnimPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(OPaCPartyExtension.MOD_ID, "teleport_anim"));
        public static final StreamCodec<FriendlyByteBuf, TeleportAnimPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public TeleportAnimPayload decode(FriendlyByteBuf buf) {
                return new TeleportAnimPayload(
                        buf.readUUID(), buf.readByte(), buf.readVarInt(),
                        buf.readDouble(), buf.readDouble(), buf.readDouble());
            }

            @Override
            public void encode(FriendlyByteBuf buf, TeleportAnimPayload p) {
                buf.writeUUID(p.playerId());
                buf.writeByte(p.phase());
                buf.writeVarInt(p.durationTicks());
                buf.writeDouble(p.x());
                buf.writeDouble(p.y());
                buf.writeDouble(p.z());
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record CreateCustomRolePayload(String name, String abbreviation, int color) implements CustomPacketPayload {
        public static final Type<CreateCustomRolePayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(OPaCPartyExtension.MOD_ID, "create_custom_role"));
        public static final StreamCodec<FriendlyByteBuf, CreateCustomRolePayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public CreateCustomRolePayload decode(FriendlyByteBuf buf) {
                return new CreateCustomRolePayload(buf.readUtf(32), buf.readUtf(3), buf.readInt());
            }

            @Override
            public void encode(FriendlyByteBuf buf, CreateCustomRolePayload p) {
                buf.writeUtf(p.name(), 32);
                buf.writeUtf(CustomRoleData.truncateAbbr(p.abbreviation()), 3);
                buf.writeInt(p.color());
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record DeleteCustomRolePayload(String roleId) implements CustomPacketPayload {
        public static final Type<DeleteCustomRolePayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(OPaCPartyExtension.MOD_ID, "delete_custom_role"));
        public static final StreamCodec<FriendlyByteBuf, DeleteCustomRolePayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public DeleteCustomRolePayload decode(FriendlyByteBuf buf) {
                return new DeleteCustomRolePayload(buf.readUtf(32));
            }

            @Override
            public void encode(FriendlyByteBuf buf, DeleteCustomRolePayload p) {
                buf.writeUtf(p.roleId(), 32);
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // --- C2S Payloads ---

    public record RequestTeleportPayload(UUID targetId, boolean isInvite) implements CustomPacketPayload {
        public static final Type<RequestTeleportPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(OPaCPartyExtension.MOD_ID, "request_teleport"));
        public static final StreamCodec<FriendlyByteBuf, RequestTeleportPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public RequestTeleportPayload decode(FriendlyByteBuf buf) {
                return new RequestTeleportPayload(buf.readUUID(), buf.readBoolean());
            }

            @Override
            public void encode(FriendlyByteBuf buf, RequestTeleportPayload p) {
                buf.writeUUID(p.targetId());
                buf.writeBoolean(p.isInvite());
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SetRolePayload(String roleId) implements CustomPacketPayload {
        public static final Type<SetRolePayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(OPaCPartyExtension.MOD_ID, "set_role"));
        public static final StreamCodec<FriendlyByteBuf, SetRolePayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public SetRolePayload decode(FriendlyByteBuf buf) {
                return new SetRolePayload(buf.readUtf(32));
            }

            @Override
            public void encode(FriendlyByteBuf buf, SetRolePayload p) {
                buf.writeUtf(p.roleId(), 32);
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record MarkLocationPayload(ResourceLocation dimension, int x, int y, int z, String label)
            implements CustomPacketPayload {
        public static final Type<MarkLocationPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(OPaCPartyExtension.MOD_ID, "mark_location"));
        public static final StreamCodec<FriendlyByteBuf, MarkLocationPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public MarkLocationPayload decode(FriendlyByteBuf buf) {
                return new MarkLocationPayload(buf.readResourceLocation(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readUtf(64));
            }

            @Override
            public void encode(FriendlyByteBuf buf, MarkLocationPayload p) {
                buf.writeResourceLocation(p.dimension());
                buf.writeInt(p.x());
                buf.writeInt(p.y());
                buf.writeInt(p.z());
                buf.writeUtf(p.label(), 64);
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ClearMarkersPayload() implements CustomPacketPayload {
        public static final Type<ClearMarkersPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(OPaCPartyExtension.MOD_ID, "clear_markers"));
        public static final StreamCodec<FriendlyByteBuf, ClearMarkersPayload> STREAM_CODEC =
                StreamCodec.unit(new ClearMarkersPayload());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SendLocationPayload() implements CustomPacketPayload {
        public static final Type<SendLocationPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(OPaCPartyExtension.MOD_ID, "send_location"));
        public static final StreamCodec<FriendlyByteBuf, SendLocationPayload> STREAM_CODEC =
                StreamCodec.unit(new SendLocationPayload());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record StartPollPayload(String question, List<String> options) implements CustomPacketPayload {
        public static final Type<StartPollPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(OPaCPartyExtension.MOD_ID, "start_poll"));
        public static final StreamCodec<FriendlyByteBuf, StartPollPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public StartPollPayload decode(FriendlyByteBuf buf) {
                String q = buf.readUtf(128);
                int n = Math.min(buf.readVarInt(), 4);
                List<String> opts = new ArrayList<>(n);
                for (int i = 0; i < n; i++) opts.add(buf.readUtf(64));
                return new StartPollPayload(q, opts);
            }

            @Override
            public void encode(FriendlyByteBuf buf, StartPollPayload p) {
                buf.writeUtf(p.question(), 128);
                int n = Math.min(p.options().size(), 4);
                buf.writeVarInt(n);
                for (int i = 0; i < n; i++) buf.writeUtf(p.options().get(i), 64);
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record VotePollPayload(UUID pollId, int optionIndex) implements CustomPacketPayload {
        public static final Type<VotePollPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(OPaCPartyExtension.MOD_ID, "vote_poll"));
        public static final StreamCodec<FriendlyByteBuf, VotePollPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public VotePollPayload decode(FriendlyByteBuf buf) {
                return new VotePollPayload(buf.readUUID(), buf.readVarInt());
            }

            @Override
            public void encode(FriendlyByteBuf buf, VotePollPayload p) {
                buf.writeUUID(p.pollId());
                buf.writeVarInt(p.optionIndex());
            }
        };

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
