package com.sanguine.api;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Value;

/** The clan's records. */
@Value
@AllArgsConstructor
public class ClanData
{
	List<ApiMember> members;
	/** Empty for a member who is not staff. */
	List<ApiKnownName> names;
	/** Null when the API cannot say what is waiting on staff, or when {@link #approvalsFailed}. */
	List<ApiApprovalQueue> approvals;
	/** Whether the approvals request failed. */
	boolean approvalsFailed;
	/** Null when the API has no roster to check, or when {@link #rosterCheckFailed}. */
	ApiRosterCheck rosterCheck;
	/** Whether the roster check request failed, so it is unknown whether there is one. */
	boolean rosterCheckFailed;

	/** Records with no failed request. */
	public ClanData(List<ApiMember> members, List<ApiKnownName> names, List<ApiApprovalQueue> approvals, ApiRosterCheck rosterCheck)
	{
		this(members, names, approvals, false, rosterCheck, false);
	}

	/** These records, with each extra whose request failed taken from {@code earlier}. */
	ClanData keeping(ClanData earlier)
	{
		return new ClanData(members, names,
			approvalsFailed ? earlier.approvals : approvals, approvalsFailed && earlier.approvalsFailed,
			rosterCheckFailed ? earlier.rosterCheck : rosterCheck, rosterCheckFailed && earlier.rosterCheckFailed);
	}
}
