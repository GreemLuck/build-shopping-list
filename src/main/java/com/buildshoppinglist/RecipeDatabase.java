package com.buildshoppinglist;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;

/**
 * Construction and Sailing recipes, bundled as a snapshot of the OSRS Wiki "recipe" bucket.
 */
@Slf4j
@Singleton
public class RecipeDatabase
{
	private final Map<String, Recipe> byName = new LinkedHashMap<>();
	private final Map<String, Recipe> byShortName = new LinkedHashMap<>();

	@Inject
	RecipeDatabase(Gson gson)
	{
		try (InputStream in = RecipeDatabase.class.getResourceAsStream("recipes.json");
			Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
		{
			List<Recipe> recipes = gson.fromJson(reader, new TypeToken<List<Recipe>>()
			{
			}.getType());
			for (Recipe r : recipes)
			{
				byName.putIfAbsent(normalize(r.getName()), r);
				byShortName.putIfAbsent(stripQualifier(normalize(r.getName())), r);
			}
			log.debug("Loaded {} recipes", byName.size());
		}
		catch (Exception e)
		{
			log.warn("Unable to load recipes", e);
		}
	}

	/**
	 * Lowercases, trims and collapses whitespace.
	 */
	static String normalize(String s)
	{
		return s == null ? "" : s.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
	}

	/**
	 * "anchor (facility)" -> "anchor". Only strips a trailing parenthetical preceded by a space,
	 * so names like "amulet of glory(4)" are left alone.
	 */
	static String stripQualifier(String s)
	{
		return s.replaceAll(" \\([^)]*\\)$", "");
	}

	public Recipe find(String name)
	{
		String n = normalize(name);
		Recipe r = byName.get(n);
		if (r == null)
		{
			r = byShortName.get(stripQualifier(n));
		}
		return r;
	}

	public Collection<Recipe> all()
	{
		return Collections.unmodifiableCollection(byName.values());
	}

	public List<Recipe> search(String query, int limit)
	{
		String q = normalize(query);
		List<Recipe> starts = new ArrayList<>();
		List<Recipe> contains = new ArrayList<>();
		if (q.isEmpty())
		{
			return starts;
		}
		for (Recipe r : byName.values())
		{
			String n = normalize(r.getName());
			if (n.startsWith(q))
			{
				starts.add(r);
			}
			else if (n.contains(q))
			{
				contains.add(r);
			}
		}
		starts.addAll(contains);
		return starts.size() > limit ? starts.subList(0, limit) : starts;
	}
}
