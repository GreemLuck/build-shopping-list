package com.buildshoppinglist;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(ShoppingListConfig.GROUP)
public interface ShoppingListConfig extends Config
{
	String GROUP = "buildshoppinglist";

	@ConfigItem(
		keyName = "includeInventory",
		name = "Count inventory",
		description = "Count items in your inventory as owned, not just your bank",
		position = 1
	)
	default boolean includeInventory()
	{
		return true;
	}

	@ConfigItem(
		keyName = "hideComplete",
		name = "Hide owned materials",
		description = "Hide materials you already have enough of",
		position = 2
	)
	default boolean hideComplete()
	{
		return false;
	}

	@ConfigItem(
		keyName = "groupByBuild",
		name = "Group materials by build",
		description = "Show materials under each build instead of one combined list. "
			+ "What you own is counted toward builds in list order.",
		position = 3
	)
	default boolean groupByBuild()
	{
		return false;
	}

	@ConfigItem(
		keyName = "anyInterface",
		name = "Right-click any interface",
		description = "Offer 'Add to shopping list' on any interface text that matches a known recipe, "
			+ "not just skill guides and build menus",
		position = 4
	)
	default boolean anyInterface()
	{
		return false;
	}
}
