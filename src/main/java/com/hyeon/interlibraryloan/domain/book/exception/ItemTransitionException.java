package com.hyeon.interlibraryloan.domain.book.exception;

import com.hyeon.interlibraryloan.domain.book.type.ItemEvent;
import com.hyeon.interlibraryloan.domain.book.type.ItemStatus;

public class ItemTransitionException extends IllegalStateException {

	public ItemTransitionException(ItemStatus from, ItemEvent event) {
		super(from + " 상태의 자료에는 " + event + " 할 수 없습니다");
	}
}
