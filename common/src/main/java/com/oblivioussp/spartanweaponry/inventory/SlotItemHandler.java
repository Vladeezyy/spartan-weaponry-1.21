package com.oblivioussp.spartanweaponry.inventory;

import com.oblivioussp.spartanweaponry.capability.IItemHandler;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** A menu slot of an {@link IItemHandler} (NeoForge's SlotItemHandler, written against vanilla). */
public class SlotItemHandler extends Slot
{
	private static final Container EMPTY = new SimpleContainer(0);
	private final IItemHandler itemHandler;
	private final int index;

	public SlotItemHandler(IItemHandler itemHandler, int index, int xPosition, int yPosition)
	{
		super(EMPTY, index, xPosition, yPosition, Slot.Section.CONTAINER);
		this.itemHandler = itemHandler;
		this.index = index;
	}

	@Override
	public boolean mayPlace(ItemStack stack)
	{
		return !stack.isEmpty() && itemHandler.isItemValid(index, stack);
	}

	@Override
	public ItemStack getItem()
	{
		return itemHandler.getStackInSlot(index);
	}

	@Override
	public void set(ItemStack stack)
	{
		itemHandler.setStackInSlot(index, stack);
		setChanged();
	}

	@Override
	public void setByPlayer(ItemStack newStack, ItemStack oldStack)
	{
		set(newStack);
	}

	@Override
	public void onQuickCraft(ItemStack oldStackIn, ItemStack newStackIn) {}

	@Override
	public int getMaxStackSize()
	{
		return itemHandler.getSlotLimit(index);
	}

	@Override
	public int getMaxStackSize(ItemStack stack)
	{
		ItemStack maxAdd = stack.copyWithCount(stack.getMaxStackSize());
		ItemStack currentStack = itemHandler.getStackInSlot(index);
		itemHandler.setStackInSlot(index, ItemStack.EMPTY);
		ItemStack remainder = itemHandler.insertItem(index, maxAdd, true);
		itemHandler.setStackInSlot(index, currentStack);
		return maxAdd.getCount() - remainder.getCount();
	}

	@Override
	public boolean mayPickup(Player player)
	{
		return !itemHandler.extractItem(index, 1, true).isEmpty();
	}

	@Override
	public ItemStack remove(int amount)
	{
		return itemHandler.extractItem(index, amount, false);
	}

	public IItemHandler getItemHandler()
	{
		return itemHandler;
	}
}
