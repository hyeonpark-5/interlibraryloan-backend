package com.hyeon.interlibraryloan.global.config;

import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 이용 제한 설정. application.yaml의 app.restriction 항목에서 읽는다.
 *
 * @param unclaimed 도착한 책을 찾아가지 않았을 때의 제한
 */
@ConfigurationProperties("app.restriction")
public record RestrictionProperties(Unclaimed unclaimed) {

	public RestrictionProperties {
		Objects.requireNonNull(unclaimed, "app.restriction.unclaimed가 있어야 합니다");
	}

	/**
	 * @param threshold    몇 번째 미수령에서 제한하는가
	 * @param windowMonths 최근 몇 달의 미수령을 세는가
	 * @param blockDays    며칠 동안 제한하는가. 미수령 처리한 날이 첫날이다
	 */
	public record Unclaimed(int threshold, int windowMonths, int blockDays) {

		public Unclaimed {
			if (threshold < 1) {
				throw new IllegalArgumentException(
						"app.restriction.unclaimed.threshold는 1 이상이어야 합니다: " + threshold);
			}
			if (windowMonths < 1) {
				throw new IllegalArgumentException(
						"app.restriction.unclaimed.window-months는 1 이상이어야 합니다: " + windowMonths);
			}
			if (blockDays < 1) {
				throw new IllegalArgumentException(
						"app.restriction.unclaimed.block-days는 1 이상이어야 합니다: " + blockDays);
			}
		}
	}
}
