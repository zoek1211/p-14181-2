package com.back.global.springDoc;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * SpringDoc(OpenAPI/Swagger) 문서 설정.
 * <p>
 * 서버 실행 후 /swagger-ui/index.html 에서 API 문서를 보고 직접 호출해 볼 수 있다.
 */
@Configuration
// @OpenAPIDefinition: 문서 상단에 보일 제목/버전/설명
@OpenAPIDefinition(
        info = @Info(
                title = "API 서버",
                version = "beta",
                description = "API 서버 문서입니다."
        )
)
// @SecurityScheme: Swagger UI에 "Authorize" 버튼을 만들고 Bearer 토큰 입력 방식을 정의한다.
// 컨트롤러에 @SecurityRequirement(name = "bearerAuth")를 붙이면 그 API 호출 시 입력한 토큰이 Authorization 헤더로 전송된다.
// (이 프로젝트에서는 "apiKey" 또는 "apiKey accessToken"을 입력하면 "Bearer ..." 형식으로 붙는다)
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        bearerFormat = "JWT",
        scheme = "bearer"
)
public class SpringDocConfig {
    /**
     * /api/v1/** 경로의 API만 모은 문서 그룹. Swagger UI 우측 상단 드롭다운에서 "apiV1"으로 선택할 수 있다.
     *
     * @return apiV1 그룹 정의
     */
    @Bean
    public GroupedOpenApi groupApiV1() {
        return GroupedOpenApi.builder()
                .group("apiV1")
                .pathsToMatch("/api/v1/**")
                .build();
    }

    /**
     * /api/** 를 제외한 나머지(홈 화면 등 일반 컨트롤러) 문서 그룹.
     *
     * @return home 그룹 정의
     */
    @Bean
    public GroupedOpenApi groupController() {
        return GroupedOpenApi.builder()
                .group("home")
                .pathsToExclude("/api/**")
                .build();
    }
}