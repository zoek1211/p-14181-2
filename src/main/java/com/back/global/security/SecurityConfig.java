package com.back.global.security;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Spring Security 설정 클래스.
 * <p>
 * 어떤 요청을 허용/차단할지, 어떤 보안 기능을 켜고 끌지, 커스텀 인증 필터를 필터 체인의 어디에 끼울지 정한다.
 * 요청은 컨트롤러에 도달하기 전에 이 SecurityFilterChain을 먼저 통과한다.
 * <p>
 * 전체 흐름: 요청 → CustomAuthenticationFilter(인증: 회원 확인 후 SecurityContext 채움)
 * → 여기서 정한 인가 규칙 검사(로그인 필요? 관리자 필요?) → 컨트롤러(rq.getActor()로 현재 회원 사용, 글/댓글 소유권 검사).
 * <p>
 * 인가에 실패하면 컨트롤러까지 가지 않고 여기서 등록한 핸들러가 바로 응답한다.
 * 비로그인 → authenticationEntryPoint(401-1), 로그인했지만 권한 부족(예: 일반 회원의 /adm 접근) → accessDeniedHandler(403-1).
 * 반면 "내 글만 수정/삭제 가능" 같은 소유권 검사는 데이터를 봐야 알 수 있으므로 여전히 서비스/엔티티에서 ServiceException으로 처리한다.
 */
@Configuration
// Lombok @RequiredArgsConstructor: final 필드를 받는 생성자를 자동 생성 → 스프링이 생성자 주입으로 빈을 넣어 준다.
// (생성자 주입은 불변성 보장, 테스트 용이성 때문에 실무 권장 방식)
@RequiredArgsConstructor
public class SecurityConfig {
    private final CustomAuthenticationFilter customAuthenticationFilter;

