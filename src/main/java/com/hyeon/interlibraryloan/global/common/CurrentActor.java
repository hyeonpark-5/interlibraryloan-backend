package com.hyeon.interlibraryloan.global.common;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 컨트롤러 메서드의 {@link com.hyeon.interlibraryloan.global.common.Actor} 파라미터에 붙인다.
 * 지금 요청한 사람이 채워진다.
 * <p>
 * 컨트롤러는 그 값이 어디서 오는지 모른다. 그래서 로그인 방식이 바뀌어도 컨트롤러는 그대로다.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentActor {
}
