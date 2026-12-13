package com.sanguine.api;

import lombok.Value;

/** The result of asking the API to buy task skips with clan points. */
@Value
public class SkipPurchase
{
	public enum Outcome
	{
		/** The skips were bought; {@link SkipPurchase#slayer} holds the standing after it. */
		BOUGHT,
		/** A competition is running, and competitions sell no skips. */
		COMPETITION_ACTIVE,
		/** The price is not the one the member agreed to; {@link SkipPurchase#price} holds the new one. */
		PRICE_CHANGED,
		NOT_ENOUGH_POINTS,
		/** The member has no points record yet. */
		NO_POINTS_RECORD,
		/** Refused for a reason this version does not know; nothing was bought. */
		REFUSED,
		NO_EVENT,
		/** The member holds no rank yet; the Discord command requires one too. */
		NOT_ALLOWED,
		UNAUTHORIZED,
		/** No answer or an unreadable one, so the skips may or may not have been bought. */
		UNKNOWN
	}

	Outcome outcome;
	/** With {@link Outcome#BOUGHT}: the member's standing after the purchase. Null otherwise. */
	ApiSlayer slayer;
	/** With {@link Outcome#BOUGHT}: how many were bought. */
	int quantity;
	/** With {@link Outcome#BOUGHT} and {@link Outcome#NOT_ENOUGH_POINTS}: the clan points the purchase costs or would cost. */
	int cost;
	/** With {@link Outcome#PRICE_CHANGED}: the price per skip now; null otherwise. */
	Integer price;
	/** With {@link Outcome#NOT_ENOUGH_POINTS}: the clan points the member has to spend, sent only with {@link #cost}; null otherwise. */
	Integer spendableClanPoints;

	public static SkipPurchase of(Outcome outcome)
	{
		return new SkipPurchase(outcome, null, 0, 0, null, null);
	}
}
