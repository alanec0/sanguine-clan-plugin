package com.sanguine;

import com.sanguine.api.ApiBounty;
import com.sanguine.api.ApiSlayer;
import com.sanguine.api.ApiTask;
import com.sanguine.api.MemberData;
import com.sanguine.api.TaskRoll;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import lombok.Value;
import lombok.With;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.hiscore.HiscoreSkillType;
import net.runelite.client.util.QuantityFormatter;

/** The member's standing, slayer task and the open bounties, as display text. */
@Value
class MemberOverview
{
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);
	private static final DateTimeFormatter DAY_AND_TIME = DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.ENGLISH);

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

	/** The button under the slayer task. */
	@Value
	static class TaskAction
	{
		boolean skip;
		String label;
		/** Confirmation prompt; null when there is no task to give up. */
		String confirmation;
		/** {@code assignedAt} of the task in hand, sent so the API replaces only that task; null with none. */
		String replacing;
	}

	@Value
	static class Stat
	{
		String label;
		String value;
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
	/** Null when no task can be requested: no event, or a task in hand and no skip available. */
	@With
	TaskAction taskAction;

	static MemberOverview of(MemberData data, Instant now, ZoneId zone)
	{
		var bounties = data.getBounties().stream().map(bounty -> card(bounty, now, zone)).collect(Collectors.toList());
		var stats = stats(data);
		var earned = data.getRank();
		var above = earned == null ? null : earned.getRankAbove();
		var shown = earned == null ? null : earned.getShownRank();
		var progress = above == null ? null : new Progress(
			shown == null ? "" : shown,
			above.getName(),
			QuantityFormatter.formatNumber(above.getPointsNeeded()) + " to " + above.getName(),
			(int) Math.min(99, Math.round(100 * above.getProgress())));
		var rank = above == null && shown != null ? "Rank: " + shown : null;
		var slayer = data.getSlayer();
		if (slayer == null)
		{
			String why;
			if (data.getMe().getDiscordId() == null)
			{
				why = "This token is not a clan member's own, so it has no slayer task. Get yours with /apitoken create in the clan Discord.";
			}
			else if (data.isSlayerFailed())
			{
				why = "Your slayer standing could not be loaded. It is asked for again with the next refresh.";
			}
			else
			{
				why = "No slayer event is running.";
			}
			return new MemberOverview(stats, progress, rank, null, Collections.singletonList(why), bounties, null);
		}

		Card task = null;
		var notes = new ArrayList<String>();
		if (slayer.getTask() != null)
		{
			var details = new ArrayList<String>();
			addRules(slayer.getTask(), details);
			var free = instant(slayer.getTask().getFreeNewTaskAt());
			if (free != null)
			{
				details.add(free.isAfter(now) ? "Free new task from " + format(free, now, zone) : "A free new task is available");
			}
			task = new Card(null, slayer.getTask().getBoss(), sprite(slayer.getTask()), details);
		}
		else
		{
			notes.add("No task in hand.");
		}
		notes.add(count(slayer.getTasksCompleted(), "task") + " completed, " + count(slayer.getSkips(), "skip"));

		var event = slayer.getEvent();
		var ends = instant(event.getEndsAt());
		if (ends != null && event.isCompetition())
		{
			notes.add(event.getName() + " ends " + format(ends, now, zone));
		}
		return new MemberOverview(stats, progress, rank, task, notes, bounties, taskAction(slayer, now));
	}

	private static Card card(ApiBounty bounty, Instant now, ZoneId zone)
	{
		var details = new ArrayList<String>();
		var reward = count(bounty.getRewardClanPoints(), "clan point");
		details.add(bounty.getMaxWinners() > 1
			? reward + " each, " + bounty.getSlotsRemaining() + " of " + bounty.getMaxWinners() + " left"
			: reward);
		var ends = instant(bounty.getExpiresAt());
		if (bounty.getExpiresAt() == null)
		{
			details.add("Open until claimed");
		}
		else if (ends != null)
		{
			details.add("Ends " + format(ends, now, zone));
		}
		addRules(bounty.getTask(), details);
		return new Card(bounty.getId(), bounty.getTask().getBoss(), sprite(bounty.getTask()), details);
	}

	private static List<Stat> stats(MemberData data)
	{
		var stats = new ArrayList<Stat>();
		for (var member : data.getRecords().getMembers())
		{
			if (member.getDiscordId() != null && member.getDiscordId().equals(data.getMe().getDiscordId()) && member.getPoints() != null)
			{
				stats.add(new Stat("Points", QuantityFormatter.formatNumber(member.getPoints())));
				if (member.getClanPoints() != null)
				{
					stats.add(new Stat("Clan points", QuantityFormatter.formatNumber(member.getClanPoints())));
				}
			}
		}
		return stats;
	}

	/** The API's metric is the lower-case name of the boss's {@link HiscoreSkill}. */
	private static Integer sprite(ApiTask task)
	{
		try
		{
			var boss = task.getMetric() == null ? null : HiscoreSkill.valueOf(task.getMetric().toUpperCase(Locale.ENGLISH));
			return boss == null || boss.getType() != HiscoreSkillType.BOSS ? null : boss.getSpriteId();
		}
		catch (IllegalArgumentException e)
		{
			return null;
		}
	}

	/** Chooses the button by the API's rules. The API still decides, so the request can be refused. */
	private static TaskAction taskAction(ApiSlayer slayer, Instant now)
	{
		var inHand = slayer.getTask();
		if (inHand == null)
		{
			return new TaskAction(false, "Get a task", null, null);
		}
		var boss = inHand.getBoss();
		var assigned = inHand.getAssignedAt();
		var free = instant(inHand.getFreeNewTaskAt());
		if (free != null && !free.isAfter(now))
		{
			return new TaskAction(false, "Get a new task", "Give up " + boss + " for a new task? Your free new task is available, so this costs no skip.", assigned);
		}
		if (inHand.isSkipIsFree())
		{
			return new TaskAction(true, "Skip task (free)", "Skip " + boss + " for a different task? Skipping this one costs no skip.", assigned);
		}
		if (slayer.getSkips() > 0)
		{
			return new TaskAction(true, "Skip task", "Skip " + boss + " for a different task? This spends "
				+ (slayer.getSkips() == 1 ? "your last skip." : "one of your " + slayer.getSkips() + " skips."), assigned);
		}
		return null;
	}

	/** The message for a task request that was refused or got no answer. */
	static String taskNotice(TaskRoll roll, Instant now, ZoneId zone)
	{
		var free = instant(roll.getFreeNewTaskAt());
		var freeFrom = free == null ? "" : " A new task is free from " + format(free, now, zone) + ".";
		switch (roll.getOutcome())
		{
			case TASK_IN_HAND:
				return "You still have a task." + freeFrom;
			case NO_SKIPS:
				return "You have no skips left." + freeFrom;
			case ALREADY_ROLLED:
				return "You were given a task a moment ago.";
			case TASK_CHANGED:
				return "Your task was no longer the one shown here, so nothing was changed.";
			case REFUSED:
				return "The clan API refused the request, so your task was not changed.";
			case NO_EVENT:
				return "No slayer event is running.";
			case NOT_ALLOWED:
				return "The Slayer Master only gives tasks to clan members who hold a rank.";
			default:
				return "The clan API gave no answer, so your task may or may not have changed.";
		}
	}

	/** Adds the other bosses that count, the item restriction and the note. */
	private static void addRules(ApiTask task, List<String> details)
	{
		if (!task.getAlsoCounts().isEmpty())
		{
			details.add("Also counts: " + String.join(", ", task.getAlsoCounts()));
		}
		if (!task.getOnlyItems().isEmpty())
		{
			details.add("Only counts: " + String.join(", ", task.getOnlyItems()));
		}
		if (task.getNote() != null)
		{
			details.add(task.getNote());
		}
	}

	private static String count(int number, String noun)
	{
		return number + " " + noun + (number == 1 ? "" : "s");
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
	private static String format(Instant time, Instant now, ZoneId zone)
	{
		var today = time.atZone(zone).toLocalDate().equals(now.atZone(zone).toLocalDate());
		return (today ? TIME : DAY_AND_TIME).format(time.atZone(zone));
	}
}
