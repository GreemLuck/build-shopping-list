package com.buildshoppinglist;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class ShoppingListPluginTest
{
	public static void main(String[] args) throws Exception
	{
		// RuneLite's dev loader insists on -ea. Launchers like Bolt don't pass it, so turn
		// assertions on here, before any RuneLite class is loaded.
		ClassLoader.getSystemClassLoader().setDefaultAssertionStatus(true);
		// Bolt passes launcher-only "-J<jvm arg>" options, which the client itself rejects.
		// When launched that way, use a separate home so the dev client doesn't load the
		// player's real profile and Plugin Hub plugins. Must happen before RuneLite loads.
		if (java.util.Arrays.stream(args).anyMatch(a -> a.startsWith("-J")))
		{
			java.io.File home = new java.io.File(System.getProperty("user.home"), "shopping-list-dev");
			home.mkdirs();
			System.setProperty("user.home", home.getAbsolutePath());
		}
		Launch.run(java.util.Arrays.stream(args).filter(a -> !a.startsWith("-J")).toArray(String[]::new));
	}

	private static class Launch
	{
		static void run(String[] args) throws Exception
		{
			ExternalPluginManager.loadBuiltin(ShoppingListPlugin.class);
			RuneLite.main(args);
		}
	}
}
