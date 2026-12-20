package com.kasper.mobsenses.server;

import com.kasper.mobsenses.AdminCommands;
import com.kasper.mobsenses.MobSenses;
import com.kasper.mobsenses.Reply;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * {@code /mobsenses} on Minecraft 26.4+ (Fabric, Forge, NeoForge).
 * Uses {@link StringArgument}, {@link SuggestionProviders#serverOnly}, and
 * {@link Commands#hasPermission} required by {@code CommandBox} / {@code SuggestionBox}.
 */
public final class MobSensesCommand {

    private MobSensesCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(AdminCommands.NAME)
                .executes(ctx -> {
                    CommandSourceStack source = ctx.getSource();
                    if (AdminPermission.isAdmin(source)) {
                        return run(ctx, "");
                    }
                    if (isLocalSingleplayerHost(source)) {
                        return run(ctx, "hud");
                    }
                    return 0;
                })
                .then(Commands.literal("hud")
                        .executes(ctx -> runHud(ctx, "hud"))
                        .then(Commands.argument("hudArgs", StringArgument.greedyString())
                                .suggests(SuggestionProviders.serverOnly((server, ctx, b) ->
                                        suggestPrefixed(server, ctx.getSource(), b, "hud ")))
                                .executes(ctx -> runHud(ctx, "hud " + StringArgument.getString(ctx, "hudArgs")))))
                .then(Commands.argument("args", StringArgument.greedyString())
                        .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                        .suggests(SuggestionProviders.serverOnly((server, ctx, b) ->
                                suggestPrefixed(server, ctx.getSource(), b, "")))
                        .executes(ctx -> run(ctx, StringArgument.getString(ctx, "args")))));
    }

    private static int runHud(CommandContext<CommandSourceStack> ctx, String args) {
        CommandSourceStack source = ctx.getSource();
        if (!AdminPermission.isAdmin(source) && !isLocalSingleplayerHost(source)) {
            return 0;
        }
        return run(ctx, args);
    }

    private static boolean isLocalSingleplayerHost(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        if (server == null || server.isDedicatedServer()) {
            return false;
        }
        if (!(source.getEntity() instanceof ServerPlayer)) {
            return false;
        }
        ServerPlayer player = (ServerPlayer) source.getEntity();
        UUID localId = MobSenses.localPlayerId();
        return localId == null || localId.equals(player.getUUID());
    }

    private static int run(CommandContext<CommandSourceStack> ctx, String args) {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer player = source.getEntity() instanceof ServerPlayer ? (ServerPlayer) source.getEntity() : null;
        Reply reply = AdminCommands.execute(args, context(source.getServer(), player, source.getLevel()));
        boolean isPlayer = player != null;
        for (Reply.Line line : reply.lines()) {
            Component text = isPlayer
                    ? ReplyComponents.render(line)
                    : Worlds.literal(line.text()).withStyle(color(line.kind()));
            Worlds.sendSuccess(source, text);
        }
        if (!reply.refused()) {
            ServerBridge.markDirty();
        }
        return reply.refused() ? 0 : 1;
    }

    private static CompletableFuture<Suggestions> suggestPrefixed(
            MinecraftServer server, SuggestionContext source, SuggestionsBuilder builder, String prefix) {
        String typed = builder.getRemaining();
        SuggestionsBuilder word = builder.createOffset(builder.getStart() + typed.lastIndexOf(' ') + 1);
        ServerPlayer player = source != null && source.entity() instanceof ServerPlayer sp ? sp : null;
        ServerLevel level = source != null && source.level() instanceof ServerLevel sl ? sl : null;
        for (String s : AdminCommands.suggestions(prefix + typed, context(server, player, level))) {
            word.suggest(s);
        }
        return word.buildFuture();
    }

    private static AdminCommands.Context context(MinecraftServer server, ServerPlayer player, ServerLevel level) {
        String language = player == null ? "" : PlayerLanguage.of(player);
        String world = (player == null || level == null) ? null : Worlds.id(level);
        List<String> worlds = server == null ? java.util.Collections.emptyList() : Worlds.ids(server);
        boolean dedicated = server != null && server.isDedicatedServer();
        return new AdminCommands.Context() {
            @Override
            public String language() {
                return language;
            }

            @Override
            public String world() {
                return world;
            }

            @Override
            public List<String> worlds() {
                return worlds;
            }

            @Override
            public boolean isDedicatedServer() {
                return dedicated;
            }
        };
    }

    public static ChatFormatting color(Reply.Kind kind) {
        switch (kind) {
            case TITLE:
                return ChatFormatting.GOLD;
            case DONE:
                return ChatFormatting.GREEN;
            case ERROR:
                return ChatFormatting.RED;
            case HINT:
                return ChatFormatting.GRAY;
            default:
                return ChatFormatting.WHITE;
        }
    }
}
