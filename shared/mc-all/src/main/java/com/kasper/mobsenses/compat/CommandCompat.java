package com.kasper.mobsenses.compat;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * Brigadier argument and client-suggestion adapters for Minecraft 1.16.5 - 26.3.
 * Overridden in {@code shared/mc-26.4} where {@code SuggestionBox} requires
 * {@code SerializableArgument} and {@code CustomSuggestion}.
 */
public final class CommandCompat {

    private CommandCompat() {
    }

    public static ArgumentType<String> greedyString() {
        return StringArgumentType.greedyString();
    }

    public static String getString(CommandContext<?> ctx, String name) {
        return StringArgumentType.getString(ctx, name);
    }

    public static <S> SuggestionProvider<S> clientSuggestions(
            Function<SuggestionsBuilder, CompletableFuture<Suggestions>> provider) {
        return (ctx, builder) -> provider.apply(builder);
    }
}
