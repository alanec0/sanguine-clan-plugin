package com.sanguine;

import java.time.Duration;
import java.time.Instant;

/** The spacing of downloads from the clan API. */
final class RefreshPolicy
{
	/** Minimum time between any two downloads, and before the first retry. */
	static final Duration MIN_SPACING = Duration.ofMinutes(1);
	/** Between two roster uploads, failed or not. */
	static final Duration UPLOAD_SPACING = Duration.ofMinutes(10);

	/** Between two checks of the raid finder's groups: a little under a minute, so the once-a-minute recheck always finds one due. */
	static final Duration RAID_GROUP_SPACING = Duration.ofSeconds(50);
	/**
	 * The longest wait between two checks after a failure: they wait 1 minute, then 2. The clan API
	 * closes a group whose leader has not checked for 10 minutes, so a short outage must not keep a
	 * leader silent for long.
	 */
	static final Duration RAID_GROUP_RETRY_MAX = Duration.ofMinutes(2);

	private RefreshPolicy()
	{
	}

	/** Whether the raid finder's groups are due a check. While the clan has the finder turned off, that is once per {@code interval}. */
	static boolean raidGroupsDue(Instant lastCheck, int consecutiveFailures, boolean finderOff, Duration interval, Instant now)
	{
		return consecutiveFailures > 0
			? syncDue(null, lastCheck, consecutiveFailures, RAID_GROUP_RETRY_MAX, now)
			: elapsed(lastCheck, finderOff ? interval : RAID_GROUP_SPACING, now);
	}

	static boolean elapsed(Instant since, Duration wait, Instant now)
	{
		return since == null || !now.isBefore(since.plus(wait));
	}

	/**
	 * Whether an automatic download may start: once per interval, and after a failure only
	 * after a wait that doubles with each further failure (1, 2, 4... minutes, up to the interval).
	 */
	static boolean syncDue(Instant lastSuccess, Instant lastAttempt, int consecutiveFailures, Duration interval, Instant now)
	{
		if (consecutiveFailures > 0)
		{
			// the shift is bounded so it cannot overflow
			var retry = MIN_SPACING.multipliedBy(1L << Math.min(consecutiveFailures - 1, 20));
			return elapsed(lastAttempt, retry.compareTo(interval) > 0 ? interval : retry, now);
		}
		return elapsed(lastAttempt, MIN_SPACING, now) && elapsed(lastSuccess, interval, now);
	}
}
