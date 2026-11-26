package com.oblivioussp.spartanweaponry.port;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import org.lwjgl.glfw.GLFW;

import com.google.gson.JsonPrimitive;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.JsonOps;
import com.oblivioussp.spartanweaponry.ModSpartanWeaponry;
import com.oblivioussp.spartanweaponry.init.ModItems;
import com.oblivioussp.spartanweaponry.util.Log;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The Overgeared compatibility check ({@code -Dspartanweaponry.overgeared=true}, dev runs only): with Overgeared the
 * metal weapons are forged on its smithing anvil (resourcepacks/overgeared), a forging quality changes their damage,
 * attack speed and durability; without it every recipe is the crafting one. Logs {@code [og] CHECK}, saves
 * {@code run/screenshots/og_*.png}, quits. Overgeared is reached by reflection: the mod does not depend on it.
 */
public class OvergearedScene
{
	private static final boolean ENABLED = System.getProperty("spartanweaponry.overgeared") != null;
	private static final String LANG = System.getProperty("spartanweaponry.scene.lang", "en_us");
	private static final String WORLD = "sw_overgeared";
	private static final List<Pair<Integer, Consumer<Minecraft>>> STEPS = new ArrayList<>();
	private static boolean opened;
	private static int tick;
	private static int failures;
	private static boolean overgeared;
	private static BlockPos anvilPos;
	private static String lastScreen = "";

	static
	{
		at(40, mc -> server(mc, OvergearedScene::setup));
		at(50, mc -> server(mc, OvergearedScene::recipes));
		at(60, mc -> server(mc, p -> { if(overgeared) quality(p); }));
		at(70, mc -> server(mc, p -> { if(overgeared) placeAnvil(p); }));
		// The client needs the anvil's block entity before its screen opens (Overgeared's screen reads it)
		at(110, mc -> server(mc, p -> { if(overgeared) anvil(p); }));
		at(150, mc -> { if(overgeared) { mc.options.hideGui = false; shot(mc, "anvil"); } });
		at(155, mc -> { mc.setScreen(null); server(mc, p -> { if(overgeared) forge(p); }); });
		// Tooltips two at a time: weapons with a forging quality, then blueprints of our weapon types
		for(int pair = 0; pair < 3; pair++)
		{
			int from = pair * 2;
			at(165 + pair * 20, mc -> { if(overgeared) mc.setScreen(new TooltipScreen(tooltipStacks().subList(from, from + 2))); });
			at(180 + pair * 20, mc -> { if(overgeared) shot(mc, "tooltip_" + LANG + "_" + (from / 2 + 1)); });
		}
		at(230, mc -> {
			Log.info("[og] DONE, overgeared " + overgeared + ", failed checks: " + failures);
			mc.stop();
		});
	}

	private static void at(int t, Consumer<Minecraft> action)
	{
		STEPS.add(Pair.of(t, action));
	}

