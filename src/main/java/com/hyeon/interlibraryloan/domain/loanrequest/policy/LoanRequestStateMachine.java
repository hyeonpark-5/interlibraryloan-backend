package com.hyeon.interlibraryloan.domain.loanrequest.policy;

import static com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation.BORROWING_LIBRARIAN;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation.FAMILY;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation.LENDING_LIBRARIAN;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation.OTHER_LIBRARIAN;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation.REQUESTER;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation.RETURN_LIBRARIAN;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation.SYSTEM;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.ARRIVE;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.CANCEL;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.CHECK_IN;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.CHECK_OUT;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.COMPLETE;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.EXPIRE_PICKUP;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.MARK_UNFULFILLABLE;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.REPORT_LOST;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.REQUEST;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.RESUME;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.RETURN_SHIP;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction.SHIP;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus.ARRIVED;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus.CANCELLED;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus.COMPLETED;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus.LOST;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus.ON_LOAN;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus.REQUESTED;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus.RETURNED;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus.RETURN_SHIPPED;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus.SHIPPED;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus.UNCLAIMED;
import static com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus.UNFULFILLABLE;

import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException;
import com.hyeon.interlibraryloan.domain.loanrequest.exception.LoanRequestTransitionException.Rejection;
import com.hyeon.interlibraryloan.domain.loanrequest.type.ActorRelation;
import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonActorScope;
import com.hyeon.interlibraryloan.domain.loanrequest.type.CancelReasonCode;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestAction;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 상호대차 요청 상태머신. 지금 상태에서 이 행동이 가능한지, 이 관계의 사람이 해도 되는지 판단하고 다음 상태를 정한다.
 * <p>
 * 표에 없는 전환은 모두 거부한다. 원본 표는 .claude/skills/loan-request-state/references/transitions.md다.
 * Spring과 DB에 의존하지 않는다.
 */
public final class LoanRequestStateMachine {

	private record Key(LoanRequestStatus from, LoanRequestAction action) {
	}

	private record Rule(LoanRequestStatus to, Set<ActorRelation> allowed) {
	}

	/** 행동마다 추가 입력이 필요해서 전용 메서드로만 처리하는 행동 */
	private static final Set<LoanRequestAction> DEDICATED_ACTIONS = EnumSet.of(REQUEST, MARK_UNFULFILLABLE, CANCEL, CHECK_OUT, CHECK_IN);

	/** 대출 받는 사람이 될 수 있는 관계 (BR-15, BR-16 가족 대리 수령) */
	private static final Set<ActorRelation> RECEIVERS = EnumSet.of(REQUESTER, FAMILY);

	private static final Map<Key, Rule> RULES = Map.ofEntries(
			rule(REQUESTED, SHIP, SHIPPED, LENDING_LIBRARIAN),
			rule(REQUESTED, MARK_UNFULFILLABLE, UNFULFILLABLE, LENDING_LIBRARIAN),
			rule(REQUESTED, CANCEL, CANCELLED, REQUESTER, BORROWING_LIBRARIAN, LENDING_LIBRARIAN),
			rule(UNFULFILLABLE, RESUME, REQUESTED, LENDING_LIBRARIAN),
			rule(UNFULFILLABLE, CANCEL, CANCELLED, REQUESTER, BORROWING_LIBRARIAN, LENDING_LIBRARIAN),
			rule(SHIPPED, ARRIVE, ARRIVED, BORROWING_LIBRARIAN),
			rule(ARRIVED, CHECK_OUT, ON_LOAN, BORROWING_LIBRARIAN),
			rule(ARRIVED, EXPIRE_PICKUP, UNCLAIMED, SYSTEM, BORROWING_LIBRARIAN),
			// 제공관에서 반납받으면 checkIn()이 다음 상태를 COMPLETED로 바꾼다
			rule(ON_LOAN, CHECK_IN, RETURNED, BORROWING_LIBRARIAN, LENDING_LIBRARIAN, OTHER_LIBRARIAN),
			rule(ON_LOAN, REPORT_LOST, LOST, BORROWING_LIBRARIAN),
			rule(RETURNED, RETURN_SHIP, RETURN_SHIPPED, RETURN_LIBRARIAN),
			rule(UNCLAIMED, RETURN_SHIP, RETURN_SHIPPED, BORROWING_LIBRARIAN),
			rule(RETURN_SHIPPED, COMPLETE, COMPLETED, LENDING_LIBRARIAN));

	private LoanRequestStateMachine() {
	}

	/** 신청. 신청자 본인만 할 수 있다. 사전 차단 검사는 신청 서비스가 먼저 한다. */
	public static LoanRequestStatus request(ActorRelation relation) {
		Objects.requireNonNull(relation, "relation");
		if (relation != REQUESTER) {
			throw new LoanRequestTransitionException(Rejection.NOT_PERMITTED,
					relation + "은(는) 상호대차를 신청할 수 없습니다");
		}
		return REQUESTED;
	}

