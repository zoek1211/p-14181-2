package com.back.domain.post.post.controller;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import com.back.domain.post.post.service.PostService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * ApiV1AdmPostController(관리자 전용 글 API)의 통합 테스트.
 *
 * <p>설정은 ApiV1PostControllerTest 와 같다:
 * {@code @ActiveProfiles("test")}(메모리 H2 사용), {@code @SpringBootTest}(스프링 컨텍스트 전체 실행),
 * {@code @AutoConfigureMockMvc}(MockMvc 로 가짜 HTTP 요청), {@code @Transactional}(테스트마다 롤백 → 서로 영향 없음).
 *
 * <p>테스트 데이터(BaseInitData): admin 회원(apiKey "admin")과 글 3개가 미리 들어 있다.
 * Member.isAdmin() 은 username 이 "system" 또는 "admin" 이면 관리자로 본다.
 * CustomAuthenticationFilter 가 관리자에게 ROLE_ADMIN 권한을 주고, SecurityConfig 의 hasRole("ADMIN") 규칙이 이를 검사한다.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public class ApiV1AdmPostControllerTest {
    // MockMvc: 가짜 HTTP 요청을 보내고 응답을 검증하는 도구
    @Autowired
    private MockMvc mvc;

    // 응답의 글 개수와 비교할 기준값(postService.count())을 얻기 위해 주입
    @Autowired
    private PostService postService;

    // 관리자(admin) 회원을 찾아 apiKey 를 얻기 위해 주입
    @Autowired
    private MemberService memberService;

    /**
     * 관리자가 전체 글 개수를 조회하는 성공 케이스.
     *
     * <p>given: admin 으로 로그인 (Authorization: Bearer {admin의 apiKey})
     * <br>when: GET /api/v1/adm/posts/count
     * <br>then: 200 OK, 응답 JSON {"all": 글 개수} 의 값이 DB 의 실제 글 개수와 같다
     *
     * <p>이 API 는 RsData 가 아니라 AdmPostCountResBody(record)를 그대로 반환하므로 $.resultCode 가 없고 $.all 만 있다.
     */
    @Test
    @DisplayName("count")
    void t1() throws Exception {
        // given: 관리자 계정으로 인증 정보를 준비한다.
        Member actor = memberService.findByUsername("admin").get();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/adm/posts/count")
                                // apiKey 를 Bearer 토큰처럼 Authorization 헤더에 실어 보낸다.
                                .header("Authorization", "Bearer " + actorApiKey)
                )
                .andDo(print());

        // handler() 로 매핑된 컨트롤러/메서드를 확인하고, 상태코드와 응답 값을 검증한다.
        resultActions
                .andExpect(handler().handlerType(ApiV1AdmPostController.class))
                .andExpect(handler().methodName("count"))
                .andExpect(status().isOk())
                // 기준값을 3 으로 하드코딩하지 않고 DB 에서 센 값과 비교한다 → 테스트 데이터가 바뀌어도 안전
                .andExpect(jsonPath("$.all").value(postService.count()));
    }
    // 참고(공부 포인트): 관리자가 아닌 사용자(예: user1)가 요청하면 SecurityConfig 의 accessDeniedHandler 가
    // 403-1 "권한이 없습니다." 를 응답해야 하는데, 그 실패 케이스 테스트는 아직 없다.
    // 직접 추가해 본다면 컨트롤러에 도달하지 않으므로 handler() 검증은 빼야 한다(ApiV1AdmMemberControllerTest 의 t3 참고).
}