	// The loader modules call this after every client tick (port/*SceneHooks)
	public static void onTick()
	{
		if(!ENABLED)
			return;
		Minecraft mc = Minecraft.getInstance();
		String screen = mc.screen == null ? "none" : mc.screen.getClass().getName();
		if(!screen.equals(lastScreen))
		{
			lastScreen = screen;
			Log.info("[og] screen " + screen);
		}
		if(!opened && mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen)
		{
			mc.options.onboardAccessibility = false;
			mc.options.save();
			mc.setScreen(new TitleScreen());
			return;
		}
		if(!opened && mc.getOverlay() != null)
			return;
		if(!opened && mc.screen instanceof TitleScreen)
		{
			if(!mc.options.languageCode.equals(LANG))
			{
				mc.options.languageCode = LANG;
				mc.getLanguageManager().setSelected(LANG);
				mc.options.save();
				mc.reloadResourcePacks();
				return;
			}
			opened = true;
			GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1600, 900);
			LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
			mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(1234L, false, false), WorldPresets::createNormalWorldDimensions, new TitleScreen());
			return;
		}
		if(mc.player == null || mc.getSingleplayerServer() == null)
			return;
		mc.options.pauseOnLostFocus = false;
		mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
		mc.getToasts().clear();
		if(mc.screen instanceof PauseScreen)
			mc.setScreen(null);
		tick++;
		for(Pair<Integer, Consumer<Minecraft>> step : STEPS)
		{
			if(step.getFirst() == tick)
			{
				try
				{
					step.getSecond().accept(mc);
				}
				catch(RuntimeException e)
				{
					check("step at tick " + tick + " ran", false, e);
					Log.error(e);
				}
			}
		}
	}

	private static void server(Minecraft mc, Consumer<ServerPlayer> action)
	{
		MinecraftServer server = mc.getSingleplayerServer();
		server.execute(() ->
		{
			try
			{
				action.accept(server.getPlayerList().getPlayer(mc.player.getUUID()));
			}
			catch(RuntimeException e)
			{
				check("server step ran", false, e);
				Log.error(e);
			}
		});
	}

	private static void check(String name, boolean ok, Object detail)
	{
		if(!ok)
			failures++;
		Log.info("[og] CHECK " + (ok ? "OK   " : "FAIL ") + name + " (" + detail + ")");
	}

	private static void shot(Minecraft mc, String name)
	{
		Screenshot.grab(mc.gameDirectory, "og_" + name + ".png", mc.getMainRenderTarget(), c -> Log.info("[og] " + c.getString()));
	}

	private static void setup(ServerPlayer player)
	{
		MinecraftServer server = player.getServer();
		server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
		server.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
		player.serverLevel().setDayTime(6000);
		overgeared = BuiltInRegistries.RECIPE_TYPE.containsKey(og("forging"));
		check("Overgeared loaded as expected", overgeared == Boolean.getBoolean("spartanweaponry.overgeared.expected"), overgeared);
		boolean pack = server.getPackRepository().getSelectedIds().stream().anyMatch(id -> id.contains(ModSpartanWeaponry.ID) && id.contains("overgeared"));
		check("our Overgeared pack enabled only with Overgeared", pack == overgeared, server.getPackRepository().getSelectedIds());
	}

	// ---------------------------------------------------------------------------------------------------- recipes

	private static Optional<RecipeHolder<?>> recipe(ServerPlayer player, String path)
	{
		return player.getServer().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(ModSpartanWeaponry.ID, path));
	}

	private static String type(ServerPlayer player, String path)
	{
		return recipe(player, path).map(h -> BuiltInRegistries.RECIPE_SERIALIZER.getKey(h.value().getSerializer()).toString()).orElse("none");
	}

	private static void recipes(ServerPlayer player)
	{
		String forged = overgeared ? "overgeared:forging" : "minecraft:crafting_shaped";
		for(String path : List.of("iron_longsword", "golden_katana", "copper_throwing_knife", "iron_halberd", "steel_greatsword"))
		{
			// Steel exists only with Overgeared (or another mod with steel)
			String expected = path.startsWith("steel") && !overgeared ? "none" : forged;
			check(path + " is " + expected, type(player, path).equals(expected), type(player, path));
		}
		String diamond = overgeared ? "minecraft:smithing_transform" : "minecraft:crafting_shaped";
		check("diamond_longsword is " + diamond, type(player, "diamond_longsword").equals(diamond), type(player, "diamond_longsword"));
		if(overgeared)
		{
			Recipe<?> r = recipe(player, "diamond_longsword").get().value();
			boolean fromSteel = r instanceof SmithingTransformRecipe s && s.isBaseIngredient(new ItemStack(ModItems.LONGSWORDS.steel.get()))
					&& s.isTemplateIngredient(new ItemStack(item(og("diamond_upgrade_smithing_template"))));
			check("diamond longsword = steel longsword + Overgeared's diamond template", fromSteel, r);
		}
		for(String path : List.of("wooden_longsword", "stone_longsword", "iron_longbow", "iron_heavy_crossbow", "studded_club"))
			check(path + " stays crafted", type(player, path).equals("minecraft:crafting_shaped"), type(player, path));
		check("netherite_longsword_smithing stays", type(player, "netherite_longsword_smithing").equals("minecraft:smithing_transform"), type(player, "netherite_longsword_smithing"));
		if(overgeared)
		{
			long ours = player.getServer().getRecipeManager().getRecipes().stream()
					.filter(h -> BuiltInRegistries.RECIPE_SERIALIZER.getKey(h.value().getSerializer()).equals(og("forging")) && h.id().getNamespace().equals(ModSpartanWeaponry.ID)).count();
			// 22 weapon types of iron, copper, gold and steel (other metals need a mod that adds them)
			check("forging recipes of ours", ours == 88, ours);
			try
			{
				Class<?> registry = Class.forName("net.stirdrem.overgeared.item.ToolTypeRegistry");
				Optional<?> type = (Optional<?>)registry.getMethod("byId", String.class).invoke(null, "longsword");
				check("blueprint type longsword registered", type.isPresent(), type);
			}
			catch(ReflectiveOperationException e)
			{
				check("blueprint types readable", false, e);
			}
		}
	}

	// ---------------------------------------------------------------------------------------------------- quality

	private static ResourceLocation og(String path)
	{
		return ResourceLocation.fromNamespaceAndPath("overgeared", path);
	}

	private static Item item(ResourceLocation id)
	{
		return BuiltInRegistries.ITEM.get(id);
	}

	@SuppressWarnings("unchecked")
	private static ItemStack withQuality(Item item, String quality)
	{
		ItemStack stack = new ItemStack(item);
		DataComponentType<Object> type = (DataComponentType<Object>)BuiltInRegistries.DATA_COMPONENT_TYPE.get(og("forging_quality"));
		Object value = type.codecOrThrow().parse(JsonOps.INSTANCE, new JsonPrimitive(quality)).result()
				.or(() -> type.codecOrThrow().parse(JsonOps.INSTANCE, new JsonPrimitive(quality.toUpperCase())).result()).orElseThrow();
		stack.set(type, value);
		return stack;
	}

	/** The attack damage a player has with the stack in the main hand (base 1). */
	private static double damage(ItemStack stack)
	{
		double[] sum = { 1.0 };
		stack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
			if(attribute.value() == Attributes.ATTACK_DAMAGE.value() && modifier.operation() == AttributeModifier.Operation.ADD_VALUE)
				sum[0] += modifier.amount();
		});
		return sum[0];
	}

	private static double speed(ItemStack stack)
	{
		double[] sum = { 4.0 };
		stack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
			if(attribute.value() == Attributes.ATTACK_SPEED.value() && modifier.operation() == AttributeModifier.Operation.ADD_VALUE)
				sum[0] += modifier.amount();
		});
		return sum[0];
	}

	private static void quality(ServerPlayer player)
	{
		for(Item item : List.of(ModItems.LONGSWORDS.iron.get(), ModItems.GREATSWORDS.gold.get(), ModItems.THROWING_KNIVES.iron.get(), ModItems.JAVELINS.copper.get()))
		{
			String name = BuiltInRegistries.ITEM.getKey(item).getPath();
			ItemStack plain = new ItemStack(item);
			ItemStack master = withQuality(item, "master");
			ItemStack poor = withQuality(item, "poor");
			check(name + " master: +3 damage", Math.abs(damage(master) - damage(plain) - 3.0) < 1e-6, damage(plain) + " -> " + damage(master));
			check(name + " poor: -1 damage", Math.abs(damage(poor) - damage(plain) + 1.0) < 1e-6, damage(plain) + " -> " + damage(poor));
			check(name + " master: +1 attack speed", Math.abs(speed(master) - speed(plain) - 1.0) < 1e-6, speed(plain) + " -> " + speed(master));
			check(name + " keeps its own damage with a quality (more than a bare hand)", damage(withQuality(item, "well")) == damage(plain) && damage(plain) > 2.0, damage(plain));
			check(name + " master: durability x1.6", master.getMaxDamage() == (int)(plain.getMaxDamage() * 1.6F), plain.getMaxDamage() + " -> " + master.getMaxDamage());
		}
	}

	// ---------------------------------------------------------------------------------------------------- the anvil

	private static Object anvilEntity(ServerPlayer player)
	{
		return player.serverLevel().getBlockEntity(anvilPos);
	}

	private static Object call(Object target, String name, Object... args) throws ReflectiveOperationException
	{
		for(Method m : target.getClass().getMethods())
			if(m.getName().equals(name) && m.getParameterCount() == args.length)
				return m.invoke(target, args);
		throw new NoSuchMethodException(name);
	}

	private static void placeAnvil(ServerPlayer player)
	{
		ServerLevel level = player.serverLevel();
		player.teleportTo(level, 0.5, 120, 0.5, 0, 50);
		player.setDeltaMovement(Vec3.ZERO);
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		anvilPos = BlockPos.containing(0.5, 119, 2.5);
		Block block = BuiltInRegistries.BLOCK.get(og("stone_smithing_anvil"));
		level.setBlockAndUpdate(anvilPos.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
		level.setBlockAndUpdate(anvilPos, block.defaultBlockState());
	}

	/** The stone smithing anvil with the iron longsword pattern: heated iron and a handle; the GUI opened for the screenshot. */
	private static void anvil(ServerPlayer player)
	{
		ServerLevel level = player.serverLevel();
		ItemStack heated = new ItemStack(item(og("heated_iron_ingot")));
		ItemStack handle = new ItemStack(ModItems.HANDLE.get());
		// " # " / " # " / "#|#"
		ItemStack[] grid = { ItemStack.EMPTY, heated, ItemStack.EMPTY, ItemStack.EMPTY, heated, ItemStack.EMPTY, heated, handle, heated };
		try
		{
			Object handler = call(anvilEntity(player), "getItemHandler");
			for(int i = 0; i < 9; i++)
				call(handler, "setStackInSlot", i, grid[i].copy());
			Object has = call(anvilEntity(player), "hasRecipe");
			Optional<?> holder = (Optional<?>)call(anvilEntity(player), "getCurrentRecipeHolder");
			String id = holder.map(h -> ((RecipeHolder<?>)h).id().toString()).orElse("none");
			check("the anvil finds our iron longsword recipe", Boolean.TRUE.equals(has) && id.equals("spartanweaponry:iron_longsword"), has + " " + id);
		}
		catch(ReflectiveOperationException e)
		{
			check("anvil readable", false, e);
		}
		BlockState state = level.getBlockState(anvilPos);
		state.useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(anvilPos), Direction.UP, anvilPos, false));
	}

	/** Finishes the forging (what the last hammer hit does) and checks the result slot. */
	private static void forge(ServerPlayer player)
	{
		try
		{
			Object anvil = anvilEntity(player);
			call(anvil, "craftItem");
			Object handler = call(anvil, "getItemHandler");
			ItemStack result = (ItemStack)call(handler, "getStackInSlot", 10);
			boolean heated = result.getComponentsPatch().entrySet().stream().anyMatch(e -> BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(e.getKey()).getPath().contains("heated"));
			check("forged an iron longsword, hot (needs quenching)", result.is(ModItems.LONGSWORDS.iron.get()) && heated, result + " " + result.getComponentsPatch());
		}
		catch(ReflectiveOperationException e)
		{
			check("anvil crafts", false, e);
		}
	}

	private static List<ItemStack> tooltipStacks()
	{
		ItemStack unpolished = withQuality(ModItems.LONGSWORDS.iron.get(), "master");
		return List.of(unpolished, withQuality(ModItems.GREATSWORDS.steel.get(), "perfect"), withQuality(ModItems.KATANAS.gold.get(), "poor"),
				withQuality(ModItems.THROWING_KNIVES.iron.get(), "expert"), blueprint("parrying_dagger"), blueprint("throwing_knife"));
	}

	/** An Overgeared blueprint of one of our weapon types (its tooltip names the type: the longest labels) */
	@SuppressWarnings("unchecked")
	private static ItemStack blueprint(String toolType)
	{
		ItemStack stack = new ItemStack(item(og("blueprint")));
		DataComponentType<Object> type = (DataComponentType<Object>)BuiltInRegistries.DATA_COMPONENT_TYPE.get(og("blueprint_data"));
		com.google.gson.JsonObject json = new com.google.gson.JsonObject();
		json.addProperty("quality", "expert");
		json.addProperty("tool_type", toolType);
		json.addProperty("uses", 3);
		stack.set(type, type.codecOrThrow().parse(JsonOps.INSTANCE, json).result().orElseThrow());
		return stack;
	}

	private static class TooltipScreen extends Screen
	{
		private final List<ItemStack> stacks;

		TooltipScreen(List<ItemStack> stacks)
		{
			super(Component.empty());
			this.stacks = stacks;
		}

		@Override
		public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
		{
			graphics.fill(0, 0, width, height, 0xFF2B2B33);
			// One under the other (a Russian weapon tooltip is wider than half the screen; vanilla moves a tooltip that would leave it)
			int y = 16;
			for(ItemStack stack : stacks)
			{
				List<Component> lines = Screen.getTooltipFromItem(Minecraft.getInstance(), stack);
				graphics.renderTooltip(font, lines, stack.getTooltipImage(), 4, y);
				y += lines.size() * 10 + 20;
			}
		}
	}
}
