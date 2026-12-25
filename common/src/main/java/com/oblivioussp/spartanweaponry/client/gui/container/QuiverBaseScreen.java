package com.oblivioussp.spartanweaponry.client.gui.container;

import com.oblivioussp.spartanweaponry.client.ClientHelper;

import com.oblivioussp.spartanweaponry.client.gui.components.TexturedButton;

import java.util.Optional;

import com.oblivioussp.spartanweaponry.util.ItemNbt;

import java.util.ArrayList;
import java.util.List;

import com.oblivioussp.spartanweaponry.ModSpartanWeaponry;
import com.oblivioussp.spartanweaponry.capability.IQuiverItemHandler;
import com.oblivioussp.spartanweaponry.client.gui.components.ToggleImageButton;
import com.oblivioussp.spartanweaponry.init.ModCapabilities;
import com.oblivioussp.spartanweaponry.inventory.QuiverBaseMenu;
import com.oblivioussp.spartanweaponry.item.QuiverBaseItem;
import com.oblivioussp.spartanweaponry.network.NetworkHandler;
import com.oblivioussp.spartanweaponry.network.QuiverButtonPacket;
import com.oblivioussp.spartanweaponry.network.QuiverPrioritySlotPacket;
import com.oblivioussp.spartanweaponry.util.Defaults;
import com.oblivioussp.spartanweaponry.util.Log;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class QuiverBaseScreen<T extends QuiverBaseMenu> extends AbstractContainerScreen<T> 
{
	protected final Identifier GUI_TEXTURE_SMALL = Identifier.fromNamespaceAndPath(ModSpartanWeaponry.ID, "textures/gui/quiver_small.png");
	protected final Identifier GUI_TEXTURE_MEDIUM = Identifier.fromNamespaceAndPath(ModSpartanWeaponry.ID, "textures/gui/quiver_medium.png");
	protected final Identifier GUI_TEXTURE_LARGE = Identifier.fromNamespaceAndPath(ModSpartanWeaponry.ID, "textures/gui/quiver_large.png");
	protected final Identifier GUI_TEXTURE_HUGE = Identifier.fromNamespaceAndPath(ModSpartanWeaponry.ID, "textures/gui/quiver_huge.png");
	
	protected final Component AMMO_COLLECT_ENABLED_BUTTON_TOOLTIP = Component.translatable("gui." + ModSpartanWeaponry.ID + ".ammo_collect_enabled");
	protected final Component AMMO_COLLECT_DISABLED_BUTTON_TOOLTIP = Component.translatable("gui." + ModSpartanWeaponry.ID + ".ammo_collect_disabled");
	
	protected final Identifier texture;
	protected final ItemStack quiver;
	protected final int ammoSlots;
	protected int prioritySlot = 0;
	protected boolean isAmmoCollectEnabled;
	/** The buttons of this screen, drawn over the slots or beside the window */
	private final List<Button> buttons = new ArrayList<>();

	public QuiverBaseScreen(T screenContainer, Inventory inv, Component title) 
	{
		super(screenContainer, inv, title);
		quiver = screenContainer.getQuiverStack();
		prioritySlot = ItemNbt.read(quiver).getIntOr(QuiverBaseItem.NBT_PROIRITY_SLOT, 0);
		isAmmoCollectEnabled = ItemNbt.read(quiver).getBooleanOr(QuiverBaseItem.NBT_AMMO_COLLECT, false);
		
		Optional<IQuiverItemHandler> handler = Optional.ofNullable(ModCapabilities.getQuiver(quiver));
		if(handler.isPresent())
			ammoSlots = handler.get().getSlots();
		else
			ammoSlots = Defaults.SlotsQuiverSmall;

		switch(ammoSlots)
		{
		case Defaults.SlotsQuiverHuge:
			texture = GUI_TEXTURE_HUGE;
			break;
		case Defaults.SlotsQuiverLarge:
			texture = GUI_TEXTURE_LARGE;
			break;
		case Defaults.SlotsQuiverMedium:
			texture = GUI_TEXTURE_MEDIUM;
			break;
		case Defaults.SlotsQuiverSmall:
			texture = GUI_TEXTURE_SMALL;
			break;
		default:
			texture = Identifier.fromNamespaceAndPath(ModSpartanWeaponry.ID, "textures/gui/missingno.png");
			Log.error("Missing texture for GUI for quiver: " + quiver.getHoverName().toString());
			break;
		}
	}
	
	@Override
	protected void init()
	{
		super.init();
		buttons.clear();
		
		// TODO: Combine tooltips for priority slot
		ToggleImageButton ammoCollectButton = new ToggleImageButton(isAmmoCollectEnabled, leftPos - 18, topPos + 20, 16, 16, 177, 39, 17, 17, texture, 256, 256, (button) ->
		{
			isAmmoCollectEnabled = !isAmmoCollectEnabled;
			button.setTooltip(Tooltip.create(isAmmoCollectEnabled ? AMMO_COLLECT_ENABLED_BUTTON_TOOLTIP : AMMO_COLLECT_DISABLED_BUTTON_TOOLTIP));
			NetworkHandler.sendPacketToServer(new QuiverButtonPacket(isAmmoCollectEnabled));
		}, Component.empty());
		ammoCollectButton.setTooltip(Tooltip.create(isAmmoCollectEnabled ? AMMO_COLLECT_ENABLED_BUTTON_TOOLTIP : AMMO_COLLECT_DISABLED_BUTTON_TOOLTIP));
		buttons.add(addRenderableWidget(ammoCollectButton));
		for(int i = 0; i < ammoSlots; i++)
		{
			Slot slot = menu.getSlot(i);
			TexturedButton priorityButton = new TexturedButton(leftPos + slot.x - 1, topPos + slot.y - 1, 7, 7, 177, 1, 8, texture, 256, 256, (button) -> 
			{
				// Do button pushing actions here
				prioritySlot = slot.getContainerSlot();
				NetworkHandler.sendPacketToServer(new QuiverPrioritySlotPacket(slot.getContainerSlot()));
			}, Component.empty());
			buttons.add(addRenderableWidget(priorityButton));
		}
	}
	
	/**
	 * 26.4: a slot is a widget too and comes before the buttons over it, and the container screen goes on to the slot (or
	 * throws the carried item) after a widget took the click. A click on a button stays with the button, as before.
	 */
	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick)
	{
		for(Button button : buttons)
		{
			if(!button.mouseClicked(event, doubleClick))
				continue;
			setFocused(button);
			setDragging(event.isLeftMouse());
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	/** The off hand slot is beside the window: a click on it is not one outside of it (NeoForge checks this, Fabric threw the item) */
	@Override
	protected boolean hasClickedOutside(double mouseX, double mouseY)
	{
		return getHoveredSlot() == null && super.hasClickedOutside(mouseX, mouseY);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor guiGraphics)
	{
		super.extractBackground(guiGraphics);
		guiGraphics.blit(GuiPipeline.TEXTURED, texture, leftPos, topPos, 0, 0, imageWidth, imageHeight, 256, 256);
		int offhandY = ammoSlots == Defaults.SlotsQuiverHuge ? 122 : 104;
		guiGraphics.blit(GuiPipeline.TEXTURED, texture, leftPos - 27, topPos + offhandY, 178, offhandY, 27, 29, 256, 256);

		Slot highlightedSlot = menu.slots.get(prioritySlot);
		ClientHelper.renderSlotHighlight(guiGraphics, leftPos + highlightedSlot.x, topPos + highlightedSlot.y, 0, 0x8040C040);
	}
	
	@Override
	protected void extractLabels(GuiGraphicsExtractor guiGraphics) 
	{
		String name = quiver.getHoverName().getString();
		guiGraphics.text(font, quiver.getHoverName(), imageWidth / 2 - font.width(name) / 2, 5, 0xFF404040, false);
		guiGraphics.text(font, playerInventoryTitle, 8, 42 + (ammoSlots == Defaults.SlotsQuiverHuge ? 18 : 0), 0xFF404040, false);
	}
}
