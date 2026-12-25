package com.oblivioussp.spartanweaponry.loot;

import com.mojang.serialization.MapCodec;

import org.jspecify.annotations.Nullable;

import com.oblivioussp.spartanweaponry.util.Config;

import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public class ConfigLootCondition implements LootItemCondition 
{
	public static final ConfigLootCondition INSTANCE = new ConfigLootCondition();
	/** {"condition": "spartanweaponry:new_heads_enabled"} */
	public static final MapCodec<ConfigLootCondition> CODEC = MapCodec.unit(INSTANCE);
	
	protected ConfigLootCondition() {}
	
	@Override
	public boolean test(LootContext t) 
	{
		return !Config.INSTANCE.disableNewHeadDrops.get();
	}

	/** 26.4: not known when the data is validated, the config can change later */
	@Override
	public @Nullable Boolean constantValue(LootItemCondition.ConstantConditionEvaluationContext context)
	{
		return null;
	}

	@Override
	public void validate(ValidationContext context) {}

	@Override
	public MapCodec<ConfigLootCondition> codec()
	{
		return CODEC;
	}
	
	public static LootItemCondition.Builder builder()
	{
		return () -> INSTANCE;
	}
}
