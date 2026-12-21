package com.sanguine;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.Getter;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.ui.overlay.infobox.InfoBox;

/** An infobox for the slayer task or for the open bounties. */
class ClanInfoBox extends InfoBox
{
	private final String name;
	/**
	 * What the box stands for: the task's boss, or which bounties are open. A box with the same key
	 * stays on screen and only takes the newer tooltip, whose times move on by themselves.
	 */
	@Getter
	private final Object key;
	/** Sprite to draw instead of the placeholder image; null to keep the image. */
	@Getter
	private final Integer sprite;
	private final String text;

	private ClanInfoBox(BufferedImage image, Plugin plugin, String name, Object key, Integer sprite, String text, List<String> lines)
	{
		super(image, plugin);
		this.name = name;
		this.key = key;
		this.sprite = sprite;
		this.text = text;
		// tooltips render tags, and the names come from the API
		setTooltip(String.join("\n", lines).replaceAll("[<>]", "").replace("\n", "</br>"));
	}

	static ClanInfoBox ofTask(BufferedImage image, Plugin plugin, MemberOverview.Card task)
	{
		var lines = Stream.concat(Stream.of("Sanguine slayer task: " + task.getTitle()), task.texts().stream())
			.collect(Collectors.toUnmodifiableList());
		return new ClanInfoBox(image, plugin, "SanguineSlayerTask", Arrays.asList(task.getTitle(), task.getSprite()), task.getSprite(), null, lines);
	}

	/** One box for all open bounties: the count as its text, the list as its tooltip. */
	static ClanInfoBox ofBounties(BufferedImage image, Plugin plugin, List<MemberOverview.Card> bounties)
	{
		var heading = bounties.size() == 1 ? "Sanguine bounty" : "Sanguine bounties";
		var lines = Stream.concat(Stream.of(heading), bounties.stream().map(bounty -> bounty.getTitle() + bounty.terms()))
			.collect(Collectors.toUnmodifiableList());
		var ids = bounties.stream().map(MemberOverview.Card::getId).collect(Collectors.toUnmodifiableList());
		return new ClanInfoBox(image, plugin, "SanguineBounties", ids, HiscoreSkill.BOUNTY_HUNTER_HUNTER.getSpriteId(),
			String.valueOf(bounties.size()), lines);
	}

	@Override
	public String getName()
	{
		return name;
	}

	@Override
	public String getText()
	{
		return text;
	}

	@Override
	public Color getTextColor()
	{
		return Color.WHITE;
	}
}
