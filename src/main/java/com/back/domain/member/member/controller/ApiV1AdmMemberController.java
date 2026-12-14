package com.back.domain.member.member.controller;


import com.back.domain.member.member.dto.MemberWithUsernameDto;
import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 관리자 전용 회원 조회 API 컨트롤러.
 * <p>
 * URL을 /api/v1/adm/... 으로 분리한 이유: 관리자 기능을 한 경로 아래에 모아 두면
 * Spring Security 설정에서 "/adm 아래 전부" 같은 URL 패턴 하나로 권한 규칙을 걸 수 있다.
 * <p>
 * 관리자 권한 검사는 컨트롤러가 아니라 SecurityConfig의 adm 경로 규칙({@code hasRole("ADMIN")})이 맡는다.
 * (예전에는 메서드마다 {@code actor.isAdmin()}을 직접 검사했다.) 그래서 이 컨트롤러는 Rq를 주입받지 않고,
 * 메서드가 실행됐다면 이미 "로그인한 관리자"라는 것이 보장된다.
 * 선언적으로 한 곳에서 처리하면 새 관리자 API를 추가할 때 검사를 빠뜨리는 실수를 막을 수 있다.
 * (메서드 단위로 걸고 싶다면 {@code @PreAuthorize("hasRole('ADMIN')")} 같은 방식도 있다.)
 */
@RestController
@RequestMapping("/api/v1/adm/members")
@RequiredArgsConstructor
@Tag(name = "ApiV1AdmMemberController", description = "관리자용 API 회원 컨트롤러")
@SecurityRequirement(name = "bearerAuth")
public class ApiV1AdmMemberController {
    private final MemberService memberService;

    /**
     * 회원 목록(다건) 조회.
     * <p>
     * GET /api/v1/adm/members
     * <ul>
     *   <li>성공: HTTP 200 + 회원 목록 JSON 배열 (RsData로 감싸지 않음)</li>
     *   <li>실패: 403-1 관리자가 아님(SecurityConfig의 accessDeniedHandler)
     *       / 401-1 로그인 안 함(authenticationEntryPoint) / 401-2, 401-3 인증 정보 오류(CustomAuthenticationFilter)</li>
     * </ul>
     * 실패 응답은 모두 컨트롤러에 도달하기 전, 시큐리티 필터 단계에서 만들어진다.
     * 401과 403의 차이: 401(Unauthorized)은 "누군지 모름(인증 실패)", 403(Forbidden)은 "누군지는 알지만 권한 없음(인가 실패)".
     *
     * @return 모든 회원 정보(username 포함)
     */
    @GetMapping
    @Transactional(readOnly = true)
    public List<MemberWithUsernameDto> getItems() {
        List<Member> members = memberService.findAll();

        // 엔티티 리스트 → DTO 리스트 변환. toList()는 Java 16+의 불변 리스트 반환 메서드
        return members.stream()
                .map(MemberWithUsernameDto::new)
                .toList();
    }

    /**
     * 회원 단건 조회.
     * <p>
     * GET /api/v1/adm/members/{id}
     * <ul>
     *   <li>성공: HTTP 200 + 회원 정보</li>
     *   <li>실패: 403-1 관리자가 아님(accessDeniedHandler) / 401-x 인증 실패(필터 단계)
     *       / 404-1 해당 id의 회원 없음(컨트롤러의 Optional.get() → GlobalExceptionHandler)</li>
     * </ul>
     *
     * @param id 조회할 회원 id (URL 경로에서 추출)
     * @return 회원 정보(username 포함)
     */
    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public MemberWithUsernameDto getItem(
            // URL 경로의 {id} 부분을 int로 변환해서 받는다. 숫자가 아니면 400 계열 오류가 난다.
            @PathVariable int id
    ) {
        Member member = memberService.findById(id).get();

        return new MemberWithUsernameDto(member);
    }
}