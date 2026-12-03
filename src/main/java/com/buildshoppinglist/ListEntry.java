package com.buildshoppinglist;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One thing the player wants to build, and how many of it.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ListEntry
{
	private String recipe;
	private int count;

	/**
	 * Materials read straight from the game interface (e.g. Boat Customisation).
	 * Null means "look the recipe up in the bundled recipe data".
	 */
	private List<Recipe.Material> materials;

	public ListEntry(String recipe, int count)
	{
		this(recipe, count, null);
	}
}
