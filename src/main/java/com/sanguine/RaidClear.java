package com.sanguine;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.util.Text;

/** Spots the game's message for a finished raid. */
final class RaidClear
{
	// e.g. "Your completed Theatre of Blood: Hard Mode count is: 12."
	private static final Pattern COMPLETION = Pattern.compile("^Your completed (.+?) count is:");

	private RaidClear()
	{
	}

	/**
	 * Whether a game message reports a clear of one of the raids /submitraid takes.
	 *
	 * @param submittable the Wise Old Man metrics of those raids, as the API lists them
	 */
	static boolean isSubmittable(String message, List<String> submittable)
	{
		var completion = COMPLETION.matcher(Text.removeTags(message));
		if (!completion.find())
		{
			return false;
		}
		var raid = simplified(completion.group(1));
		return submittable.stream()
			.map(MemberOverview::hiscore)
			.filter(Objects::nonNull)
			.map(HiscoreSkill::getName)
			.anyMatch(name -> simplified(name).equals(raid));
	}

	/** The game writes "Chambers of Xeric Challenge Mode" where RuneLite names it "Chambers of Xeric: Challenge Mode". */
	private static String simplified(String name)
	{
		return name.toLowerCase().replaceAll("[^a-z0-9]+", " ").trim();
	}
}
