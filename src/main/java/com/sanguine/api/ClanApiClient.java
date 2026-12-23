package com.sanguine.api;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import javax.inject.Inject;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** The clan API over HTTP. Callbacks run on an OkHttp thread. */
@Slf4j
public class ClanApiClient
{
	private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
	private static final MediaType JPEG = MediaType.parse("image/jpeg");

	private final OkHttpClient httpClient;
	// no retries or redirects, so the slayer POST is sent at most once
	private final OkHttpClient onceOnlyClient;
	private final Gson gson;

	/** The address, credentials and stop flag shared by the requests of one download. */
	@Value
	private static class Download
	{
		HttpUrl baseUrl;
		Credentials credentials;
		AtomicBoolean stopped = new AtomicBoolean();
	}

	/** The body of POST /members/{id}/slayer/tasks. */
	@Value
	private static class TaskRequest
	{
		boolean skip;
		/** Left out of the body when null. */
		String replacing;
	}

	/** The body of POST /raid-groups. */
	@Value
	private static class NewRaidGroup
	{
		String metric;
		/** Left out of the body when null: the API then starts the group for any number. */
		Integer size;
		/** Left out of the body when null: the team then decides its rooms in the raid. */
		String route;
		/** Left out of the body when null: a raid without levels takes none. */
		Integer level;
		boolean split;
		/** Left out of the body when null: the leader gave none. */
		String intensity;
		/** Left out of the body when null, as in {@link RaidGroupJoin}: the API then takes any role, or no role on a route. */
		String role;
	}

	/** The body of PUT /raid-groups/{id}/members/{discordId}. */
	@Value
	private static class RaidGroupJoin
	{
		String role;
	}

	/** The body of PATCH /raid-groups/{id}. */
	@Value
	private static class RaidGroupState
	{
		boolean inRaid;
	}

	/** The body of POST /members/{id}/slayer/skip-purchases. */
	@Value
	private static class SkipPurchaseRequest
	{
		int quantity;
		/** The price per skip the member agreed to, so the API charges no other. */
		int price;
	}

	@Inject
	ClanApiClient(OkHttpClient httpClient, Gson gson)
	{
		this.httpClient = httpClient;
		this.onceOnlyClient = httpClient.newBuilder().retryOnConnectionFailure(false).followRedirects(false).build();
		this.gson = gson;
	}

	/** The token is only sent over HTTPS, or to localhost for an API run locally. */
	public static boolean isSafeForToken(HttpUrl baseUrl)
	{
		return baseUrl.isHttps() || "localhost".equals(baseUrl.host()) || "127.0.0.1".equals(baseUrl.host());
	}

	/**
	 * Downloads everything a sync shows, one request after the other. The events, announcements,
	 * point changes, raids and monthly leaderboard are optional: each is null when its request fails.
	 *
	 * @return cancels the download: once run, no further request is sent
	 */
	public Runnable fetch(HttpUrl baseUrl, Credentials credentials, Consumer<MemberData> onSuccess, Consumer<SyncFailure> onFailure)
	{
		var download = new Download(baseUrl, credentials);
		get(download, "me", body -> gson.fromJson(body, ApiMe.class), false, onFailure, me ->
			get(download, "bounties", list("bounties", ApiBounty[].class, ClanApiClient::complete), false, onFailure, bounties ->
				getSlayer(download, me, (slayer, slayerFailed) ->
					getOwn(download, me, "rank", object(ApiRank.class, ClanApiClient::complete), rank ->
						fetchRecords(download, me.isStaff(), onFailure, records ->
							getOptional(download, "events", list("events", ApiEvent[].class, ClanApiClient::complete), (events, eventsFailed) ->
								getOptional(download, "announcements", list("announcements", ApiAnnouncement[].class, ClanApiClient::complete), (announcements, announcementsFailed) ->
									getOwn(download, me, "points", list("changes", ApiPointChange[].class, ClanApiClient::complete), pointChanges ->
										getOwn(download, me, "raids", object(ApiRaids.class, ClanApiClient::complete), raids ->
											getOptional(download, "leaderboard?period=month", object(ApiMonthlyLeaderboard.class, ClanApiClient::complete), (monthly, monthlyFailed) ->
												onSuccess.accept(new MemberData(me, bounties, slayer, slayerFailed, rank, records, events, announcements, pointChanges, raids, monthly))))))))))));
		return () -> download.getStopped().set(true);
	}

