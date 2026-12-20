package com.kasper.mobsenses.compat;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SerializableCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestLiteralString;
import net.minecraft.commands.suggestions.SuggestionContext;

import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * Brigadier argument and client-suggestion adapters for Minecraft 26.4+,
 * where {@code SuggestionBox} requires {@code SerializableArgument} and {@code CustomSuggestion}.
 */
public final class CommandCompat {

    private CommandCompat() {
    }

    public static ArgumentType<String> greedyString() {
        return StringArgument.greedyString();
    }

    public static String getString(CommandContext<?> ctx, String name) {
        return StringArgument.getString(ctx, name);
    }

    public static <S> SuggestionProvider<S> clientSuggestions(
            Function<SuggestionsBuilder, CompletableFuture<Suggestions>> provider) {
        return new SerializableCustomSuggestion() {
            @Override
            public CompletableFuture<Suggestions> generate(
                    CommandContext<? extends SuggestionContext> ctx, SuggestionsBuilder builder) {
                return provider.apply(builder);
            }

            @Override
            public Type<? extends SerializableCustomSuggestion> type() {
                return SuggestLiteralString.TYPE;
            }
        }.toBrigadier();
    }
}
