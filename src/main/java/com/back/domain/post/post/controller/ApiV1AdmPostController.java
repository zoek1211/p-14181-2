package com.back.domain.post.post.controller;

import com.back.domain.post.post.service.PostService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 전용 글 API 컨트롤러. URL: /api/v1/adm/posts
 * <p>
 * 일반 사용자용 컨트롤러(ApiV1PostController)와 URL(/adm)과 클래스를 분리해 두면,
 * 관리자 기능을 한눈에 파악하기 쉽고 "/api/v1/adm/** 은 관리자만" 같은 보안 규칙을 URL 단위로 걸 수 있다.
 * <p>
 * [권한] 로그인 + 관리자(Member.isAdmin(): username이 "system" 또는 "admin")만 호출 가능.
 * 이 검사는 컨트롤러가 아니라 SecurityConfig의 {@code hasRole("ADMIN")} 규칙이 담당한다.
 * (CustomAuthenticationFilter가 관리자에게 ROLE_ADMIN 권한을 부여한다.)
 * 그래서 예전처럼 Rq를 주입받아 {@code actor.isAdmin()}을 직접 검사할 필요가 없어졌다.
 */
@RestController
@RequestMapping("/api/v1/adm/posts")
@RequiredArgsConstructor
// Swagger 문서에서 이 컨트롤러의 API를 별도 그룹으로 표시한다.
@Tag(name = "ApiV1AdmPostController", description = "관리자용 API 글 컨트롤러")
// Swagger UI에서 Bearer 토큰 인증을 적용해 테스트할 수 있게 하는 문서용 설정.
@SecurityRequirement(name = "bearerAuth")
public class ApiV1AdmPostController {
    private final PostService postService;


    /**
     * 글 개수 조회 응답 본문. JSON으로는 {@code {"all": 글개수}} 형태가 된다.
     * 숫자 하나만 반환하더라도 객체로 감싸면 나중에 필드(예: 오늘 작성된 글 수)를 추가해도 응답 형식이 깨지지 않는다.
     */
    public record AdmPostCountResBody(
            long all
    ) {
    }

    /**
     * 전체 글 개수 조회(관리자용 통계).
     * <p>
     * GET /api/v1/adm/posts/count — 권한: 로그인 + 관리자만.
     * 성공: AdmPostCountResBody(HTTP 200).
     * 실패: 401-x(로그인 문제: 필터/authenticationEntryPoint), 403-1(관리자 아님: accessDeniedHandler).
     * 실패 시에는 컨트롤러까지 오지 않고 시큐리티 필터 단계에서 바로 응답된다.
     *
     * @return 전체 글 개수
     */
    @GetMapping("/count")
    @Transactional(readOnly = true)
    public AdmPostCountResBody count() {
        return new AdmPostCountResBody(
                postService.count()
        );
    }
}