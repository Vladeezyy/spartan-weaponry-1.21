package com.oblivioussp.spartanweaponry.command;

import java.util.Arrays;
import java.util.Collection;
import java.util.concurrent.CompletableFuture;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import com.oblivioussp.spartanweaponry.api.OilEffects;
import com.oblivioussp.spartanweaponry.api.oil.OilEffect;


/** 26.4: argument types are entries of the command argument registry, Brigadier gets a wrapper (oil()). */
public class OilArgument implements SerializableArgument.ContextFree<OilInput> 
{
	public static final OilArgument INSTANCE = new OilArgument();
	public static final SerializableArgument.Type<OilArgument> TYPE = SerializableArgument.singletonType(INSTANCE);
	private static final Collection<String> EXAMPLES = Arrays.asList("spartanweaponry:undead");
	
	public static ArgumentType<OilInput> oil()
	{
		return INSTANCE.toBrigadier();
	}

	@Override
	public SerializableArgument.Type<OilArgument> type()
	{
		return TYPE;
	}

	@Override
	public OilInput parse(StringReader reader) throws CommandSyntaxException 
	{
		OilParser parser = new OilParser(reader).parse();
		return new OilInput(parser.getEffect());
	}
	
	public static <S> OilInput getOil(CommandContext<S> context, String string)
	{
		return context.getArgument(string, OilInput.class);
	}
	
	@Override
	public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) 
	{
		StringReader reader = new StringReader(builder.getInput());
		reader.setCursor(builder.getStart());
		OilParser parser = new OilParser(reader);
		
		try
		{
			parser.parse();
		}
		catch(CommandSyntaxException e) {}
		
		return parser.fillSuggestions(builder, OilEffects.OIL_REGISTRY);
	}

	@Override
	public Collection<String> getExamples()
	{
		return EXAMPLES;
	}
}
