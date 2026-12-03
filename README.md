# Build Shopping List

A RuneLite plugin for planning Construction and Sailing builds.

- **Right-click** an entry in the Construction or Sailing skill guide, or in the POH / boat build menu,
  and choose **Add to shopping list**.
- In **Boat Customisation**, right-click a facility row to add it. Materials are read straight
  from the interface (only the "Materials" box, not the alternative next to it).
- Or use the **search box** in the side panel to add any build by name.
- The side panel adds up the materials for everything on your list and shows **have / need** for each,
  counting your bank (synced every time you open it) and inventory.
- Turn on **Group materials by build** in the plugin settings to see materials under each build.
- **Copy missing** puts the missing materials on your clipboard, ready for a GE trip.

Recipe data is a bundled snapshot of the OSRS Wiki recipe data (no network calls at runtime).

## Credits

Recipe data comes from the [Old School RuneScape Wiki](https://oldschool.runescape.wiki/)
([CC BY-NC-SA 3.0](https://creativecommons.org/licenses/by-nc-sa/3.0/)).
Run `python3 scripts/update_recipes.py` to refresh it.
