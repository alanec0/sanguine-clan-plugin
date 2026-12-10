package com.sanguine;

import java.awt.image.BufferedImage;
import lombok.Builder;
import lombok.Value;

/** Everything the side panel draws. A value, so the plugin can skip a redraw when nothing changed. */
@Value
@Builder
class PanelModel
{
	/** e.g. "Updated 14:05"; null before the first download. */
	String dataLine;
	/** A problem or instruction to show; null when there is none. */
	String notice;
	/** The account the download was made for; null before the first one. */
	String accountName;
	/** That account's rank icon in the in-game clan; null until the game has loaded the clan. */
	BufferedImage rankIcon;
	/** Clan rank icons for the two ends of the progress bar; null when the clan has no rank of that name. */
	BufferedImage pointsRankIcon;
	BufferedImage nextRankIcon;
	/** Null before the first download. */
	MemberOverview overview;
	/** Whether a slayer task request is in flight. */
	boolean taskBusy;
	/** Why the last slayer task request got no task; null otherwise. */
	String taskNotice;
	/** Null when no lookup is open. */
	MemberLookup lookup;
	/** The looked-up account's rank icon in the in-game clan; null when the game lists none. */
	BufferedImage lookupRankIcon;
}
