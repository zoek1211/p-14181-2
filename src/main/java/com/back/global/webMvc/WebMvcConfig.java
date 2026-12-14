package com.back.global.webMvc;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Spring MVC 설정 클래스. 현재는 CORS(교차 출처 요청) 허용 규칙만 정의한다.
 * <p>
 * 브라우저는 보안상 다른 출처(도메인/포트)로의 요청 응답을 기본적으로 막는다(Same-Origin Policy).
 * 프론트엔드(localhost:3000 등)가 이 API 서버(localhost:8080)를 호출하려면 서버가 CORS로 허용해 줘야 한다.
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {
    /**
     * CORS 매핑을 등록한다.
     *
     * @param registry CORS 규칙을 등록하는 객체
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry
                // /api/** 경로에만 CORS 허용 (일반 페이지에는 적용하지 않음)
                .addMapping("/api/**")
                // 허용할 출처: cdpn.io(CodePen 실습용), localhost:3000(React 개발 서버)
                .allowedOrigins("https://cdpn.io", "http://localhost:3000")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "PATCH")
                .allowedHeaders("*")
                // 쿠키(apiKey, accessToken)를 포함한 교차 출처 요청을 허용한다.
                // 이 옵션을 켜면 allowedOrigins에 "*"(전체 허용)를 쓸 수 없어서 위처럼 출처를 명시해야 한다.
                // 프론트에서도 fetch의 credentials: "include" 옵션을 함께 써야 쿠키가 전송된다.
                .allowCredentials(true);
    }
}