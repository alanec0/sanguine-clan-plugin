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

	private RefreshPolicy()
	{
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
