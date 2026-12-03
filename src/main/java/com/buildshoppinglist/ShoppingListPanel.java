package com.buildshoppinglist;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.IconTextField;

class ShoppingListPanel extends PluginPanel
{
	private static final Color MISSING = new Color(230, 80, 70);
	private static final Color DONE = new Color(90, 220, 100);
	private static final NumberFormat NUM = NumberFormat.getIntegerInstance();

	private final ShoppingListPlugin plugin;
	private final RecipeDatabase recipes;
	private final ItemManager itemManager;

	private final IconTextField search = new IconTextField();
	private final JPanel searchResults = new JPanel();
	private final JPanel entriesPanel = new JPanel();
	private final JPanel materialsPanel = new JPanel();
	private final JLabel status = new JLabel();

	private List<MaterialRow> lastRows = List.of();

	ShoppingListPanel(ShoppingListPlugin plugin, RecipeDatabase recipes, ItemManager itemManager)
	{
		this.plugin = plugin;
		this.recipes = recipes;
		this.itemManager = itemManager;

		setBorder(new EmptyBorder(8, 8, 8, 8));
		setLayout(new BorderLayout());

		JPanel content = new JPanel();
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

		search.setIcon(IconTextField.Icon.SEARCH);
		search.setPreferredSize(new Dimension(PANEL_WIDTH - 16, 30));
		search.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		search.setHoverBackgroundColor(ColorScheme.DARK_GRAY_HOVER_COLOR);
		search.setToolTipText("Search Construction / Sailing builds to add");
		search.getDocument().addDocumentListener(new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				updateSearch();
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				updateSearch();
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
				updateSearch();
			}
		});
		search.addClearListener(this::updateSearch);

		searchResults.setLayout(new GridLayout(0, 1, 0, 2));
		entriesPanel.setLayout(new GridLayout(0, 1, 0, 2));
		materialsPanel.setLayout(new GridLayout(0, 1, 0, 2));

		status.setFont(FontManager.getRunescapeSmallFont());
		status.setForeground(ColorScheme.LIGHT_GRAY_COLOR);

		JPanel buttons = new JPanel(new GridLayout(1, 2, 4, 0));
		JButton copy = new JButton("Copy missing");
		copy.setToolTipText("Copy the missing materials to your clipboard");
		copy.addActionListener(e -> copyMissing());
		JButton clear = new JButton("Clear list");
		clear.addActionListener(e -> plugin.clearList());
		buttons.add(copy);
		buttons.add(clear);

		content.add(left(header("Build Shopping List")));
		content.add(left(search));
		content.add(left(searchResults));
		content.add(gap());
		content.add(left(section("Building")));
		content.add(left(entriesPanel));
		content.add(gap());
		content.add(left(section("Materials")));
		content.add(left(materialsPanel));
		content.add(gap());
		content.add(left(status));
		content.add(gap());
		content.add(left(buttons));

		add(content, BorderLayout.NORTH);
	}

	void update(List<ListEntry> entries, List<MaterialRow> rows, Map<String, List<MaterialRow>> groups,
		long bankUpdated, boolean hideComplete)
	{
		lastRows = rows;

		entriesPanel.removeAll();
		if (entries.isEmpty())
		{
			entriesPanel.add(hint("Right-click a build in the Construction or Sailing skill guide / build menu, "
				+ "or search above."));
		}
		for (ListEntry en : entries)
		{
			entriesPanel.add(entryRow(en));
		}

		materialsPanel.removeAll();
		int shown = 0;
		if (groups == null)
		{
			for (MaterialRow row : rows)
			{
				if (!(hideComplete && row.getMissing() == 0))
				{
					materialsPanel.add(materialRow(row));
					shown++;
				}
			}
		}
		else
		{
			for (Map.Entry<String, List<MaterialRow>> group : groups.entrySet())
			{
				List<MaterialRow> visible = new ArrayList<>();
				for (MaterialRow row : group.getValue())
				{
					if (!(hideComplete && row.getMissing() == 0))
					{
						visible.add(row);
					}
				}
				if (visible.isEmpty())
				{
					continue;
				}
				materialsPanel.add(groupHeader(group.getKey()));
				for (MaterialRow row : visible)
				{
					materialsPanel.add(materialRow(row));
					shown++;
				}
			}
		}
		if (!rows.isEmpty() && shown == 0)
		{
			materialsPanel.add(hint("You have everything. Go build!"));
		}

		if (bankUpdated == 0)
		{
			status.setText("<html>Bank not seen yet: open your bank once to sync.</html>");
		}
		else
		{
			long mins = (System.currentTimeMillis() - bankUpdated) / 60000;
			status.setText("Bank synced " + (mins < 1 ? "just now" : mins < 120 ? mins + " min ago"
				: (mins / 60) + " h ago"));
		}

		revalidate();
		repaint();
	}

	// ------------------------------------------------------------ rows

	private JPanel entryRow(ListEntry en)
	{
		JPanel row = new JPanel(new BorderLayout(4, 0));
		row.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		row.setBorder(new EmptyBorder(4, 6, 4, 4));

		Recipe r = recipes.find(en.getRecipe());
		JLabel name = new JLabel("<html>" + escape(en.getRecipe()) + "</html>");
		name.setForeground(Color.WHITE);
		if (r != null)
		{
			name.setToolTipText(r.getSkill() + " level " + r.getLevel());
		}

		JPanel controls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 0));
		controls.setOpaque(false);
		JLabel count = new JLabel("x" + en.getCount());
		count.setForeground(ColorScheme.BRAND_ORANGE);
		controls.add(smallButton("-", "One fewer", () -> plugin.setCount(en.getRecipe(), en.getCount() - 1)));
		controls.add(count);
		controls.add(smallButton("+", "One more", () -> plugin.setCount(en.getRecipe(), en.getCount() + 1)));
		controls.add(smallButton("x", "Remove", () -> plugin.setCount(en.getRecipe(), 0)));

		row.add(name, BorderLayout.CENTER);
		row.add(controls, BorderLayout.EAST);
		return row;
	}

	private JPanel materialRow(MaterialRow m)
	{
		JPanel row = new JPanel(new BorderLayout(6, 0));
		row.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		row.setBorder(new EmptyBorder(2, 4, 2, 6));

		JLabel icon = new JLabel();
		icon.setPreferredSize(new Dimension(32, 28));
		icon.setHorizontalAlignment(SwingConstants.CENTER);
		if (m.getItemId() > 0)
		{
			itemManager.getImage(m.getItemId()).addTo(icon);
		}

		boolean done = m.getMissing() == 0;
		JLabel name = new JLabel("<html>" + escape(m.getName()) + "</html>");
		name.setForeground(done ? ColorScheme.LIGHT_GRAY_COLOR : Color.WHITE);

		JLabel amount = new JLabel(NUM.format(m.getOwned()) + " / " + NUM.format(m.getNeeded()));
		amount.setFont(FontManager.getRunescapeSmallFont());
		amount.setForeground(done ? DONE : MISSING);
		amount.setHorizontalAlignment(SwingConstants.RIGHT);

		JPanel right = new JPanel(new GridLayout(2, 1));
		right.setOpaque(false);
		right.add(amount);
		JLabel missing = new JLabel(done ? "ready" : "need " + NUM.format(m.getMissing()));
		missing.setFont(FontManager.getRunescapeSmallFont());
		missing.setForeground(done ? DONE : MISSING);
		missing.setHorizontalAlignment(SwingConstants.RIGHT);
		right.add(missing);

		row.setToolTipText("<html>Needed: " + NUM.format(m.getNeeded())
			+ "<br>Bank: " + NUM.format(m.getInBank())
			+ "<br>Inventory: " + NUM.format(m.getInInventory())
			+ (m.getAllocated() >= 0 ? "<br>Counted for this build: " + NUM.format(m.getAllocated()) : "")
			+ "</html>");

		row.add(icon, BorderLayout.WEST);
		row.add(name, BorderLayout.CENTER);
		row.add(right, BorderLayout.EAST);
		return row;
	}

	private void updateSearch()
	{
		searchResults.removeAll();
		String q = search.getText();
		if (q != null && !q.trim().isEmpty())
		{
			List<Recipe> hits = recipes.search(q, 8);
			if (hits.isEmpty())
			{
				searchResults.add(hint("No Construction or Sailing build called that."));
			}
			for (Recipe r : hits)
			{
				searchResults.add(searchRow(r));
			}
		}
		revalidate();
		repaint();
	}

	private JPanel searchRow(Recipe r)
	{
		JPanel row = new JPanel(new BorderLayout(4, 0));
		row.setBackground(ColorScheme.DARK_GRAY_COLOR);
		row.setBorder(new EmptyBorder(3, 6, 3, 6));
		JLabel name = new JLabel("<html>" + escape(r.getName()) + "</html>");
		name.setForeground(Color.WHITE);
		JLabel lvl = new JLabel((r.getSkill().startsWith("C") ? "Con " : "Sail ") + r.getLevel());
		lvl.setFont(FontManager.getRunescapeSmallFont());
		lvl.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		row.add(name, BorderLayout.CENTER);
		row.add(lvl, BorderLayout.EAST);
		row.setToolTipText("Click to add to your shopping list");
		row.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				plugin.addRecipe(r.getName(), 1, false);
			}

			@Override
			public void mouseEntered(MouseEvent e)
			{
				row.setBackground(ColorScheme.DARK_GRAY_HOVER_COLOR);
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				row.setBackground(ColorScheme.DARK_GRAY_COLOR);
			}
		});
		return row;
	}

	private void copyMissing()
	{
		StringBuilder sb = new StringBuilder();
		for (MaterialRow m : lastRows)
		{
			if (m.getMissing() > 0)
			{
				sb.append(m.getMissing()).append(" x ").append(m.getName()).append('\n');
			}
		}
		Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(sb.toString()), null);
	}

	// ------------------------------------------------------------ helpers

	private static JButton smallButton(String text, String tip, Runnable action)
	{
		JButton b = new JButton(text);
		b.setToolTipText(tip);
		b.setMargin(new java.awt.Insets(0, 4, 0, 4));
		b.setFocusPainted(false);
		b.addActionListener(e -> action.run());
		return b;
	}

	private static JLabel header(String text)
	{
		JLabel l = new JLabel(text);
		l.setFont(FontManager.getRunescapeBoldFont());
		l.setForeground(Color.WHITE);
		l.setBorder(new EmptyBorder(0, 0, 6, 0));
		return l;
	}

	private static JLabel section(String text)
	{
		JLabel l = new JLabel(text);
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(ColorScheme.BRAND_ORANGE);
		l.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(0, 0, 1, 0, ColorScheme.MEDIUM_GRAY_COLOR),
			new EmptyBorder(0, 0, 3, 0)));
		return l;
	}

	private static JLabel groupHeader(String text)
	{
		JLabel l = new JLabel("<html>" + escape(text) + "</html>");
		l.setFont(FontManager.getRunescapeBoldFont());
		l.setForeground(Color.WHITE);
		l.setBorder(new EmptyBorder(6, 2, 1, 0));
		return l;
	}

	private static JLabel hint(String text)
	{
		JLabel l = new JLabel("<html>" + escape(text) + "</html>");
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		return l;
	}

	private static JPanel gap()
	{
		JPanel p = new JPanel();
		p.setPreferredSize(new Dimension(1, 8));
		p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 8));
		return p;
	}

	/**
	 * Stops BoxLayout from centering children.
	 */
	private static JPanel left(java.awt.Component c)
	{
		JPanel wrap = new JPanel(new BorderLayout());
		wrap.add(c, BorderLayout.CENTER);
		wrap.setAlignmentX(LEFT_ALIGNMENT);
		return wrap;
	}

	private static String escape(String s)
	{
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
