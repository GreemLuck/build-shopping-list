package com.buildshoppinglist;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
public class Recipe
{
	private String name;
	private String skill;
	private int level;
	private List<Material> materials;

	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	public static class Material
	{
		private String name;
		private int qty;
	}
}
