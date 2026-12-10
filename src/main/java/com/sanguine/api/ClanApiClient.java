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

	private final OkHttpClient httpClient;
	// for the POST: no retry on a failed connection and no redirects, so it is sent at most once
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
	 * Downloads the token's owner, the open bounties, their slayer standing, their rank and the
	 * members, one request after the other.
	 *
	 * @return cancels the download: once run, no further request is sent
	 */
	public Runnable fetch(HttpUrl baseUrl, Credentials credentials, Consumer<MemberData> onSuccess, Consumer<SyncFailure> onFailure)
	{
		var download = new Download(baseUrl, credentials);
		get(download, "me", body -> gson.fromJson(body, ApiMe.class), false, onFailure, me ->
			get(download, "bounties", list("bounties", ApiBounty[].class, ClanApiClient::complete), false, onFailure, bounties ->
				getSlayer(download, me, (slayer, slayerFailed) ->
					getRank(download, me, rank ->
						get(download, "members", list("members", ApiMember[].class, ClanApiClient::complete), false, onFailure, members ->
							onSuccess.accept(new MemberData(me, bounties, slayer, slayerFailed, rank, members)))))));
		return () -> download.getStopped().set(true);
	}

	/** A failed rank request does not fail the download; the rank is passed on as null. */
	private void getRank(Download download, ApiMe me, Consumer<ApiRank> then)
	{
		if (me.getDiscordId() == null)
		{
			then.accept(null);
			return;
		}
		get(download, "members/" + me.getDiscordId() + "/rank", object(ApiRank.class, ClanApiClient::complete), true,
			failure -> then.accept(null), then);
	}

	/**
	 * A failed slayer request does not fail the download.
	 *
	 * @param then receives the standing, null when there is none, and whether the request failed
	 */
	private void getSlayer(Download download, ApiMe me, BiConsumer<ApiSlayer, Boolean> then)
	{
		if (me.getDiscordId() == null)
		{
			then.accept(null, false);
			return;
		}
		get(download, "members/" + me.getDiscordId() + "/slayer", object(ApiSlayer.class, ClanApiClient::complete), true,
			failure -> then.accept(null, true), slayer -> then.accept(slayer, false));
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
		var wanted = new JsonObject();
		wanted.addProperty("skip", skip);
		if (replacing != null)
		{
			wanted.addProperty("replacing", replacing);
		}
		var request = request(baseUrl, credentials, "members/" + discordId + "/slayer/tasks")
			.post(RequestBody.create(JSON, gson.toJson(wanted)))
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

	/** Maps the {@code reason} of a 409 to an outcome. */
	private static TaskRoll.Outcome refusalOf(String reason)
	{
		if ("TASK_IN_HAND".equals(reason))
		{
			return TaskRoll.Outcome.TASK_IN_HAND;
		}
		if ("NO_SKIPS".equals(reason))
		{
			return TaskRoll.Outcome.NO_SKIPS;
		}
		if ("ALREADY_ROLLED".equals(reason))
		{
			return TaskRoll.Outcome.ALREADY_ROLLED;
		}
		if ("TASK_CHANGED".equals(reason))
		{
			return TaskRoll.Outcome.TASK_CHANGED;
		}
		return TaskRoll.Outcome.REFUSED;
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
				? Arrays.asList(items)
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
					// the API answers 404 when no slayer event is running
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

	private static Request.Builder request(HttpUrl baseUrl, Credentials credentials, String path)
	{
		return new Request.Builder()
			.url(baseUrl.newBuilder().addPathSegments(path).build())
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
		if (!response.isSuccessful())
		{
			log.debug("Clan API returned HTTP {} for {}", response.code(), response.request().url().encodedPath());
			return SyncFailure.SERVER_ERROR;
		}
		return null;
	}
}
