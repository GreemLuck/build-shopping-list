package com.buildshoppinglist;

import java.util.List;
import lombok.Data;

@Data
public class Recipe
{
	private String name;
	private String skill;
	private int level;
	private List<Material> materials;

	@Data
	public static class Material
	{
		private String name;
		private int qty;
	}
}
