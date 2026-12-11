package com.sanguine;

import static com.sanguine.Fixtures.NOW;
import java.time.Duration;
import java.time.Instant;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class RefreshPolicyTest
{
	private static final Duration INTERVAL = Duration.ofMinutes(30);

	private static Instant ago(Duration duration)
	{
		return NOW.minus(duration);
	}

	private static boolean dueAfterFailures(int failures, Duration sinceLastAttempt)
	{
		return RefreshPolicy.syncDue(null, ago(sinceLastAttempt), failures, INTERVAL, NOW);
	}

	@Test
	public void theFirstSyncIsDueStraightAway()
	{
		assertTrue(RefreshPolicy.syncDue(null, null, 0, INTERVAL, NOW));
	}

	@Test
	public void afterASuccessTheNextSyncWaitsAFullInterval()
	{
		assertFalse(RefreshPolicy.syncDue(ago(Duration.ofMinutes(29)), ago(Duration.ofMinutes(29)), 0, INTERVAL, NOW));
		assertTrue(RefreshPolicy.syncDue(ago(INTERVAL), ago(INTERVAL), 0, INTERVAL, NOW));
	}

	@Test
	public void twoSyncsAreNeverLessThanAMinuteApart()
	{
		// data was dropped (the settings changed) seconds after a download
		assertFalse(RefreshPolicy.syncDue(null, ago(Duration.ofSeconds(59)), 0, INTERVAL, NOW));
		assertTrue(RefreshPolicy.syncDue(null, ago(Duration.ofSeconds(60)), 0, INTERVAL, NOW));
	}

	@Test
	public void failuresBackOffByDoubling()
	{
		assertFalse(dueAfterFailures(1, Duration.ofSeconds(59)));
		assertTrue(dueAfterFailures(1, Duration.ofMinutes(1)));
		assertFalse(dueAfterFailures(3, Duration.ofSeconds(239)));
		assertTrue(dueAfterFailures(3, Duration.ofMinutes(4)));
	}

	@Test
	public void theBackOffIsCappedAtTheRefreshInterval()
	{
		assertFalse(dueAfterFailures(500, Duration.ofMinutes(29)));
		assertTrue(dueAfterFailures(500, INTERVAL));
	}

	@Test
	public void aFailureAfterEarlierDataBacksOffFromTheAttemptNotTheData()
	{
		assertFalse(RefreshPolicy.syncDue(ago(Duration.ofHours(2)), ago(Duration.ofSeconds(5)), 1, INTERVAL, NOW));
	}

	@Test
	public void elapsedCountsFromTheGivenMomentAndNothingBeforeMeansYes()
	{
		assertTrue(RefreshPolicy.elapsed(null, RefreshPolicy.UPLOAD_SPACING, NOW));
		assertFalse(RefreshPolicy.elapsed(ago(Duration.ofMinutes(9)), RefreshPolicy.UPLOAD_SPACING, NOW));
		assertTrue(RefreshPolicy.elapsed(ago(Duration.ofMinutes(10)), RefreshPolicy.UPLOAD_SPACING, NOW));
	}
}
