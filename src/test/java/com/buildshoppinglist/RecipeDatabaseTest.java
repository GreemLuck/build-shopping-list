package com.buildshoppinglist;

import com.google.gson.Gson;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class RecipeDatabaseTest
{
	private final RecipeDatabase db = new RecipeDatabase(new Gson());

	@Test
	public void loadsBothSkills()
	{
		assertTrue(db.all().stream().anyMatch(r -> r.getSkill().equals("Construction")));
		assertTrue(db.all().stream().anyMatch(r -> r.getSkill().equals("Sailing")));
	}

	@Test
	public void findsByNameIgnoringCaseAndQualifier()
	{
		Recipe chair = db.find("  OAK   Chair ");
		assertNotNull(chair);
		assertEquals("Oak plank", chair.getMaterials().get(0).getName());
		assertEquals(2, chair.getMaterials().get(0).getQty());

		assertNotNull(db.find("Anchor")); // wiki name is "Anchor (facility)"
		assertNotNull(db.find("Bronze cannon"));
	}

	@Test
	public void searchPrefersPrefixMatches()
	{
		assertTrue(db.search("mahogany", 8).get(0).getName().toLowerCase().startsWith("mahogany"));
	}
}