	/**
	 * 추가 입력이 필요 없는 행동. 신청, 취소, 대출은 전용 메서드를 쓴다.
	 */
	public static LoanRequestStatus transit(LoanRequestStatus from, LoanRequestAction action, ActorRelation relation) {
		Objects.requireNonNull(action, "action");
		if (DEDICATED_ACTIONS.contains(action)) {
			throw new IllegalArgumentException(action + "은(는) 전용 메서드로 처리해야 합니다");
		}
		return resolve(from, action, relation).to();
	}

	/**
	 * 발송 불가 확인. 제공관 사서가 서가에 없거나 훼손된 것을 확인하고 제공관 사유를 기록한다.
	 * 요청은 취소되지 않고 이용자의 취소를 기다린다.
	 */
	public static LoanRequestStatus markUnfulfillable(LoanRequestStatus from, CancelReasonCode reason,
			ActorRelation relation) {
		Objects.requireNonNull(reason, "reason");
		Rule rule = resolve(from, MARK_UNFULFILLABLE, relation);
		if (reason.getScope() != CancelReasonActorScope.LENDER) {
			throw new LoanRequestTransitionException(Rejection.CANCEL_REASON_NOT_ALLOWED,
					reason + "은(는) 발송 불가 사유가 아닙니다");
		}
		return rule.to();
	}

	/**
	 * 취소.
	 * <p>
	 * 발송 전(REQUESTED)에는 관계에 맞는 사유만 고를 수 있다.
	 * 발송 불가 확인(UNFULFILLABLE) 뒤에는 누가 취소하든 확인 때 기록한 제공관 사유를 넘긴다.
	 * 그래야 이용자가 취소해도 자료가 그 사유대로 처리된다.
	 */
	public static LoanRequestStatus cancel(LoanRequestStatus from, CancelReasonCode reason, ActorRelation relation) {
		Objects.requireNonNull(reason, "reason");
		Rule rule = resolve(from, CANCEL, relation);
		boolean reasonAllowed = from == UNFULFILLABLE
				? reason.getScope() == CancelReasonActorScope.LENDER
				: reason.getScope().permits(relation);
		if (!reasonAllowed) {
			throw new LoanRequestTransitionException(Rejection.CANCEL_REASON_NOT_ALLOWED,
					relation + "은(는) " + from + " 상태에서 " + reason + " 사유로 취소할 수 없습니다");
		}
		return rule.to();
	}

	/** 대출 처리. 받는 사람은 신청자 본인이나 가족이어야 한다. */
	public static LoanRequestStatus checkOut(LoanRequestStatus from, ActorRelation relation, ActorRelation receiver) {
		Objects.requireNonNull(receiver, "receiver");
		Rule rule = resolve(from, CHECK_OUT, relation);
		if (!RECEIVERS.contains(receiver)) {
			throw new LoanRequestTransitionException(Rejection.INVALID_RECEIVER,
					receiver + "에게는 대출할 수 없습니다. 신청자 본인이나 가족만 받을 수 있습니다");
		}
		return rule.to();
	}

	/**
	 * 반납. 상호대차 참여 도서관이면 어디서나 받는다. 대신 반납하는 사람도 되므로 반납자는 확인하지 않는다.
	 * <p>
	 * 제공관에서 받으면 돌려보낼 필요가 없어 그 자리에서 검수하고 바로 완료한다.
	 * 그 외 도서관에서 받으면 반납됨이 되고, 반납받은 도서관이 제공관으로 회송한다.
	 */
	public static LoanRequestStatus checkIn(LoanRequestStatus from, ActorRelation relation) {
		Rule rule = resolve(from, CHECK_IN, relation);
		return relation == LENDING_LIBRARIAN ? COMPLETED : rule.to();
	}

	/** 지금 이 관계의 사람이 할 수 있는 행동. 상세 화면의 버튼 목록에 쓴다. */
	public static Set<LoanRequestAction> availableActions(LoanRequestStatus status, ActorRelation relation) {
		Objects.requireNonNull(status, "status");
		Objects.requireNonNull(relation, "relation");
		Set<LoanRequestAction> actions = EnumSet.noneOf(LoanRequestAction.class);
		RULES.forEach((key, rule) -> {
			if (key.from() == status && rule.allowed().contains(relation)) {
				actions.add(key.action());
			}
		});
		return actions;
	}

	private static Rule resolve(LoanRequestStatus from, LoanRequestAction action, ActorRelation relation) {
		Objects.requireNonNull(from, "from");
		Objects.requireNonNull(relation, "relation");
		Rule rule = RULES.get(new Key(from, action));
		if (rule == null) {
			throw new LoanRequestTransitionException(Rejection.INVALID_STATE,
					from + " 상태에서는 " + action + " 할 수 없습니다");
		}
		if (!rule.allowed().contains(relation)) {
			throw new LoanRequestTransitionException(Rejection.NOT_PERMITTED,
					relation + "은(는) " + from + " 상태에서 " + action + " 할 수 없습니다");
		}
		return rule;
	}

	private static Map.Entry<Key, Rule> rule(LoanRequestStatus from, LoanRequestAction action,
			LoanRequestStatus to, ActorRelation first, ActorRelation... rest) {
		return Map.entry(new Key(from, action), new Rule(to, EnumSet.of(first, rest)));
	}
}
