package com.buildshoppinglist;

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
}
