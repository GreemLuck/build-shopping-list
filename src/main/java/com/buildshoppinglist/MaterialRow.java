package com.buildshoppinglist;

import lombok.Value;

/**
 * A single aggregated line of the shopping list.
 */
@Value
public class MaterialRow
{
	String name;
	int itemId; // -1 when we have never seen this item in the bank/inventory
	int needed;
	int inBank;
	int inInventory;

	public int getOwned()
	{
		return inBank + inInventory;
	}

	public int getMissing()
	{
		return Math.max(0, needed - getOwned());
	}
}
