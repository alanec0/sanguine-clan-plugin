package com.sanguine;

import com.sanguine.api.ApiBounty;
import com.sanguine.api.ApiMember;
import com.sanguine.api.ApiMonthlyLeaderboard;
import com.sanguine.api.ApiPointChange;
import com.sanguine.api.ApiRaids;
import com.sanguine.api.ApiSlayer;
import com.sanguine.api.ApiTask;
import com.sanguine.api.MemberData;
import com.sanguine.api.SkipPurchase;
import com.sanguine.api.TaskRoll;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.Value;
import lombok.With;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.hiscore.HiscoreSkillType;
import net.runelite.client.util.QuantityFormatter;

/** Everything the member view shows, as display text. */
@Value
class MemberOverview
{
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);
	private static final DateTimeFormatter DAY_AND_TIME = DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.ENGLISH);
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
	private static final DateTimeFormatter DAY_AND_YEAR = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
	/** How much of an announcement the panel shows; the rest is a click away in Discord. */
	private static final int ANNOUNCEMENT_LENGTH = 120;
	private static final int LEADERS = 10;
	private static final int RECENT_POINTS = 5;
	/** Where /submitraid is run. */
	static final String RAID_CHANNEL = "#team-raid-submissions";

	@Value
	static class Card
	{
		/** Bounty id; null for a slayer task. */
		String id;
		String title;
		/** Boss sprite id; null when RuneLite has none. */
		Integer sprite;
		List<String> details;

		/** A bounty's reward and deadline, to follow its title. */
		String terms()
		{
			return ". " + String.join(". ", details.subList(0, Math.min(2, details.size()))) + ".";
		}
	}

	/** A running event, a staff announcement, a point change or the points board. */
	@Value
	static class Post
	{
		String title;
		/** Sprite id of the boss, skill or raid it is about; null for anything else. */
		Integer sprite;
		List<String> details;
		/** A web page with the rest of it; null when there is none. */
		String url;
	}

	/** A slayer button, kept on the panel and disabled with the reason while it cannot be pressed. */
	interface SlayerButton<T extends SlayerButton<T>>
	{
		/** Why it cannot be pressed right now, short enough for the button; null when it can. */
		String getUnavailable();

		T withUnavailable(String unavailable);

		default boolean isAvailable()
		{
			return getUnavailable() == null;
		}
	}

	/** The button under the slayer task. */
	@Value
	static class TaskAction implements SlayerButton<TaskAction>
	{
		boolean skip;
		String label;
		/** Confirmation prompt; null when there is no task to give up. */
		String confirmation;
		/** {@code assignedAt} of the task in hand, sent so the API replaces only that task; null with none. */
		String replacing;
		@With
		String unavailable;

		/** What the button says: the action, with the reason it is disabled when it is. */
		String shownLabel()
		{
			return isAvailable() ? label : label + " (" + unavailable + ")";
		}
	}

	/** The button that buys task skips with clan points. */
	@Value
	static class SkipOffer implements SlayerButton<SkipOffer>
	{
		/** Clan points per skip, sent with the purchase so the API charges no other. */
		int price;
		int spendableClanPoints;
		int skips;
		/** The most one purchase can buy: what the spendable clan points cover, and at most {@link #MAX_SKIPS_PER_PURCHASE}. */
		int most;
		@With
		String unavailable;

		/** An offer with nothing on sale, for the reason given. */
		static SkipOffer closed(String why)
		{
			return new SkipOffer(0, 0, 0, 0, why);
		}

		/** What the button says: the price, or the reason it is disabled when it is. */
		String shownLabel()
		{
			return "Buy skips (" + (isAvailable() ? count(price, "clan point") + " each" : unavailable) + ")";
		}

		/** The confirmation for buying {@code quantity}, with what the member holds after it. */
		String confirmation(int quantity)
		{
			var cost = quantity * price;
			return "Buy " + count(quantity, "skip") + " for " + count(cost, "clan point") + "?\n"
				+ "After: " + count(spendableClanPoints - cost, "clan point") + " to spend, " + count(skips + quantity, "skip") + ".\n"
				+ "Your total earned clan points won't go down.";
		}
	}

	/** A purchase the member confirmed. */
	@Value
	static class SkipOrder
	{
		int quantity;
		/** The price per skip they were shown. */
		int price;
	}

	/** The slash command sells at most this many at a time, and so does the API. */
	static final int MAX_SKIPS_PER_PURCHASE = 25;

	@Value
	static class Stat
	{
		String label;
		String value;
		/** What the number is, shown when it is hovered. */
		String description;
	}

	/** Progress from the rank the member's points earn to the next one. */
	@Value
	static class Progress
	{
		String rank;
		String next;
		/** e.g. "50 to Myth" */
		String toNext;
		/** Capped at 99: the next rank is not reached yet. */
		int percent;
	}

	/** Who the member raided with, and where to submit raids. */
	@Value
	static class RaidHistory
	{
		/** How many raids they submitted and with how many clanmates. */
		String summary;
		/** Where to submit more; opens the channel when the API sent its link. */
		Post submit;
		/** One per partner still in the clan, most raids together first. */
		List<Post> partners;
	}

	/** Points and clan points; empty for a token that belongs to no member. */
	List<Stat> stats;
	/** Null at the top rank, for a Grandmaster, and when the API returned no rank. */
	Progress progress;
	/** Set when there is no next rank to show progress to; null otherwise. */
	String rank;
	/** Null with no task in hand. */
	Card slayerTask;
	/** Standing lines, or the reason there is no task. */
	List<String> slayerNotes;
	List<Card> bounties;
	/** Null when the API could not say. */
	RaidHistory raids;
	/** What the clan is running; null when the API could not say. */
	List<Post> events;
	/** What staff announced lately, newest first; empty when there is nothing or the API could not say. */
	List<Post> announcements;
	/** The member's five newest point changes, newest first; empty when there are none or the API could not say. */
	List<Post> recentPoints;
	/** The top of this month's points board under the member's own place on it; null for a token that belongs to no member, or when the API could not say. */
	Post leaderboard;
	/** Null with no slayer standing; otherwise shown, and disabled with the reason when no task can be requested. */
	@With
	TaskAction taskAction;
	/** Null with no slayer standing; otherwise shown, and disabled with the reason when no skip can be bought. */
	@With
	SkipOffer skipOffer;

	static MemberOverview of(MemberData data, Instant now, ZoneId zone)
	{
		var earned = data.getRank();
		var above = earned == null ? null : earned.getRankAbove();
		var shown = earned == null ? null : earned.getShownRank();
		var progress = above == null ? null : new Progress(
			shown == null ? "" : shown,
			above.getName(),
			QuantityFormatter.formatNumber(above.getPointsNeeded()) + " to " + above.getName(),
			(int) Math.min(99, Math.round(100 * above.getProgress())));
		var slayer = data.getSlayer();
		var task = slayer == null ? null : slayer.getTask();
		return new MemberOverview(
			stats(data),
			progress,
			above == null && shown != null ? "Rank: " + shown : null,
			task == null ? null : card(task, now, zone),
			slayer == null ? List.of(noStanding(data)) : slayerNotes(slayer, now, zone),
			data.getBounties().stream().map(bounty -> card(bounty, now, zone)).collect(Collectors.toUnmodifiableList()),
			raids(data.getRaids(), now, zone),
			events(data, now, zone),
			announcements(data, now, zone),
			recentPoints(data, now, zone),
			leaderboard(data),
			slayer == null ? null : taskAction(slayer, now),
			slayer == null ? null : skipOffer(slayer));
	}

	/** Why there is no slayer standing to show. */
	private static String noStanding(MemberData data)
	{
		if (data.getMe().getDiscordId() == null)
		{
			return "Not a member's token, so no slayer task. Get yours with /apitoken create in the clan Discord.";
		}
		return data.isSlayerFailed()
			? "Couldn't load your slayer task. Retrying next refresh."
			: "No slayer event is running.";
	}

	/** The task in hand: what counts for it, and when a new one is free. */
	private static Card card(ApiTask task, Instant now, ZoneId zone)
	{
		var free = instant(task.getFreeNewTaskAt());
		var freeFrom = Stream.ofNullable(free)
			.map(from -> from.isAfter(now) ? "Free new task from " + format(from, now, zone) : "A free new task is available");
		return new Card(null, task.getBoss(), sprite(task), Stream.concat(rules(task), freeFrom).collect(Collectors.toUnmodifiableList()));
	}

	private static List<String> slayerNotes(ApiSlayer slayer, Instant now, ZoneId zone)
	{
		var event = slayer.getEvent();
		var ends = instant(event.getEndsAt());
		return Stream.of(
				slayer.getTask() == null ? "No task in hand." : null,
				count(slayer.getTasksCompleted(), "task") + " completed, " + count(slayer.getSkips(), "skip"),
				shopNote(slayer.getSkipShop()),
				ends != null && event.isCompetition() ? event.getName() + " ends " + format(ends, now, zone) : null)
			.filter(Objects::nonNull)
			.collect(Collectors.toUnmodifiableList());
	}

	/** @param raids null when the API could not say */
	private static RaidHistory raids(ApiRaids raids, Instant now, ZoneId zone)
	{
		if (raids == null)
		{
			return null;
		}
		var partners = raids.getPartners().stream()
			.filter(partner -> partner.getRsn() != null)
			.map(partner ->
			{
				var last = instant(partner.getLastRaidAt());
				return new Post(partner.getRsn(), sprite(partner.getLastRaidMetric()), List.of(
					count(partner.getRaids(), "raid"),
					"Last: " + partner.getLastRaid() + (last == null ? "" : ", " + day(last, now, zone))), null);
			})
			.collect(Collectors.toUnmodifiableList());
		var submitted = raids.getRaids() == 0 ? "No raids yet."
			: count(raids.getRaids(), "raid") + (partners.isEmpty() ? "" : " with " + count(partners.size(), "clanmate")) + ".";
		var submit = new Post("/submitraid in " + RAID_CHANNEL, null, List.of("Clan points for raids with clanmates."), raids.getSubmitUrl());
		return new RaidHistory(submitted, submit, partners);
	}

	private static List<Post> events(MemberData data, Instant now, ZoneId zone)
	{
		if (data.getEvents() == null)
		{
			return null;
		}
		return data.getEvents().stream().map(event ->
		{
			var ends = Stream.ofNullable(instant(event.getEndsAt())).map(end -> "Ends " + format(end, now, zone));
			return new Post(event.getTitle(), sprite(event.getMetric()), ends.collect(Collectors.toUnmodifiableList()), event.getUrl());
		}).collect(Collectors.toUnmodifiableList());
	}

	private static List<Post> recentPoints(MemberData data, Instant now, ZoneId zone)
	{
		if (data.getPointChanges() == null)
		{
			return List.of();
		}
		return data.getPointChanges().stream().limit(RECENT_POINTS).map(change ->
		{
			var at = instant(change.getAt());
			var amount = (change.getPoints() > 0 ? "+" : "")
				+ count(change.getPoints(), ApiPointChange.CLAN_POINTS.equals(change.getBucket()) ? "clan point" : "point");
			return new Post(at == null ? amount : amount + ", " + format(at, now, zone), sprite(change.getMetric()),
				List.of(change.getDescription()), null);
		}).collect(Collectors.toUnmodifiableList());
	}

	private static Post leaderboard(MemberData data)
	{
		var monthly = data.getMonthly();
		var id = data.getMe().getDiscordId();
		if (monthly == null || id == null)
		{
			return null;
		}
		var ranked = monthly.getStandings();
		var leaders = ranked.stream().limit(LEADERS)
			.map(standing -> place(standing.getPoints(), ranked) + ". " + standing.getRsn() + ": " + QuantityFormatter.formatNumber(standing.getPoints()))
			.collect(Collectors.toUnmodifiableList());
		var title = ranked.stream().filter(standing -> id.equals(standing.getDiscordId())).findFirst()
			.map(own -> "You are #" + place(own.getPoints(), ranked) + " of " + ranked.size() + " in " + monthly.getMonth())
			.orElse("No points yet in " + monthly.getMonth());
		return new Post(title, null, leaders, null);
	}

	/** The token owner's record, when it has points. */
	private static Optional<ApiMember> own(MemberData data)
	{
		var id = data.getMe().getDiscordId();
		return data.getRecords().getMembers().stream()
			.filter(member -> id != null && id.equals(member.getDiscordId()) && member.getPoints() != null)
			.findFirst();
	}

	/** Members level on points share a place. */
	private static long place(int points, List<ApiMonthlyLeaderboard.Standing> ranked)
	{
		return 1 + ranked.stream().filter(other -> other.getPoints() > points).count();
	}

	private static List<Post> announcements(MemberData data, Instant now, ZoneId zone)
	{
		if (data.getAnnouncements() == null)
		{
			return List.of();
		}
		return data.getAnnouncements().stream().map(announcement ->
		{
			var posted = instant(announcement.getPostedAt());
			var text = announcement.getText();
			return new Post(
				posted == null ? announcement.getAuthor() : announcement.getAuthor() + ", " + format(posted, now, zone),
				null,
				List.of(text.length() > ANNOUNCEMENT_LENGTH ? text.substring(0, ANNOUNCEMENT_LENGTH).trim() + "..." : text),
				announcement.getUrl());
		}).collect(Collectors.toUnmodifiableList());
	}

	private static Card card(ApiBounty bounty, Instant now, ZoneId zone)
	{
		var reward = count(bounty.getRewardClanPoints(), "clan point");
		var ends = instant(bounty.getExpiresAt());
		var terms = Stream.of(
				bounty.getMaxWinners() > 1 ? reward + " each, " + bounty.getSlotsRemaining() + " of " + bounty.getMaxWinners() + " left" : reward,
				bounty.getExpiresAt() == null ? "Open until claimed" : ends == null ? null : "Ends " + format(ends, now, zone))
			.filter(Objects::nonNull);
		return new Card(bounty.getId(), bounty.getTask().getBoss(), sprite(bounty.getTask()),
			Stream.concat(terms, rules(bounty.getTask())).collect(Collectors.toUnmodifiableList()));
	}

	private static List<Stat> stats(MemberData data)
	{
		return own(data)
			.map(own -> Stream.of(
					new Stat("Drop points", QuantityFormatter.formatNumber(own.getPoints()),
						"From your drops. Sets your rank and leaderboard spot."),
					// the API sends the clan points earned in all, what was spent on skips included
					own.getClanPoints() == null ? null : new Stat("Clan points", QuantityFormatter.formatNumber(own.getClanPoints()),
						"From bounties, raids, competitions and slayer tasks. Doesn't affect rank. "
							+ "Total earned, so spending clan points won't lower it."))
				.filter(Objects::nonNull)
				.collect(Collectors.toUnmodifiableList()))
			.orElse(List.of());
	}

	/** The sprite of a task's boss; null when RuneLite lists no boss under its metric. */
	private static Integer sprite(ApiTask task)
	{
		var boss = hiscore(task.getMetric());
		return boss == null || boss.getType() != HiscoreSkillType.BOSS ? null : boss.getSpriteId();
	}

	/** The sprite of the boss, raid or skill under a metric; null with no metric and when RuneLite has none. */
	private static Integer sprite(String metric)
	{
		var about = hiscore(metric);
		return about == null || about.getSpriteId() < 0 ? null : about.getSpriteId();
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

	/** Chooses the button by the API's rules. The API still decides, so the request can be refused. */
	private static TaskAction taskAction(ApiSlayer slayer, Instant now)
	{
		var inHand = slayer.getTask();
		if (inHand == null)
		{
			return new TaskAction(false, "Get a task", null, null, null);
		}
		var boss = inHand.getBoss();
		var assigned = inHand.getAssignedAt();
		var free = instant(inHand.getFreeNewTaskAt());
		if (free != null && !free.isAfter(now))
		{
			return new TaskAction(false, "Get a new task", "Swap " + boss + " for a free new task?", assigned, null);
		}
		if (inHand.isSkipIsFree())
		{
			return new TaskAction(true, "Skip task (free)", "Skip " + boss + "? This one is free to skip.", assigned, null);
		}
		if (slayer.getSkips() > 0)
		{
			return new TaskAction(true, "Skip task", "Skip " + boss + "? Uses "
				+ (slayer.getSkips() == 1 ? "your last skip." : "1 of your " + slayer.getSkips() + " skips."), assigned, null);
		}
		return new TaskAction(true, "Skip task", null, assigned, "no skips left");
	}

	/** What the member has to spend on skips, whose price the skip button shows; null when none are on sale. */
	private static String shopNote(ApiSlayer.SkipShop shop)
	{
		return shop == null ? null
			: count(shop.getSpendableClanPoints(), "clan point") + " to spend";
	}

	/** Available while skips are on sale and the member has the clan points for one; otherwise says why not. The API still decides. */
	private static SkipOffer skipOffer(ApiSlayer slayer)
	{
		var shop = slayer.getSkipShop();
		if (shop == null)
		{
			return SkipOffer.closed(slayer.getEvent().isCompetition() ? "not sold in competitions" : "not on sale");
		}
		// a price of 0 would divide by zero; the cap still holds
		var most = shop.getPrice() <= 0 ? MAX_SKIPS_PER_PURCHASE : Math.min(MAX_SKIPS_PER_PURCHASE, shop.getSpendableClanPoints() / shop.getPrice());
		return new SkipOffer(shop.getPrice(), shop.getSpendableClanPoints(), slayer.getSkips(), most,
			most < 1 ? "need " + count(shop.getPrice(), "clan point") : null);
	}

	/** The message for a skip purchase: what was bought, or why nothing was. */
	static String purchaseNotice(SkipPurchase purchase)
	{
		switch (purchase.getOutcome())
		{
			case BOUGHT:
				return "Bought " + count(purchase.getQuantity(), "skip") + " for " + count(purchase.getCost(), "clan point") + ".";
			case COMPETITION_ACTIVE:
				return "No skips sold during competitions. Nothing bought.";
			case PRICE_CHANGED:
				return "Skip price changed" + (purchase.getPrice() == null ? "" : " to " + count(purchase.getPrice(), "clan point"))
					+ ". Nothing bought.";
			case NOT_ENOUGH_POINTS:
				return purchase.getSpendableClanPoints() == null
					? "Not enough clan points. Nothing bought."
					: "Not enough clan points: costs " + QuantityFormatter.formatNumber(purchase.getCost()) + ", you have "
						+ QuantityFormatter.formatNumber(purchase.getSpendableClanPoints()) + ". Nothing bought.";
			case NO_POINTS_RECORD:
				return "No points record yet. Ask a mod.";
			case REFUSED:
				return "Purchase refused. Nothing bought.";
			case NO_EVENT:
				return "No slayer event is running.";
			case NOT_ALLOWED:
				return "Skips are for ranked members only.";
			default:
				return "No answer from the clan API. Skips may or may not have been bought.";
		}
	}

	/** The message for a task request that was refused or got no answer. */
	static String taskNotice(TaskRoll roll, Instant now, ZoneId zone)
	{
		var free = instant(roll.getFreeNewTaskAt());
		var freeFrom = free == null ? "" : " Free new task from " + format(free, now, zone) + ".";
		switch (roll.getOutcome())
		{
			case TASK_IN_HAND:
				return "You still have a task." + freeFrom;
			case NO_SKIPS:
				return "No skips left." + freeFrom;
			case ALREADY_ROLLED:
				return "You just got a task.";
			case TASK_CHANGED:
				return "Your task had already changed. Nothing done.";
			case REFUSED:
				return "Request refused. Task unchanged.";
			case NO_EVENT:
				return "No slayer event is running.";
			case NOT_ALLOWED:
				return "Tasks are for ranked members only.";
			default:
				return "No answer from the clan API. Your task may or may not have changed.";
		}
	}

	/** The other bosses that count, the item restriction and the note, each when the task has one. */
	private static Stream<String> rules(ApiTask task)
	{
		return Stream.of(
				task.getAlsoCounts().isEmpty() ? null : "Also counts: " + String.join(", ", task.getAlsoCounts()),
				task.getOnlyItems().isEmpty() ? null : "Only counts: " + String.join(", ", task.getOnlyItems()),
				task.getNote())
			.filter(Objects::nonNull);
	}

	private static String count(int number, String noun)
	{
		return QuantityFormatter.formatNumber(number) + " " + noun + (number == 1 ? "" : "s");
	}

	/** Null for a missing or unparseable time. */
	static Instant instant(String iso)
	{
		try
		{
			return iso == null ? null : Instant.parse(iso);
		}
		catch (DateTimeParseException e)
		{
			return null;
		}
	}

	/** Time of day, with the date when it is not today. */
	static String format(Instant time, Instant now, ZoneId zone)
	{
		var today = time.atZone(zone).toLocalDate().equals(now.atZone(zone).toLocalDate());
		return (today ? TIME : DAY_AND_TIME).format(time.atZone(zone));
	}

	/** Day and month, with the year when it is not this one. */
	private static String day(Instant time, Instant now, ZoneId zone)
	{
		var at = time.atZone(zone);
		return (at.getYear() == now.atZone(zone).getYear() ? DAY : DAY_AND_YEAR).format(at);
	}
}
