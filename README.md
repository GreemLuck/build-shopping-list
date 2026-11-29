# Build Shopping List

A RuneLite plugin for planning Construction and Sailing builds.

- **Right-click** an entry in the Construction or Sailing skill guide, or in the POH / boat build menu,
  and choose **Add to shopping list**.
- Or use the **search box** in the side panel to add any build by name.
- The side panel adds up the materials for everything on your list and shows **have / need** for each,
  counting your bank (synced every time you open it) and inventory.
- **Copy missing** puts the missing materials on your clipboard, ready for a GE trip.

Recipe data is a bundled snapshot of the OSRS Wiki recipe data (no network calls at runtime).

## Credits

Recipe data comes from the [Old School RuneScape Wiki](https://oldschool.runescape.wiki/)
([CC BY-NC-SA 3.0](https://creativecommons.org/licenses/by-nc-sa/3.0/)).
Run `python3 scripts/update_recipes.py` to refresh it.
