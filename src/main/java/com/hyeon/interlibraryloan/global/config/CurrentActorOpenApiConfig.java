package com.hyeon.interlibraryloan.global.config;

import com.hyeon.interlibraryloan.global.common.CurrentActor;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * API 문서(Swagger)에 임시 행위자 방식을 알린다.
 * <ul>
 *   <li>문서 화면의 Authorize 버튼으로 {@value CurrentActorArgumentResolver#USER_ID_HEADER} 헤더 값을 한 번 넣으면
 *       모든 요청에 실린다.</li>
 *   <li>{@link CurrentActor} 파라미터는 요청 입력이 아니므로 문서에서 뺀다.</li>
 * </ul>
 * {@link CurrentActorArgumentResolver}와 짝이라 Spring Security를 붙일 때 함께 바꾼다.
 */
@Configuration
public class CurrentActorOpenApiConfig {

	static {
		SpringDocUtils.getConfig().addAnnotationsToIgnore(CurrentActor.class);
	}

	@Bean
	OpenApiCustomizer currentActorHeaderCustomizer() {
		String header = CurrentActorArgumentResolver.USER_ID_HEADER;
		SecurityScheme scheme = new SecurityScheme()
				.type(SecurityScheme.Type.APIKEY)
				.in(SecurityScheme.In.HEADER)
				.name(header)
				.description("임시 로그인. 계정 id(app_user.id)를 넣는다");
		return openApi -> {
			if (openApi.getComponents() == null) {
				openApi.setComponents(new Components());
			}
			openApi.getComponents().addSecuritySchemes(header, scheme);
			openApi.addSecurityItem(new SecurityRequirement().addList(header));
		};
	}
}
