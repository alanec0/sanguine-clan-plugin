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
	/** Whether what is waiting on staff could not be asked for. */
	boolean approvalsFailed;
	/** Null when the API has no roster to check, or when {@link #rosterCheckFailed}. */
	ApiRosterCheck rosterCheck;
	/** Whether the roster check could not be asked for, which says nothing about whether there is one. */
	boolean rosterCheckFailed;

	/** Records of which every part was answered. */
	public ClanData(List<ApiMember> members, List<ApiKnownName> names, List<ApiApprovalQueue> approvals, ApiRosterCheck rosterCheck)
	{
		this(members, names, approvals, false, rosterCheck, false);
	}

	/** These records with each extra that could not be asked for taken from {@code earlier}. */
	ClanData keeping(ClanData earlier)
	{
		return new ClanData(members, names,
			approvalsFailed ? earlier.approvals : approvals, approvalsFailed && earlier.approvalsFailed,
			rosterCheckFailed ? earlier.rosterCheck : rosterCheck, rosterCheckFailed && earlier.rosterCheckFailed);
	}
}
