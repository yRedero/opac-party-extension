package redero.opacpartyextension.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import redero.opacpartyextension.data.PartyRole;

public final class ModCommands {
    private ModCommands() {}

    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();

        d.register(Commands.literal("ptp")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(ctx -> {
                            ServerPlayer sender = ctx.getSource().getPlayerOrException();
                            ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
                            TeleportManager.sendRequest(sender, target.getUUID(), false);
                            return 1;
                        })));

        d.register(Commands.literal("ptphere")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(ctx -> {
                            ServerPlayer sender = ctx.getSource().getPlayerOrException();
                            ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
                            TeleportManager.sendRequest(sender, target.getUUID(), true);
                            return 1;
                        })));

        d.register(Commands.literal("ptpaccept")
                .executes(ctx -> {
                    TeleportManager.accept(ctx.getSource().getPlayerOrException());
                    return 1;
                }));

        d.register(Commands.literal("ptpdeny")
                .executes(ctx -> {
                    TeleportManager.deny(ctx.getSource().getPlayerOrException());
                    return 1;
                }));

        d.register(Commands.literal("ptpcancel")
                .executes(ctx -> {
                    TeleportManager.cancelCast(ctx.getSource().getPlayerOrException(), "cancelled by you.");
                    return 1;
                }));

        d.register(Commands.literal("pv")
                .then(Commands.argument("option", IntegerArgumentType.integer(0, 3))
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            PollManager.voteCurrent(player, IntegerArgumentType.getInteger(ctx, "option"));
                            return 1;
                        })));

        d.register(Commands.literal("prole")
                .then(Commands.argument("role", StringArgumentType.word())
                        .executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            PartyRole role = PartyRole.fromId(StringArgumentType.getString(ctx, "role"));
                            StatusManager.setRole(player, role);
                            player.sendSystemMessage(Component.literal("[Party] Role set to: ")
                                    .append(Component.translatable(role.translationKey()))
                                    .withStyle(ChatFormatting.AQUA));
                            return 1;
                        })));
    }
}
