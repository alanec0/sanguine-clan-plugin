package com.sanguine.api;

import lombok.Value;

/** The result of asking the API for a slayer task. */
@Value
public class TaskRoll
{
	public enum Outcome
	{
		/** A task was assigned; {@link TaskRoll#slayer} holds it. */
		ROLLED,
		/** The current task stays: a free one is not due and no skip was requested. */
		TASK_IN_HAND,
		/** A skip was requested and the member has none. */
		NO_SKIPS,
		/** A concurrent request from this member was answered first; its task is the current one. */
		ALREADY_ROLLED,
		/** The task the member agreed to give up is no longer the current one, so nothing was done. */
		TASK_CHANGED,
		/** Refused for a reason this version does not know; nothing was done. */
		REFUSED,
		NO_EVENT,
		/** The member holds no rank yet; the Discord command requires one too. */
		NOT_ALLOWED,
		/** The API rejected the token. */
		UNAUTHORIZED,
		/** No answer or an unreadable one, so the task may or may not have changed. */
		UNKNOWN
	}

	Outcome outcome;
	/** With {@link Outcome#ROLLED}: the member's standing, including the new task. Null otherwise. */
	ApiSlayer slayer;
	/** With {@link Outcome#TASK_IN_HAND} and {@link Outcome#NO_SKIPS}: the ISO time from which a new task is free. */
	String freeNewTaskAt;

	public static TaskRoll of(Outcome outcome)
	{
		return new TaskRoll(outcome, null, null);
	}
}
