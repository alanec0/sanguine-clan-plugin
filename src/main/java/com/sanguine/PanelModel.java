package com.sanguine;

import com.sanguine.api.ApiApprovalQueue;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Set;
import lombok.Builder;
import lombok.Value;

/** Everything the side panel draws. A value, so the plugin can skip a redraw when nothing changed. */
@Value
@Builder
class PanelModel
{
	/** e.g. "Updated 2:05 PM EST"; null before the first download. */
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
	boolean taskBusy;
	boolean purchaseBusy;
	/** Why the last slayer task request got no task, or how the last skip purchase went; null otherwise. */
	String taskNotice;
	/** The raid finder's groups; null while the clan has the raid finder turned off, and the Raids tab is then not shown. */
	RaidBoard raids;
	/** The titles of the collapsed sections, and of the summarised lines that were opened. */
	@Builder.Default
	Set<String> collapsed = Set.of();

	/** Whether the clan's data was downloaded. Without it the fields below are not shown. */
	boolean staff;
	/** How the roster upload stands; null when there is nothing to say. */
	String uploadLine;
	/** Null when no lookup is open. */
	MemberLookup lookup;
	/** The looked-up account's rank icon in the in-game clan; null when the game lists none. */
	BufferedImage lookupRankIcon;
	/** Null when the API could not say. */
	List<ApiApprovalQueue> approvals;
	/** Who has applied and is not confirmed yet; empty when nobody has. */
	List<Applicant> applicants;
	/** Null when not in this clan's chat. */
	List<GuestEntry> guests;
	/** Null when the comparison could not be made; {@link #rosterNote} then says why. */
	RosterReport roster;
	String rosterNote;
	/** Whole days since the API was last sent a roster, by any client; null when it has none or could not say. */
	Long rosterAgeDays;
	/** Null when there is no roster comparison. */
	List<RecentJoin> recentJoins;
	/** Null when the list is turned off or there is no roster comparison. */
	List<Inactivity.Entry> inactive;
	int inactiveDays;
}