	/** Optional, one of the member's own resources: null for a token that belongs to no member, and when the request fails. */
	private <T> void getOwn(Download download, ApiMe me, String resource, Function<JsonObject, T> read, Consumer<T> then)
	{
		if (me.getDiscordId() == null)
		{
			then.accept(null);
			return;
		}
		get(download, "members/" + me.getDiscordId() + "/" + resource, read, true, failure -> then.accept(null), then);
	}

	/** Optional: null when there is no standing, and when the request fails. */
	private void getSlayer(Download download, ApiMe me, BiConsumer<ApiSlayer, Boolean> then)
	{
		if (me.getDiscordId() == null)
		{
			then.accept(null, false);
			return;
		}
		getOptional(download, "members/" + me.getDiscordId() + "/slayer", object(ApiSlayer.class, ClanApiClient::complete), then);
	}

	/**
	 * The members and, for staff, the known names, the approval queues and the roster check. The
	 * last two are optional: one whose request fails is null and marked as failed.
	 */
	private void fetchRecords(Download download, boolean staff, Consumer<SyncFailure> onFailure, Consumer<ClanData> onSuccess)
	{
		get(download, "members", list("members", ApiMember[].class, ClanApiClient::complete), false, onFailure, members ->
		{
			if (!staff)
			{
				onSuccess.accept(new ClanData(members, List.of(), null, null));
				return;
			}
			get(download, "known-names", list("names", ApiKnownName[].class, ClanApiClient::complete), false, onFailure, names ->
				getOptional(download, "approvals", list("queues", ApiApprovalQueue[].class, ClanApiClient::complete), (queues, queuesFailed) ->
					getOptional(download, "roster-check", object(ApiRosterCheck.class, ClanApiClient::complete), (check, checkFailed) ->
						onSuccess.accept(new ClanData(members, names, queues, queuesFailed, check, checkFailed)))));
		});
	}

