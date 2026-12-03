package com.buildshoppinglist;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.google.inject.Provides;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuAction;
import net.runelite.api.Point;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.JagexColors;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.ColorUtil;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.Text;

@Slf4j
@PluginDescriptor(
	name = "Build Shopping List",
	description = "Right-click Construction/Sailing skill guide and build menu entries to add them to a shopping list, "
		+ "then see what materials you're missing from your bank",
	tags = {"construction", "sailing", "poh", "shopping", "materials", "bank", "planks"}
)
public class ShoppingListPlugin extends Plugin
{
	private static final String KEY_ENTRIES = "entries";
	private static final String KEY_BANK = "bank";
	private static final String MENU_OPTION = "Add to shopping list";

	/**
	 * Interfaces we look in for recipe names when the player right-clicks.
	 */
	private static final int[] TARGET_ROOTS = {
		InterfaceID.SkillGuide.INFINITY,
		InterfaceID.SkillGuideV2.INFINITY,
		InterfaceID.PohFurnitureCreation.UNIVERSE,
		InterfaceID.PohFurnitureCreationMenu.UNIVERSE,
	};

	private static final Type ENTRY_LIST_TYPE = new TypeToken<List<ListEntry>>()
	{
	}.getType();

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private ConfigManager configManager;

	@Inject
	private ItemManager itemManager;

	@Inject
	private ShoppingListConfig config;

	@Inject
	private RecipeDatabase recipes;

	@Inject
	private Gson gson;

	private ShoppingListPanel panel;
	private NavigationButton navButton;

	// Guarded by "this": touched from both the client thread and the Swing EDT.
	private final List<ListEntry> entries = new ArrayList<>();
	private BankSnapshot bank = new BankSnapshot();
	private Map<String, Integer> inventory = new HashMap<>();
	private final Map<String, Integer> knownItemIds = new HashMap<>();

	/**
	 * Bank contents keyed by normalized item name. Stored per RuneScape profile.
	 */
	static class BankSnapshot
	{
		Map<String, Integer> qty = new HashMap<>();
		Map<String, Integer> ids = new HashMap<>();
		long updatedAt; // epoch millis, 0 = never seen
	}

