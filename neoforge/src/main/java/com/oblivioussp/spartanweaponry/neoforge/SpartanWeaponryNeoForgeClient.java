package com.oblivioussp.spartanweaponry.neoforge;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import com.oblivioussp.spartanweaponry.client.item.WeaponryItemModels;

import com.mojang.blaze3d.platform.InputConstants;
import com.oblivioussp.spartanweaponry.ModSpartanWeaponry;
import com.oblivioussp.spartanweaponry.client.ClientHelper;
import com.oblivioussp.spartanweaponry.client.KeyBinds;
import com.oblivioussp.spartanweaponry.client.inventory.ClientOilCoatingTooltip;
import com.oblivioussp.spartanweaponry.client.inventory.ClientQuiverTooltip;
import com.oblivioussp.spartanweaponry.client.model.CurioRenderer;
import com.oblivioussp.spartanweaponry.event.ClientEventHandler;
import com.oblivioussp.spartanweaponry.init.ModParticles;
import com.oblivioussp.spartanweaponry.inventory.tooltip.OilCoatingTooltip;
import com.oblivioussp.spartanweaponry.inventory.tooltip.QuiverTooltip;

import java.util.function.Function;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleResources;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderHudLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaHudLayers;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod(value = ModSpartanWeaponry.ID, dist = Dist.CLIENT)
public class SpartanWeaponryNeoForgeClient
{
	public SpartanWeaponryNeoForgeClient(IEventBus modBus)
	{
		modBus.addListener((FMLClientSetupEvent ev) -> ev.enqueueWork(() ->
		{
			ModSpartanWeaponry.clientSetup();
			if(ModList.get().isLoaded("curios"))
				CurioRenderer.register();
		}));
		modBus.addListener((RegisterKeyMappingsEvent ev) ->
		{
			KeyBinds.KEY_ACCESS_QUIVER.setKeyConflictContext(KeyConflictContext.IN_GAME);
			ev.registerCategory(KeyBinds.CATEGORY);
			ev.register(KeyBinds.KEY_ACCESS_QUIVER);
		});
		modBus.addListener(SpartanWeaponryNeoForgeClient::registerClientEntries);
		modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions ev) -> ClientHelper.registerModelLayers(ev::registerLayerDefinition));
		modBus.addListener((EntityRenderersEvent.CreateSkullModels ev) -> ClientHelper.registerSkullModels(ev::registerSkullModel));
		modBus.addListener((RegisterHudLayersEvent ev) -> ClientHelper.registerHudOverlays((id, layer) -> ev.registerAboveAll(id, layer::render), (id, layer) -> ev.registerAbove(VanillaHudLayers.CROSSHAIR, id, layer::render)));
		modBus.addListener((RegisterClientTooltipComponentFactoriesEvent ev) ->
		{
			ev.register(QuiverTooltip.class, ClientQuiverTooltip::new);
			ev.register(OilCoatingTooltip.class, ClientOilCoatingTooltip::new);
		});

		IEventBus bus = NeoForge.EVENT_BUS;
		// 1.20.1 listened to both the Pre and Post mouse events (a click sent two packets)
		bus.addListener(EventPriority.NORMAL, true, (InputEvent.MouseButton.Post ev) ->
		{
			if(isAccessQuiver(InputConstants.Type.MOUSE, ev.getButton(), ev.getAction()))
				ClientEventHandler.onAccessQuiverKey();
		});
		bus.addListener(EventPriority.NORMAL, true, (InputEvent.Key ev) ->
		{
			if(isAccessQuiver(InputConstants.Type.KEYBOARD, ev.getKey(), ev.getAction()))
				ClientEventHandler.onAccessQuiverKey();
		});
		// 26.4: not RenderTooltipEvent.GatherComponents, which is not posted for the tooltips of slots any more. Low priority:
		// the line goes right under the name, over the lines of other mods, as that later event put it
		bus.addListener(EventPriority.LOW, (ItemTooltipEvent ev) -> ClientEventHandler.addOilableLine(ev.getItemStack(), ev.getToolTip()));
		bus.addListener((RenderHudLayerEvent.Pre ev) ->
		{
			if(ev.getName().equals(VanillaHudLayers.CROSSHAIR) && ClientEventHandler.hideVanillaCrosshair())
				ev.setCanceled(true);
		});
		bus.addListener((ItemTooltipEvent ev) -> ClientEventHandler.onTooltip(ev.getItemStack(), ev.getFlags(), ev.getToolTip()));
	}

	/** 26.4: renderers, screens, particles and the types of the item definitions (assets/spartanweaponry/items) are registries */
	private static void registerClientEntries(RegisterEvent ev)
	{
		ResourceKey<? extends Registry<?>> key = ev.getRegistryKey();
		if(key == ClientRegistries.CONDITIONAL_ITEM_MODEL_PROPERTY_TYPE)
			WeaponryItemModels.registerConditionalProperties((id, codec) -> ev.register(ClientRegistries.CONDITIONAL_ITEM_MODEL_PROPERTY_TYPE, id, () -> codec));
		else if(key == ClientRegistries.RANGE_SELECT_ITEM_MODEL_PROPERTY_TYPE)
			WeaponryItemModels.registerRangeProperties((id, codec) -> ev.register(ClientRegistries.RANGE_SELECT_ITEM_MODEL_PROPERTY_TYPE, id, () -> codec));
		else if(key == ClientRegistries.ITEM_TINT_SOURCE_TYPE)
			WeaponryItemModels.registerTintSources((id, codec) -> ev.register(ClientRegistries.ITEM_TINT_SOURCE_TYPE, id, () -> codec));
		else if(key == ClientRegistries.ENTITY_RENDERER || key == ClientRegistries.BLOCK_ENTITY_RENDERER)
			// The event ignores entries of another registry than its own
			ClientHelper.registerEntityRenders(new ClientHelper.RendererRegistrar()
			{
				@Override
				public <T extends Entity> void entity(EntityType<? extends T> type, EntityRendererProvider<T> provider)
				{
					ev.register(ClientRegistries.ENTITY_RENDERER, BuiltInRegistries.ENTITY_TYPE.getKey(type), () -> provider);
				}

				@Override
				public <T extends BlockEntity, S extends BlockEntityRenderState> void blockEntity(BlockEntityType<? extends T> type, BlockEntityRendererProvider<T, S> provider)
				{
					ev.register(ClientRegistries.BLOCK_ENTITY_RENDERER, BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type), () -> provider);
				}
			});
		else if(key == ClientRegistries.MENU_SCREEN)
			ClientHelper.registerScreens(new ClientHelper.ScreenRegistrar()
			{
				@Override
				public <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void register(MenuType<? extends M> type, MenuScreens.ScreenConstructor<M, U> constructor)
				{
					ev.register(ClientRegistries.MENU_SCREEN, BuiltInRegistries.MENU.getKey(type), () -> constructor);
				}
			});
		else if(key == ClientRegistries.PARTICLE_PROVIDER)
			ModParticles.registerFactories(new ModParticles.SpriteSetRegistrar()
			{
				@Override
				public <T extends ParticleOptions> void register(ParticleType<T> type, Function<SpriteSet, ParticleProvider<T>> provider)
				{
					ParticleProvider<T> made = ParticleResources.instantiateSpriteParticleRegistration(type, provider::apply);
					ev.register(ClientRegistries.PARTICLE_PROVIDER, BuiltInRegistries.PARTICLE_TYPE.getKey(type), () -> made);
				}
			});
	}

	private static boolean isAccessQuiver(InputConstants.Type type, int code, int action)
	{
		KeyMapping key = KeyBinds.KEY_ACCESS_QUIVER;
		return key.getKey().getType() == type && code == key.getKey().getValue() && action == InputConstants.PRESS;
	}
}
