package com.sanguine;

import java.util.Arrays;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.hiscore.HiscoreSkillType;

/** The API's Wise Old Man metrics, as RuneLite knows them. */
final class Metrics
{
	private Metrics()
	{
	}

	/** The API's metric is the lower-case name of a {@link HiscoreSkill}, runecrafting aside. Null when RuneLite has none. */
	static HiscoreSkill hiscore(String metric)
	{
		var name = "runecrafting".equals(metric) ? HiscoreSkill.RUNECRAFT.name() : metric;
		return Arrays.stream(HiscoreSkill.values())
			.filter(skill -> skill.name().equalsIgnoreCase(name))
			.findFirst()
			.orElse(null);
	}

	/** The sprite of the boss, raid or skill under a metric; null with no metric and when RuneLite has none. */
	static Integer sprite(String metric)
	{
		var about = hiscore(metric);
		return about == null || about.getSpriteId() < 0 ? null : about.getSpriteId();
	}

	/** The sprite of the boss under a metric; null when RuneLite lists no boss under it. */
	static Integer bossSprite(String metric)
	{
		var boss = hiscore(metric);
		return boss == null || boss.getType() != HiscoreSkillType.BOSS ? null : boss.getSpriteId();
	}
}
