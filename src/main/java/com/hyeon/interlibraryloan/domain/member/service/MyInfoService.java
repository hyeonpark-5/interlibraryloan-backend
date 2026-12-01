package com.hyeon.interlibraryloan.domain.member.service;

import com.hyeon.interlibraryloan.domain.member.dto.response.MyInfoResponse;
import com.hyeon.interlibraryloan.global.common.Actor;

/**
 * 지금 요청한 사람이 누구인지 알려준다.
 */
public interface MyInfoService {

	/**
	 * 행위자의 계정, 이름, 도서관 정보.
	 * 행위자는 이미 확인된 계정으로 만들어지므로 여기서 다시 거절하는 경우는 없다.
	 */
	MyInfoResponse myInfo(Actor actor);
}
