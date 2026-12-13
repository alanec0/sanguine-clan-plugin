package com.sanguine.api;

import java.util.List;
import lombok.Value;

/** Who the member has raided with in approved /submitraid raids, from GET /members/{id}/raids. */
@Value
public class ApiRaids
{
	/** Approved raids the member was on. */
	int raids;
	/** Most raids together first. */
	List<Partner> partners;
	/** The Wise Old Man metrics of the raids /submitraid takes. */
	List<String> submittableRaids;
	/** The Discord channel /submitraid is run in; null when the API has none. */
	String submitUrl;

	@Value
	public static class Partner
	{
		String discordId;
		/** The name they go by now; null once they are no longer a clan member. */
		String rsn;
		/** Approved raids the two were on together. */
		int raids;
		/** ISO time of the newest of them. */
		String lastRaidAt;
		/** e.g. "Theatre of Blood (Hard Mode)" */
		String lastRaid;
		/** The Wise Old Man metric of the newest of them. */
		String lastRaidMetric;
	}
}