    /**
     * 보안 필터 체인을 구성해 빈으로 등록한다.
     *
     * @param http 보안 설정을 체이닝 방식으로 조립하는 빌더
     * @return 완성된 SecurityFilterChain
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) {
        http
                // 인가(접근 권한) 규칙: 위에서부터 순서대로 먼저 매칭되는 규칙이 적용된다(first match wins).
                // 그래서 구체적인 예외 규칙(permitAll)을 위에, 넓은 규칙(/api/*/**)을 아래에 둬야 한다.
                // 순서를 거꾸로 쓰면 넓은 규칙이 먼저 걸려서 아래의 예외 규칙은 영영 적용되지 않는다.
                .authorizeHttpRequests(
                        auth -> auth
                                // 글/댓글 "조회"(GET)는 비로그인도 볼 수 있게 공개한다(게시판의 일반적인 정책).
                                // HttpMethod.GET을 지정했으므로 같은 URL이라도 POST/PUT/DELETE(작성/수정/삭제)는 이 규칙에 걸리지 않고
                                // 아래 authenticated() 규칙으로 내려가 로그인이 필요해진다.
                                // "*"는 경로 한 칸(예: v1, v2)에 매칭되어 API 버전이 늘어나도 규칙을 다시 쓸 필요가 없다.
                                // {id:\\d+}: 경로 변수에 정규식(\d+ = 숫자 1개 이상)을 걸어 숫자 id일 때만 매칭시킨다.
                                // (자바 문자열이라 역슬래시를 두 번 쓴다.) 숫자가 아닌 경로는 공개 규칙에서 빠지고 아래 규칙으로 내려간다.
                                .requestMatchers(
                                        HttpMethod.GET,
                                        "/api/*/posts",
                                        "/api/*/posts/{id:\\d+}",
                                        "/api/*/posts/{postId:\\d+}/comments",
                                        "/api/*/posts/{postId:\\d+}/comments/{id:\\d+}"
                                ).permitAll()
                                // 로그인/로그아웃은 아직 인증 전이거나 인증을 끝내는 요청이므로 누구나 호출할 수 있어야 한다.
                                // HTTP 메서드를 지정하지 않았으므로 모든 메서드에 적용된다.
                                .requestMatchers(
                                        "/api/*/members/login",
                                        "/api/*/members/logout"
                                ).permitAll()
                                // 회원가입(POST /api/v1/members)도 아직 회원이 아닌 사람이 호출하므로 공개한다.
                                // POST만 열었으므로 같은 경로의 다른 메서드는 아래 규칙을 따른다.
                                .requestMatchers(
                                        HttpMethod.POST,
                                        "/api/*/members"
                                ).permitAll()
                                // 관리자 API는 ROLE_ADMIN 권한이 있어야 한다.
                                // hasRole("ADMIN")은 "ROLE_" 접두사를 자동으로 붙여 "ROLE_ADMIN" 권한을 찾는다
                                // → CustomAuthenticationFilter에서 관리자에게 "ROLE_ADMIN"을 부여하는 것과 짝을 이룬다.
                                // 예전에는 각 관리자 컨트롤러가 actor.isAdmin()을 직접 검사했지만, 이제 이 한 줄로 일괄 처리한다.
                                // "**"는 그 아래 모든 하위 경로에 매칭된다.
                                .requestMatchers("/api/*/adm/**").hasRole("ADMIN")
                                // 위에서 공개하지 않은 나머지 API는 전부 로그인(인증)이 필요하다.
                                // 이렇게 "기본은 막고 필요한 것만 연다"가 안전한 설정 방식이다(새 API를 추가해도 실수로 공개되지 않음).
                                .requestMatchers("/api/*/**").authenticated()
                                // API가 아닌 요청(메인 페이지, H2 콘솔, Swagger 문서, favicon 등)은 모두 허용한다.
                                .anyRequest().permitAll()
                )
                // H2 콘솔은 화면 안에 iframe을 쓴다. Security 기본값(X-Frame-Options: DENY)이면 콘솔이 깨지므로
                // 같은 출처의 iframe만 허용(sameOrigin)한다.
                .headers(
                        headers -> headers
                                .frameOptions(
                                        HeadersConfigurer.FrameOptionsConfig::sameOrigin
                                )
                )
                // CSRF 보호 끄기: CSRF는 "브라우저가 쿠키를 자동으로 보낸다"는 점을 악용하는 공격이다.
                // 세션+폼 기반 서버가 아닌 REST API에서는 보통 끈다.
                // 다만 이 프로젝트는 쿠키로도 인증하므로, 실무라면 SameSite 쿠키 속성 등으로 보완하는 것이 좋다.
                // 참고: 세션을 안 쓰는 API 서버는 보통 sessionManagement(STATELESS)도 설정하는데, 여기서는 아직 설정하지 않았다.
                .csrf(AbstractHttpConfigurer::disable)
                // 커스텀 인증 필터를 시큐리티 기본 로그인 필터(UsernamePasswordAuthenticationFilter) 앞에 끼운다.
                // 인가 검사보다 먼저 실행되어야 SecurityContext에 인증 정보가 들어간 상태로 권한을 판단할 수 있다.
                .addFilterBefore(customAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                // 인증/인가 실패 시의 응답 방식을 직접 정한다.
                // 인가 실패는 필터 단계(DispatcherServlet 바깥)에서 일어나므로 @RestControllerAdvice(GlobalExceptionHandler)가 잡지 못한다.
                // 또 따로 지정하지 않으면 시큐리티 기본 응답(설정에 따라 본문 없는 403, 서블릿 기본 에러 페이지 등)이 나가서
                // 비로그인(401)과 권한 부족(403)을 구분하기도 어렵고 형식도 제각각이므로,
                // 다른 API들과 같은 RsData 형식({resultCode, msg})의 JSON으로 맞춰 준다.
                .exceptionHandling(
                        exceptionHandling -> exceptionHandling
                                // authenticationEntryPoint: 인증이 안 된(익명) 사용자가 로그인이 필요한 URL에 접근했을 때 호출된다 → 401.
                                .authenticationEntryPoint(
                                        (request, response, authException) -> {
                                            // charset을 명시하지 않으면 한글 msg가 깨질 수 있다.
                                            response.setContentType("application/json;charset=UTF-8");

                                            response.setStatus(401);
                                            response.getWriter().write(
                                                    """
                                                            {
                                                                 "resultCode": "401-1",
                                                                 "msg": "로그인 후 이용해주세요."
                                                            }
                                                            """
                                            );
                                        }
                                )
                                // accessDeniedHandler: 인증은 됐지만 권한이 부족할 때 호출된다 → 403.
                                // 예: ROLE_ADMIN이 없는 일반 회원이 /api/v1/adm/** 에 접근한 경우.
                                .accessDeniedHandler(
                                        (request, response, accessDeniedException) -> {
                                            response.setContentType("application/json;charset=UTF-8");

                                            response.setStatus(403);
                                            response.getWriter().write(
                                                    """
                                                            {
                                                                 "resultCode": "403-1",
                                                                 "msg": "권한이 없습니다."
                                                            }
                                                            """
                                            );
                                        }
                                )
                );

        // 위 설정들을 바탕으로 실제 SecurityFilterChain 객체를 만든다.
        return http.build();
    }
}