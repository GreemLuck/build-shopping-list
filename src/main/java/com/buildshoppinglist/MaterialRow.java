package com.buildshoppinglist;

import lombok.AllArgsConstructor;
import lombok.Value;

/**
 * A single line of the shopping list.
 */
@Value
@AllArgsConstructor
public class MaterialRow
{
	String name;
	int itemId; // -1 when we have never seen this item in the bank/inventory
	int needed;
	int inBank;
	int inInventory;
	/**
	 * When grouped by build, how much of what you own is counted toward this build.
	 * -1 means "not grouped": everything you own counts.
	 */
	int allocated;

	public MaterialRow(String name, int itemId, int needed, int inBank, int inInventory)
	{
		this(name, itemId, needed, inBank, inInventory, -1);
	}

	public int getOwned()
	{
		return allocated >= 0 ? allocated : inBank + inInventory;
	}

	public int getMissing()
	{
		return Math.max(0, needed - getOwned());
	}
}
