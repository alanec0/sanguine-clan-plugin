package com.sanguine;

import java.util.Locale;
import java.util.regex.Pattern;

final class Names
{
	private static final Pattern SEPARATORS = Pattern.compile("[-_\\s\\u00a0]+");

	private Names()
	{
	}

	/**
	 * Canonical form of an in-game name for comparisons: the game treats spaces, hyphens,
	 * underscores and non-breaking spaces alike and ignores case. The clan API compares
	 * names the same way.
	 */
	static String normalize(String name)
	{
		return SEPARATORS.matcher(name).replaceAll(" ").trim().toLowerCase(Locale.ROOT);
	}
}