	@Provides
	ShoppingListConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(ShoppingListConfig.class);
	}

	@Override
	protected void startUp()
	{
		panel = new ShoppingListPanel(this, recipes, itemManager);
		BufferedImage icon = ImageUtil.loadImageResource(getClass(), "icon.png");
		navButton = NavigationButton.builder()
			.tooltip("Build Shopping List")
			.icon(icon)
			.priority(7)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);

		loadEntries();
		loadBank();
		clientThread.invokeLater(() ->
		{
			if (client.getGameState() == GameState.LOGGED_IN)
			{
				ItemContainer inv = client.getItemContainer(InventoryID.INV);
				if (inv != null)
				{
					onInventory(inv);
				}
			}
		});
		refresh();
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(navButton);
		navButton = null;
		panel = null;
		synchronized (this)
		{
			entries.clear();
			inventory = new HashMap<>();
			bank = new BankSnapshot();
			knownItemIds.clear();
		}
	}

	// ---------------------------------------------------------------- events

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged e)
	{
		loadBank();
		refresh();
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged e)
	{
		if (ShoppingListConfig.GROUP.equals(e.getGroup())
			&& !KEY_ENTRIES.equals(e.getKey()) && !KEY_BANK.equals(e.getKey()))
		{
			refresh();
		}
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged e)
	{
		if (e.getContainerId() == InventoryID.BANK)
		{
			onBank(e.getItemContainer());
		}
		else if (e.getContainerId() == InventoryID.INV)
		{
			onInventory(e.getItemContainer());
		}
	}

	@Subscribe
	public void onMenuOpened(MenuOpened e)
	{
		Point mouse = client.getMouseCanvasPosition();
		if (mouse == null)
		{
			return;
		}

		ListEntry facility = readFacilityRow(mouse);
		if (facility != null)
		{
			client.getMenu().createMenuEntry(1)
				.setOption(MENU_OPTION)
				.setTarget(ColorUtil.wrapWithColorTag(facility.getRecipe(), JagexColors.MENU_TARGET))
				.setType(MenuAction.RUNELITE)
				.onClick(me -> addCustom(facility.getRecipe(), facility.getMaterials()));
			return;
		}

		List<Widget> roots = new ArrayList<>();
		if (config.anyInterface())
		{
			Widget[] all = client.getWidgetRoots();
			if (all != null)
			{
				Collections.addAll(roots, all);
			}
		}
		else
		{
			for (int id : TARGET_ROOTS)
			{
				Widget w = client.getWidget(id);
				if (w != null)
				{
					roots.add(w);
				}
			}
		}

		Recipe recipe = findRecipeUnderMouse(roots, mouse, !config.anyInterface());
		if (recipe == null)
		{
			return;
		}

		client.getMenu().createMenuEntry(1)
			.setOption(MENU_OPTION)
			.setTarget(ColorUtil.wrapWithColorTag(recipe.getName(), JagexColors.MENU_TARGET))
			.setType(MenuAction.RUNELITE)
			.onClick(me -> addRecipe(recipe.getName(), 1, true));
	}

	// ------------------------------------------------------- widget scanning

	/**
	 * Looks for a recipe name in the text of the interface row under the mouse.
	 *
	 * @param rowMode when true, any text on the same horizontal line as the mouse counts
	 *                (skill guide rows put the level and the name in separate widgets);
	 *                when false only text directly under the cursor counts.
	 */
	private Recipe findRecipeUnderMouse(List<Widget> roots, Point mouse, boolean rowMode)
	{
		List<Widget> candidates = new ArrayList<>();
		for (Widget root : roots)
		{
			if (root != null && !root.isHidden())
			{
				collect(root, mouse, rowMode, candidates, 0);
			}
		}

		Recipe best = null;
		int bestDist = Integer.MAX_VALUE;
		for (Widget w : candidates)
		{
			Recipe r = matchText(w.getText());
			if (r == null)
			{
				r = matchText(w.getName());
			}
			if (r == null)
			{
				continue;
			}
			java.awt.Rectangle b = w.getBounds();
			int dist = b.contains(mouse.getX(), mouse.getY()) ? 0
				: Math.min(Math.abs(b.x - mouse.getX()), Math.abs(b.x + b.width - mouse.getX()));
			if (dist < bestDist)
			{
				best = r;
				bestDist = dist;
			}
		}
		return best;
	}

	private void collect(Widget w, Point mouse, boolean rowMode, List<Widget> out, int depth)
	{
		if (w == null || depth > 32 || w.isHidden())
		{
			return;
		}

		java.awt.Rectangle b = w.getBounds();
		if (b != null && b.width > 0 && b.height > 0)
		{
			boolean hit = rowMode
				? mouse.getY() >= b.y && mouse.getY() < b.y + b.height
				: b.contains(mouse.getX(), mouse.getY());
			boolean hasText = (w.getText() != null && !w.getText().isEmpty())
				|| (w.getName() != null && !w.getName().isEmpty());
			if (hit && hasText)
			{
				out.add(w);
			}
		}

		walk(w.getStaticChildren(), mouse, rowMode, out, depth);
		walk(w.getDynamicChildren(), mouse, rowMode, out, depth);
		walk(w.getNestedChildren(), mouse, rowMode, out, depth);
	}

	private void walk(Widget[] children, Point mouse, boolean rowMode, List<Widget> out, int depth)
	{
		if (children == null)
		{
			return;
		}
		for (Widget c : children)
		{
			collect(c, mouse, rowMode, out, depth + 1);
		}
	}

	/**
	 * Boat Customisation draws each facility as a row: a background box (children of
	 * FACILITY_CONTENT_BACKGROUND) behind a flat list of widgets in FACILITY_CONTENT_MAIN:
	 * the name, description, and each required item as a 36x32 item icon with its quantity
	 * as a separate text label on top. Read those directly, since the interface is the source
	 * of truth (it lists items the wiki recipe data doesn't). Must run on the client thread.
	 */
	private ListEntry readFacilityRow(Point mouse)
	{
		Widget background = client.getWidget(InterfaceID.SailingCustomisation.FACILITY_CONTENT_BACKGROUND);
		Widget main = client.getWidget(InterfaceID.SailingCustomisation.FACILITY_CONTENT_MAIN);
		Widget viewport = client.getWidget(InterfaceID.SailingCustomisation.FACILITY_CONTENT);
		if (background == null || main == null || main.isHidden() || background.getDynamicChildren() == null)
		{
			return null;
		}
		if (viewport != null && !viewport.getBounds().contains(mouse.getX(), mouse.getY()))
		{
			return null; // cursor is on the tabs, scrollbar, etc.
		}

		// The row is the smallest background box under the cursor.
		Rectangle row = null;
		for (Widget w : background.getDynamicChildren())
		{
			Rectangle b = w == null || w.isHidden() ? null : w.getBounds();
			if (b != null && b.height > 0 && b.contains(mouse.getX(), mouse.getY())
				&& (row == null || (long) b.width * b.height < (long) row.width * row.height))
			{
				row = b;
			}
		}
		Widget[] children = main.getDynamicChildren();
		if (row == null || children == null)
		{
			return null;
		}

		List<Widget> items = new ArrayList<>();
		List<Widget> texts = new ArrayList<>();
		for (Widget w : children)
		{
			Rectangle b = w == null || w.isHidden() ? null : w.getBounds();
			if (b == null || !row.contains(b.getCenterX(), b.getCenterY()))
			{
				continue;
			}
			if (w.getItemId() > 0)
			{
				items.add(w);
			}
			else if (w.getType() == WidgetType.TEXT)
			{
				texts.add(w);
			}
		}

		// Only count items in the box labelled "Materials". The separate box next to it holds
		// an alternative (e.g. a facility bottle), not something the build needs.
		Rectangle materialsBox = null;
		for (Widget w : children)
		{
			Rectangle b = w == null || w.isHidden() ? null : w.getBounds();
			if (b != null && row.contains(b.getCenterX(), b.getCenterY()) && w.getName() != null
				&& "Materials".equalsIgnoreCase(Text.removeTags(w.getName()).trim()))
			{
				materialsBox = b;
				break;
			}
		}

		List<Recipe.Material> materials = new ArrayList<>();
		for (Widget item : items)
		{
			Rectangle ib = item.getBounds();
			if (materialsBox != null && !materialsBox.contains(ib.getCenterX(), ib.getCenterY()))
			{
				continue;
			}
			int id = itemManager.canonicalize(item.getItemId());
			String itemName = itemManager.getItemComposition(id).getName();
			if (itemName == null || itemName.isEmpty() || "null".equalsIgnoreCase(itemName))
			{
				continue;
			}
			materials.add(new Recipe.Material(itemName, quantityOf(item, texts)));
			synchronized (this)
			{
				knownItemIds.putIfAbsent(RecipeDatabase.normalize(itemName), id);
			}
		}

		String name = facilityName(row, texts, children);
		if (materials.isEmpty() || name == null)
		{
			return null;
		}
		return new ListEntry(name, 1, materials);
	}

	/**
	 * The quantity is a text label drawn over the item icon (the icon's own quantity is -1).
	 */
	private static int quantityOf(Widget item, List<Widget> texts)
	{
		if (item.getItemQuantity() > 1)
		{
			return item.getItemQuantity();
		}
		Rectangle ib = item.getBounds();
		for (Widget t : texts)
		{
			if (ib.equals(t.getBounds()))
			{
				String digits = Text.removeTags(t.getText()).replaceAll("[^0-9]", "");
				if (!digits.isEmpty() && digits.length() < 10)
				{
					return Math.max(1, Integer.parseInt(digits));
				}
			}
		}
		return 1;
	}

	/**
	 * The name is the text at the top of the row. If that has scrolled out of view, fall back
	 * to the name RuneLite attaches to the row's Build button.
	 */
	private static String facilityName(Rectangle row, List<Widget> texts, Widget[] all)
	{
		Widget top = null;
		for (Widget t : texts)
		{
			String clean = Text.removeTags(t.getText()).trim();
			Rectangle b = t.getBounds();
			if (clean.isEmpty() || clean.matches("[0-9,.?\\s]+") || b.y > row.y + 20)
			{
				continue;
			}
			if (top == null || b.y < top.getBounds().y)
			{
				top = t;
			}
		}
		if (top != null)
		{
			return Text.removeTags(top.getText()).trim();
		}

		for (Widget w : all)
		{
			Rectangle b = w == null ? null : w.getBounds();
			String n = w == null || w.getName() == null ? null : Text.removeTags(w.getName()).trim();
			if (b != null && row.contains(b.getCenterX(), b.getCenterY()) && w.getActions() != null
				&& n != null && !n.isEmpty() && w.getItemId() <= 0 && !"Materials".equalsIgnoreCase(n))
			{
				return n;
			}
		}
		return null;
	}

	private Recipe matchText(String text)
	{
		if (text == null || text.isEmpty())
		{
			return null;
		}
		for (String line : text.split("<br>"))
		{
			String clean = Text.removeTags(line).trim();
			if (clean.isEmpty() || clean.length() > 60)
			{
				continue;
			}
			Recipe r = recipes.find(clean);
			if (r != null)
			{
				return r;
			}
		}
		return null;
	}

	// ------------------------------------------------------------ inventories

	private void onBank(ItemContainer container)
	{
		BankSnapshot snap = new BankSnapshot();
		readContainer(container, snap.qty, snap.ids);
		snap.updatedAt = System.currentTimeMillis();
		synchronized (this)
		{
			bank = snap;
			knownItemIds.putAll(snap.ids);
		}
		configManager.setRSProfileConfiguration(ShoppingListConfig.GROUP, KEY_BANK, gson.toJson(snap));
		refresh();
	}

	private void onInventory(ItemContainer container)
	{
		Map<String, Integer> qty = new HashMap<>();
		Map<String, Integer> ids = new HashMap<>();
		readContainer(container, qty, ids);
		synchronized (this)
		{
			inventory = qty;
			knownItemIds.putAll(ids);
		}
		refresh();
	}

	/**
	 * Must run on the client thread (item compositions).
	 */
	private void readContainer(ItemContainer container, Map<String, Integer> qty, Map<String, Integer> ids)
	{
		if (container == null)
		{
			return;
		}
		for (Item item : container.getItems())
		{
			if (item.getId() <= 0 || item.getQuantity() <= 0)
			{
				continue;
			}
			ItemComposition comp = itemManager.getItemComposition(item.getId());
			if (comp.getPlaceholderTemplateId() != -1)
			{
				continue; // bank placeholder
			}
			int canonical = itemManager.canonicalize(item.getId()); // un-notes
			String name = RecipeDatabase.normalize(itemManager.getItemComposition(canonical).getName());
			qty.merge(name, item.getQuantity(), Integer::sum);
			ids.putIfAbsent(name, canonical);
		}
	}

	// ------------------------------------------------------------ list state

	synchronized void addRecipe(String recipeName, int count, boolean announce)
	{
		Recipe recipe = recipes.find(recipeName);
		if (recipe == null)
		{
			return;
		}
		ListEntry existing = entries.stream()
			.filter(en -> en.getRecipe().equalsIgnoreCase(recipe.getName()))
			.findFirst().orElse(null);
		if (existing != null)
		{
			existing.setCount(existing.getCount() + count);
		}
		else
		{
			entries.add(new ListEntry(recipe.getName(), count));
		}
		saveEntries();
		refresh();

		if (announce)
		{
			String msg = "Added " + recipe.getName() + " to your build shopping list.";
			clientThread.invokeLater(() ->
				client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", msg, null));
		}
	}

	synchronized void addCustom(String name, List<Recipe.Material> materials)
	{
		ListEntry existing = entries.stream()
			.filter(en -> en.getRecipe().equalsIgnoreCase(name))
			.findFirst().orElse(null);
		if (existing != null)
		{
			existing.setCount(existing.getCount() + 1);
			existing.setMaterials(materials);
		}
		else
		{
			entries.add(new ListEntry(name, 1, materials));
		}
		saveEntries();
		refresh();

		String msg = "Added " + name + " to your build shopping list.";
		clientThread.invokeLater(() ->
			client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", msg, null));
	}

	synchronized void setCount(String recipeName, int count)
	{
		entries.removeIf(en -> en.getRecipe().equalsIgnoreCase(recipeName) && count <= 0);
		for (ListEntry en : entries)
		{
			if (en.getRecipe().equalsIgnoreCase(recipeName))
			{
				en.setCount(count);
			}
		}
		saveEntries();
		refresh();
	}

	synchronized void clearList()
	{
		entries.clear();
		saveEntries();
		refresh();
	}

	private synchronized void saveEntries()
	{
		if (entries.isEmpty())
		{
			configManager.unsetConfiguration(ShoppingListConfig.GROUP, KEY_ENTRIES);
		}
		else
		{
			configManager.setConfiguration(ShoppingListConfig.GROUP, KEY_ENTRIES, gson.toJson(entries));
		}
	}

	private synchronized void loadEntries()
	{
		entries.clear();
		String json = configManager.getConfiguration(ShoppingListConfig.GROUP, KEY_ENTRIES);
		if (json == null || json.isEmpty())
		{
			return;
		}
		try
		{
			List<ListEntry> saved = gson.fromJson(json, ENTRY_LIST_TYPE);
			if (saved != null)
			{
				for (ListEntry en : saved)
				{
					if (en != null && en.getRecipe() != null && en.getCount() > 0
						&& (en.getMaterials() != null || recipes.find(en.getRecipe()) != null))
					{
						entries.add(en);
					}
				}
			}
		}
		catch (Exception ex)
		{
			log.warn("Unable to read saved shopping list", ex);
		}
	}

	private void loadBank()
	{
		BankSnapshot snap = null;
		String json = configManager.getRSProfileConfiguration(ShoppingListConfig.GROUP, KEY_BANK);
		if (json != null && !json.isEmpty())
		{
			try
			{
				snap = gson.fromJson(json, BankSnapshot.class);
			}
			catch (Exception ex)
			{
				log.warn("Unable to read saved bank snapshot", ex);
			}
		}
		synchronized (this)
		{
			bank = snap != null && snap.qty != null ? snap : new BankSnapshot();
			if (bank.ids != null)
			{
				knownItemIds.putAll(bank.ids);
			}
		}
	}

	// ------------------------------------------------------------ computing

	/**
	 * Rebuilds the material list (combined, and per build when grouping) and pushes it to the panel.
	 */
	void refresh()
	{
		final List<ListEntry> entriesCopy = new ArrayList<>();
		final List<MaterialRow> rows = new ArrayList<>();
		// build name -> its rows; null when not grouping
		final Map<String, List<MaterialRow>> groups = config.groupByBuild() ? new LinkedHashMap<>() : null;
		final long bankUpdated;
		synchronized (this)
		{
			for (ListEntry en : entries)
			{
				entriesCopy.add(new ListEntry(en.getRecipe(), en.getCount(), en.getMaterials()));
			}
			bankUpdated = bank.updatedAt;
			boolean countInv = config.includeInventory();

			Map<String, String> display = new LinkedHashMap<>();
			Map<String, Integer> needed = new LinkedHashMap<>();
			// what's left to hand out to builds, in list order, when grouping
			Map<String, Integer> remaining = new HashMap<>();

			for (ListEntry en : entries)
			{
				List<Recipe.Material> mats = materialsOf(en);
				if (mats == null)
				{
					continue;
				}
				List<MaterialRow> groupRows = new ArrayList<>();
				for (Recipe.Material m : mats)
				{
					String key = RecipeDatabase.normalize(m.getName());
					int need = m.getQty() * en.getCount();
					display.putIfAbsent(key, m.getName());
					needed.merge(key, need, Integer::sum);

					if (groups != null)
					{
						int inBank = lookup(bank.qty, key);
						int inInv = countInv ? lookup(inventory, key) : 0;
						int left = remaining.computeIfAbsent(key, k -> inBank + inInv);
						int alloc = Math.min(left, need);
						remaining.put(key, left - alloc);
						groupRows.add(new MaterialRow(m.getName(), itemIdOf(key), need, inBank, inInv, alloc));
					}
				}
				if (groups != null)
				{
					String title = en.getCount() > 1 ? en.getRecipe() + " x" + en.getCount() : en.getRecipe();
					groupRows.sort(ShoppingListPlugin::missingFirst);
					groups.put(title, groupRows);
				}
			}

			for (Map.Entry<String, Integer> n : needed.entrySet())
			{
				String key = n.getKey();
				int inBank = lookup(bank.qty, key);
				int inInv = countInv ? lookup(inventory, key) : 0;
				rows.add(new MaterialRow(display.get(key), itemIdOf(key), n.getValue(), inBank, inInv));
			}
		}
		rows.sort(ShoppingListPlugin::missingFirst);

		final boolean hideComplete = config.hideComplete();
		final ShoppingListPanel p = panel;
		if (p != null)
		{
			SwingUtilities.invokeLater(() -> p.update(entriesCopy, rows, groups, bankUpdated, hideComplete));
		}
	}

	private List<Recipe.Material> materialsOf(ListEntry en)
	{
		if (en.getMaterials() != null)
		{
			return en.getMaterials();
		}
		Recipe r = recipes.find(en.getRecipe());
		return r == null ? null : r.getMaterials();
	}

	private int itemIdOf(String key)
	{
		Integer id = knownItemIds.get(key);
		if (id == null)
		{
			id = knownItemIds.get(RecipeDatabase.stripQualifier(key));
		}
		return id == null ? -1 : id;
	}

	private static int missingFirst(MaterialRow a, MaterialRow b)
	{
		boolean aDone = a.getMissing() == 0;
		boolean bDone = b.getMissing() == 0;
		if (aDone != bDone)
		{
			return aDone ? 1 : -1;
		}
		return a.getName().compareToIgnoreCase(b.getName());
	}

	private static int lookup(Map<String, Integer> map, String key)
	{
		if (map == null)
		{
			return 0;
		}
		Integer v = map.get(key);
		if (v == null)
		{
			// "Teleport to house (tablet)" in the wiki is just "Teleport to house" in game
			v = map.get(RecipeDatabase.stripQualifier(key));
		}
		return v == null ? 0 : v;
	}
}