	public void uploadRoster(HttpUrl baseUrl, Credentials credentials, RosterUpload roster, Runnable onSuccess, Consumer<SyncFailure> onFailure)
	{
		var request = request(baseUrl, credentials, "roster-snapshots")
			.post(RequestBody.create(JSON, gson.toJson(roster)))
			.build();
		httpClient.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.debug("Clan roster upload failed", e);
				onFailure.accept(SyncFailure.NETWORK);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				SyncFailure failure;
				try (var r = response)
				{
					failure = failureOf(r);
				}
				if (failure == null)
				{
					onSuccess.run();
				}
				else
				{
					onFailure.accept(failure);
				}
			}
		});
	}

	/**
	 * Reports a raid the account finished in a party of clan members, for the clan points
	 * `/submitraid` pays. Every client in the party may report it: it is recorded once.
	 */
	public void reportRaid(HttpUrl baseUrl, Credentials credentials, RaidReport report, Consumer<RaidSubmission> onDone)
	{
		var request = request(baseUrl, credentials, "raids")
			.post(RequestBody.create(JSON, gson.toJson(report)))
			.build();
		httpClient.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.debug("Clan API raid report failed", e);
				onDone.accept(RaidSubmission.of(RaidSubmission.Outcome.UNKNOWN));
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				onDone.accept(submissionOf(response));
			}
		});
	}

	private RaidSubmission submissionOf(Response response)
	{
		try (var r = response)
		{
			switch (r.code())
			{
				// 200: a teammate's client reported it first
				case 200:
				case 201:
					return recorded(gson.fromJson(r.body().charStream(), JsonObject.class));
				case 401:
					return RaidSubmission.of(RaidSubmission.Outcome.UNAUTHORIZED);
				// 503: the clan has raid reports turned off
				case 422:
				case 503:
					return refused(gson.fromJson(r.body().charStream(), JsonObject.class));
				default:
					log.debug("Clan API returned HTTP {} for a raid report", r.code());
					return RaidSubmission.of(RaidSubmission.Outcome.UNKNOWN);
			}
		}
		catch (JsonParseException e)
		{
			log.debug("Clan API response for a raid report could not be read", e);
			return RaidSubmission.of(RaidSubmission.Outcome.UNKNOWN);
		}
	}

	/** UNKNOWN when the body does not name the raid. */
	private static RaidSubmission recorded(JsonObject body)
	{
		var raid = text(body, "raid");
		if (raid == null)
		{
			return RaidSubmission.of(RaidSubmission.Outcome.UNKNOWN);
		}
		var personalBest = body.get("personalBest");
		return new RaidSubmission(RaidSubmission.Outcome.RECORDED, raid,
			personalBest != null && personalBest.isJsonObject() ? text(personalBest.getAsJsonObject(), "id") : null);
	}

	/** UNKNOWN when the body does not say why. */
	private static RaidSubmission refused(JsonObject body)
	{
		var error = text(body, "error");
		return error == null ? RaidSubmission.of(RaidSubmission.Outcome.UNKNOWN) : new RaidSubmission(RaidSubmission.Outcome.REFUSED, error, null);
	}

	/** Sends the screenshot for a personal best a raid report filed. */
	public void sendPbScreenshot(HttpUrl baseUrl, Credentials credentials, String personalBestId, byte[] jpeg)
	{
		var request = request(baseUrl, credentials, "personal-bests/" + personalBestId + "/screenshot")
			.put(RequestBody.create(JPEG, jpeg))
			.build();
		httpClient.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.debug("Clan API screenshot upload failed", e);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				try (var r = response)
				{
					if (!r.isSuccessful())
					{
						log.debug("Clan API returned HTTP {} for a screenshot", r.code());
					}
				}
			}
		});
	}

	/**
	 * The raid finder's groups, which are checked more often than the rest is downloaded.
	 *
	 * @param onSuccess receives null while the clan has the raid finder turned off
	 */
	public void fetchRaidGroups(HttpUrl baseUrl, Credentials credentials, Consumer<ApiRaidGroups> onSuccess, Consumer<SyncFailure> onFailure)
	{
		get(new Download(baseUrl, credentials), "raid-groups", object(ApiRaidGroups.class, ClanApiClient::complete), true, onFailure, onSuccess);
	}

	/**
	 * Starts a raid group for the token's owner, puts them in one or takes them out of it, or as
	 * its leader takes someone else out, closes it to joins or reopens it. Sent at most once, so a
	 * group is not started twice.
	 */
	public void changeRaidGroup(HttpUrl baseUrl, Credentials credentials, String discordId, RaidGroupRequest change,
		Consumer<RaidGroupChange> onDone)
	{
		onceOnlyClient.newCall(raidGroupRequest(baseUrl, credentials, discordId, change).build()).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.debug("Clan API request for a raid group failed", e);
				onDone.accept(RaidGroupChange.of(RaidGroupChange.Outcome.UNKNOWN));
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				onDone.accept(groupChangeOf(response));
			}
		});
	}

	private Request.Builder raidGroupRequest(HttpUrl baseUrl, Credentials credentials, String discordId, RaidGroupRequest change)
	{
		if (change.getGroupId() == null)
		{
			var group = new NewRaidGroup(change.getMetric(), change.getSize(), change.getRoute(), change.getLevel(), change.isSplit(), change.getIntensity(), change.getRole());
			return request(baseUrl, credentials, "raid-groups").post(RequestBody.create(JSON, gson.toJson(group)));
		}
		if (change.getInRaid() != null)
		{
			return request(baseUrl, credentials, "raid-groups/" + change.getGroupId())
				.patch(RequestBody.create(JSON, gson.toJson(new RaidGroupState(change.getInRaid()))));
		}
		var member = change.getMemberId() == null ? discordId : change.getMemberId();
		var membership = request(baseUrl, credentials, "raid-groups/" + change.getGroupId() + "/members/" + member);
		return change.isLeaving()
			? membership.delete()
			: membership.put(RequestBody.create(JSON, gson.toJson(new RaidGroupJoin(change.getRole()))));
	}

	private RaidGroupChange groupChangeOf(Response response)
	{
		try (var r = response)
		{
			switch (r.code())
			{
				case 200:
				case 201:
				{
					var group = gson.fromJson(r.body().charStream(), ApiRaidGroups.Group.class);
					// every change but leaving and removing answers with the group
					return group == null || !complete(group)
						? RaidGroupChange.of(RaidGroupChange.Outcome.UNKNOWN)
						: new RaidGroupChange(RaidGroupChange.Outcome.DONE, group, null);
				}
				case 204:
					return RaidGroupChange.of(RaidGroupChange.Outcome.DONE);
				case 401:
					return RaidGroupChange.of(RaidGroupChange.Outcome.UNAUTHORIZED);
				// not a ranked member, the group closed or full, a raid or size the finder does not take, the finder turned off
				case 403:
				case 404:
				case 409:
				case 422:
				case 503:
				{
					var error = text(gson.fromJson(r.body().charStream(), JsonObject.class), "error");
					return error == null ? RaidGroupChange.of(RaidGroupChange.Outcome.UNKNOWN) : new RaidGroupChange(RaidGroupChange.Outcome.REFUSED, null, error);
				}
				default:
					log.debug("Clan API returned HTTP {} for a raid group", r.code());
					return RaidGroupChange.of(RaidGroupChange.Outcome.UNKNOWN);
			}
		}
		catch (JsonParseException e)
		{
			log.debug("Clan API response for a raid group could not be read", e);
			return RaidGroupChange.of(RaidGroupChange.Outcome.UNKNOWN);
		}
	}

	/**
	 * Asks for a slayer task for the token's owner, or with {@code skip} for a different one at
	 * the cost of a skip. Sent at most once, because a repeated request could spend two skips.
	 *
	 * @param replacing {@code assignedAt} of the task the member agreed to give up, so the API
	 *                  does nothing if they hold a different one by now; null with no task
	 */
	public void rollSlayerTask(HttpUrl baseUrl, Credentials credentials, String discordId, boolean skip, String replacing,
		Consumer<TaskRoll> onDone)
	{
		var request = request(baseUrl, credentials, "members/" + discordId + "/slayer/tasks")
			.post(RequestBody.create(JSON, gson.toJson(new TaskRequest(skip, replacing))))
			.build();
		onceOnlyClient.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.debug("Clan API request for a slayer task failed", e);
				onDone.accept(TaskRoll.of(TaskRoll.Outcome.UNKNOWN));
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				onDone.accept(rollOf(response));
			}
		});
	}

	private TaskRoll rollOf(Response response)
	{
		try (var r = response)
		{
			switch (r.code())
			{
				case 201:
				{
					var slayer = gson.fromJson(r.body().charStream(), ApiSlayer.class);
					// a 201 always carries the new task
					return slayer == null || !complete(slayer) || slayer.getTask() == null
						? TaskRoll.of(TaskRoll.Outcome.UNKNOWN)
						: new TaskRoll(TaskRoll.Outcome.ROLLED, slayer, null);
				}
				case 401:
					return TaskRoll.of(TaskRoll.Outcome.UNAUTHORIZED);
				case 403:
					return TaskRoll.of(TaskRoll.Outcome.NOT_ALLOWED);
				case 404:
					return TaskRoll.of(TaskRoll.Outcome.NO_EVENT);
				case 409:
				{
					var refusal = gson.fromJson(r.body().charStream(), JsonObject.class);
					return new TaskRoll(refusalOf(text(refusal, "reason")), null, text(refusal, "freeNewTaskAt"));
				}
				default:
					log.debug("Clan API returned HTTP {} for a slayer task", r.code());
					return TaskRoll.of(TaskRoll.Outcome.UNKNOWN);
			}
		}
		catch (JsonParseException e)
		{
			log.debug("Clan API response for a slayer task could not be read", e);
			return TaskRoll.of(TaskRoll.Outcome.UNKNOWN);
		}
	}

	/**
	 * Buys the token's owner task skips with their spendable clan points. Sent at most once,
	 * because a repeated request could buy them twice.
	 *
	 * @param price the price per skip the member was shown and agreed to; the API refuses any other
	 */
	public void buySlayerSkips(HttpUrl baseUrl, Credentials credentials, String discordId, int quantity, int price,
		Consumer<SkipPurchase> onDone)
	{
		var request = request(baseUrl, credentials, "members/" + discordId + "/slayer/skip-purchases")
			.post(RequestBody.create(JSON, gson.toJson(new SkipPurchaseRequest(quantity, price))))
			.build();
		onceOnlyClient.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.debug("Clan API request to buy slayer skips failed", e);
				onDone.accept(SkipPurchase.of(SkipPurchase.Outcome.UNKNOWN));
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				onDone.accept(purchaseOf(response));
			}
		});
	}

	private SkipPurchase purchaseOf(Response response)
	{
		try (var r = response)
		{
			switch (r.code())
			{
				case 201:
				{
					var body = gson.fromJson(r.body().charStream(), JsonObject.class);
					var slayer = body == null ? null : gson.fromJson(body, ApiSlayer.class);
					var bought = body == null || !body.has("bought") || !body.get("bought").isJsonObject() ? null : body.getAsJsonObject("bought");
					var quantity = whole(bought, "quantity");
					var cost = whole(bought, "cost");
					// a 201 always carries what was bought and the standing after it
					return slayer == null || !complete(slayer) || quantity == null || cost == null
						? SkipPurchase.of(SkipPurchase.Outcome.UNKNOWN)
						: new SkipPurchase(SkipPurchase.Outcome.BOUGHT, slayer, quantity, cost, null, null);
				}
				case 401:
					return SkipPurchase.of(SkipPurchase.Outcome.UNAUTHORIZED);
				case 403:
					return SkipPurchase.of(SkipPurchase.Outcome.NOT_ALLOWED);
				case 404:
					return SkipPurchase.of(SkipPurchase.Outcome.NO_EVENT);
				case 409:
				{
					var refusal = gson.fromJson(r.body().charStream(), JsonObject.class);
					var outcome = Stream.of(SkipPurchase.Outcome.COMPETITION_ACTIVE, SkipPurchase.Outcome.PRICE_CHANGED,
							SkipPurchase.Outcome.NOT_ENOUGH_POINTS, SkipPurchase.Outcome.NO_POINTS_RECORD)
						.filter(known -> known.name().equals(text(refusal, "reason")))
						.findFirst()
						.orElse(SkipPurchase.Outcome.REFUSED);
					var cost = whole(refusal, "cost");
					// the shortfall is shown only with both of its figures
					var spendable = cost == null ? null : whole(refusal, "spendableClanPoints");
					return new SkipPurchase(outcome, null, 0, cost == null ? 0 : cost, whole(refusal, "price"), spendable);
				}
				default:
					log.debug("Clan API returned HTTP {} for a skip purchase", r.code());
					return SkipPurchase.of(SkipPurchase.Outcome.UNKNOWN);
			}
		}
		catch (JsonParseException | IllegalStateException | ClassCastException e)
		{
			log.debug("Clan API response for a skip purchase could not be read", e);
			return SkipPurchase.of(SkipPurchase.Outcome.UNKNOWN);
		}
	}

	/** The whole number at {@code field}; null when there is none. */
	private static Integer whole(JsonObject body, String field)
	{
		var value = body == null ? null : body.get(field);
		if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
		{
			return null;
		}
		var number = value.getAsDouble();
		return number == Math.rint(number) ? (int) number : null;
	}

	/** The outcome named by the {@code reason} of a 409. */
	private static TaskRoll.Outcome refusalOf(String reason)
	{
		return Stream.of(TaskRoll.Outcome.TASK_IN_HAND, TaskRoll.Outcome.NO_SKIPS, TaskRoll.Outcome.ALREADY_ROLLED, TaskRoll.Outcome.TASK_CHANGED)
			.filter(outcome -> outcome.name().equals(reason))
			.findFirst()
			.orElse(TaskRoll.Outcome.REFUSED);
	}

	/** The string at {@code field}; null when there is none. */
	private static String text(JsonObject body, String field)
	{
		var value = body == null ? null : body.get(field);
		return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
	}

	/** Reads a response as {@code type}; null when it is not {@code complete}. */
	private <T> Function<JsonObject, T> object(Class<T> type, Predicate<T> complete)
	{
		return body ->
		{
			var read = gson.fromJson(body, type);
			return complete.test(read) ? read : null;
		};
	}

	/** Reads the array under {@code field} of a response; null when it is not there or an item is not {@code complete}. */
	private <T> Function<JsonObject, List<T>> list(String field, Class<T[]> type, Predicate<T> complete)
	{
		return body ->
		{
			var items = gson.fromJson(body.get(field), type);
			return items != null && Arrays.stream(items).allMatch(item -> item != null && complete.test(item))
				? List.of(items)
				: null;
		};
	}

	// The fields the API always sends. A response missing one is rejected here, so no other class checks for them.

	private static boolean complete(ApiBounty bounty)
	{
		return bounty.getId() != null && bounty.getTask() != null && complete(bounty.getTask());
	}

	private static boolean complete(ApiTask task)
	{
		return task.getBoss() != null && task.getAlsoCounts() != null && task.getOnlyItems() != null;
	}

	private static boolean complete(ApiMember member)
	{
		return member.getRsn() != null && member.getAlts() != null
			&& member.getAlts().stream().allMatch(alt -> alt != null && alt.getRsn() != null);
	}

	private static boolean complete(ApiSlayer slayer)
	{
		return slayer.getEvent() != null && slayer.getEvent().getName() != null
			&& (slayer.getTask() == null || complete(slayer.getTask()));
	}

	private static boolean complete(ApiRank rank)
	{
		return rank.getRankAbove() == null || rank.getRankAbove().getName() != null;
	}

	private static boolean complete(ApiEvent event)
	{
		return event.getTitle() != null;
	}

	private static boolean complete(ApiAnnouncement announcement)
	{
		return announcement.getAuthor() != null && announcement.getText() != null;
	}

	private static boolean complete(ApiPointChange change)
	{
		return change.getDescription() != null;
	}

	private static boolean complete(ApiRaids raids)
	{
		return raids.getPartners() != null
			&& raids.getPartners().stream().allMatch(partner -> partner != null && partner.getDiscordId() != null && partner.getLastRaid() != null);
	}

	private static boolean complete(ApiRaidGroups groups)
	{
		return groups.getGroups() != null && groups.getRaids() != null
			&& groups.getIntensities() != null && groups.getIntensities().stream().allMatch(intensity -> intensity != null && complete(intensity))
			&& groups.getGroups().stream().allMatch(group -> group != null && complete(group))
			&& groups.getRaids().stream().allMatch(raid -> raid != null && raid.getMetric() != null && raid.getName() != null && raid.getRolesBySize() != null
				&& raid.getRolesBySize().values().stream().allMatch(ClanApiClient::complete)
				&& raid.getRoutes() != null && raid.getRoutes().stream().allMatch(route -> route != null && complete(route)));
	}

	private static boolean complete(ApiRaidGroups.Group group)
	{
		return group.getId() != null && group.getRaid() != null && group.getMetric() != null && group.getMembers() != null
			&& complete(group.getOpenRoles()) && complete(group.getNeeds())
			&& (group.getRoute() == null || complete(group.getRoute()))
			&& (group.getIntensity() == null || complete(group.getIntensity()))
			&& group.getMembers().stream().allMatch(member -> member != null && member.getDiscordId() != null && member.getRsn() != null
				&& (member.getRole() == null || complete(member.getRole())));
	}

	private static boolean complete(List<ApiRaidGroups.Role> roles)
	{
		return roles != null && roles.stream().allMatch(role -> role != null && complete(role));
	}

	private static boolean complete(ApiRaidGroups.Route route)
	{
		return route.getId() != null && route.getLabel() != null && route.getRooms() != null && complete(route.getRoles());
	}

	private static boolean complete(ApiRaidGroups.Role role)
	{
		return role.getId() != null && role.getLabel() != null;
	}

	private static boolean complete(ApiRaidGroups.Intensity intensity)
	{
		return intensity.getId() != null && intensity.getLabel() != null;
	}

	private static boolean complete(ApiMonthlyLeaderboard monthly)
	{
		return monthly.getMonth() != null && monthly.getStandings() != null
			&& monthly.getStandings().stream().allMatch(standing -> standing != null && standing.getDiscordId() != null && standing.getRsn() != null);
	}

	private static boolean complete(ApiKnownName name)
	{
		return name.getRsn() != null && name.getKind() != null;
	}

	private static boolean complete(ApiApprovalQueue queue)
	{
		return queue.getLabel() != null;
	}

	private static boolean complete(ApiRosterCheck check)
	{
		return check.getNameChanges() != null && check.getLeftClan() != null
			&& check.getNameChanges().stream().allMatch(change -> change != null && change.getOldRsn() != null && change.getNewRsn() != null)
			&& check.getLeftClan().stream().allMatch(departed -> departed != null && departed.getRsn() != null);
	}

	/**
	 * A failed request for an extra does not fail the download.
	 *
	 * @param then receives what was read, null when there is none, and whether the request failed
	 */
	private <T> void getOptional(Download download, String path, Function<JsonObject, T> read, BiConsumer<T, Boolean> then)
	{
		get(download, path, read, true, failure -> then.accept(null, true), value -> then.accept(value, false));
	}

	/**
	 * Gets the JSON object at {@code path} and passes on the result of {@code read}. Does nothing
	 * for a stopped download.
	 *
	 * @param optional whether a 404 means there is nothing (passed on as null) and not a failure
	 */
	private <T> void get(Download download, String path, Function<JsonObject, T> read, boolean optional,
		Consumer<SyncFailure> onFailure, Consumer<T> onSuccess)
	{
		if (download.getStopped().get())
		{
			return;
		}
		httpClient.newCall(request(download.getBaseUrl(), download.getCredentials(), path).build()).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.debug("Clan API request for {} failed", path, e);
				onFailure.accept(SyncFailure.NETWORK);
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				T result = null;
				SyncFailure failure = null;
				var absent = false;
				try (var r = response)
				{
					// the API answers 404 when an extra is not there: no event running, no roster yet
					absent = optional && r.code() == 404;
					failure = absent ? null : failureOf(r);
					if (failure == null && !absent)
					{
						var body = gson.fromJson(r.body().charStream(), JsonObject.class);
						result = body == null ? null : read.apply(body);
					}
				}
				catch (JsonParseException e)
				{
					log.debug("Clan API response for {} could not be read", path, e);
					failure = SyncFailure.SERVER_ERROR;
				}

				if (failure != null || (result == null && !absent))
				{
					onFailure.accept(failure != null ? failure : SyncFailure.SERVER_ERROR);
					return;
				}
				onSuccess.accept(result);
			}
		});
	}

	/** @param path under the API address, and an optional query after a {@code ?}, e.g. {@code leaderboard?period=month} */
	private static Request.Builder request(HttpUrl baseUrl, Credentials credentials, String path)
	{
		var parts = path.split("\\?", 2);
		var url = baseUrl.newBuilder().addPathSegments(parts[0]);
		if (parts.length > 1)
		{
			url.encodedQuery(parts[1]);
		}
		return new Request.Builder()
			.url(url.build())
			.header("Authorization", "Bearer " + credentials.getToken())
			.header("X-Account-Name", credentials.getAccountName());
	}

	/** Null for a usable response. */
	private static SyncFailure failureOf(Response response)
	{
		if (response.code() == 401)
		{
			return SyncFailure.UNAUTHORIZED;
		}
		// a valid token without staff access, on a staff resource
		if (response.code() == 403)
		{
			return SyncFailure.FORBIDDEN;
		}
		if (!response.isSuccessful())
		{
			log.debug("Clan API returned HTTP {} for {}", response.code(), response.request().url().encodedPath());
			return SyncFailure.SERVER_ERROR;
		}
		return null;
	}
}
