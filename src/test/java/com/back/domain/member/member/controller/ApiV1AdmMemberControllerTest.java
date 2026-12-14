package com.back.domain.member.member.controller;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * {@link ApiV1AdmMemberController}(관리자용 회원 조회)의 통합 테스트.
 * <p>
 * 각 기능마다 "관리자로 요청 → 성공"과 "일반 회원으로 요청 → 403" 두 가지를 짝으로 검증한다.
 * 권한 검사는 빠뜨리기 쉬운 부분이라, 성공 케이스뿐 아니라 실패(권한 없음) 케이스도 테스트로 고정해 두는 것이 중요하다.
 * <p>
 * 관리자 권한 검사는 컨트롤러가 아니라 SecurityConfig의 adm 경로 규칙({@code hasRole("ADMIN")})이 한다.
 * CustomAuthenticationFilter가 admin에게만 ROLE_ADMIN 권한을 주므로, user1의 요청은 인가 단계에서 거부되고
 * accessDeniedHandler가 403-1을 응답한다. 그래서 실패 케이스에는 handler() 검증이 없다(컨트롤러에 도달하지 않음).
 * <p>
 * 테스트 데이터는 BaseInitData가 만든 회원(system, admin, user1~3)을 사용한다. admin/user1의 apiKey는 각각 "admin"/"user1"이다.
 */
// test 프로필 → 메모리 H2 DB 사용 (application-test.yaml)
@ActiveProfiles("test")
// 전체 스프링 컨텍스트를 띄우는 통합 테스트
@SpringBootTest
// MockMvc 자동 구성 (필터 체인 포함)
@AutoConfigureMockMvc
// 테스트마다 트랜잭션을 열고 끝나면 롤백 → 테스트 간 데이터 격리
@Transactional
public class ApiV1AdmMemberControllerTest {
    @Autowired
    private MemberService memberService;
    @Autowired
    private MockMvc mvc;

    /**
     * 관리자 회원 목록(다건) 조회 성공 시나리오.
     * <p>
     * admin의 apiKey로 GET /api/v1/adm/members 요청 시 200 응답과 함께
     * DB의 전체 회원 수/순서/각 필드(username 포함)가 응답 배열과 정확히 일치하는지 확인한다.
     */
    @Test
    @DisplayName("다건조회")
    void t1() throws Exception {
        Member actor = memberService.findByUsername("admin").get();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/adm/members")
                                .header("Authorization", "Bearer " + actorApiKey)
                )
                .andDo(print());

        // 기대값: DB의 전체 회원 목록 (컨트롤러와 같은 findAll이라 순서도 같다고 가정)
        List<Member> members = memberService.findAll();

        resultActions
                .andExpect(handler().handlerType(ApiV1AdmMemberController.class))
                .andExpect(handler().methodName("getItems"))
                .andExpect(status().isOk())
                // 응답이 JSON 배열이므로 "$.length()"로 원소 개수를 확인
                .andExpect(jsonPath("$.length()").value(members.size()));

        // 배열의 각 원소를 인덱스로 접근("$[0].id", "$[1].id" ...)해서 DB 값과 하나씩 비교
        for (int i = 0; i < members.size(); i++) {
            Member member = members.get(i);
            resultActions
                    .andExpect(jsonPath("$[%d].id".formatted(i)).value(member.getId()))
                    .andExpect(jsonPath("$[%d].createDate".formatted(i)).value(Matchers.startsWith(member.getCreateDate().toString().substring(0, 20))))
                    .andExpect(jsonPath("$[%d].modifyDate".formatted(i)).value(Matchers.startsWith(member.getModifyDate().toString().substring(0, 20))))
                    .andExpect(jsonPath("$[%d].name".formatted(i)).value(member.getName()))
                    .andExpect(jsonPath("$[%d].username".formatted(i)).value(member.getUsername()));
        }
    }

    /**
     * 회원 목록 조회 - 권한 없음 시나리오.
     * <p>
     * 일반 회원(user1)이 관리자 API를 호출하면 인증은 되지만(401 아님) 권한이 없으므로
     * 403 Forbidden + resultCode 403-1이 반환되는지 확인한다.
     * 이 응답은 SecurityConfig의 accessDeniedHandler가 만든다. 요청이 컨트롤러까지 가지 않으므로 handler()는 검증하지 않는다.
     */
    @Test
    @DisplayName("다건조회, without permission")
    void t3() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/adm/members")
                                .header("Authorization", "Bearer " + actorApiKey)
                )
                .andDo(print());

        resultActions
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.resultCode").value("403-1"))
                .andExpect(jsonPath("$.msg").value("권한이 없습니다."));
    }


    /**
     * 관리자 회원 단건 조회 성공 시나리오.
     * <p>
     * admin의 apiKey로 GET /api/v1/adm/members/1 요청 시 id=1 회원(BaseInitData가 가장 먼저 만든 system 회원)의
     * 정보가 username까지 포함해 반환되는지 확인한다.
     */
    @Test
    @DisplayName("단건조회")
    void t2() throws Exception {
        Member actor = memberService.findByUsername("admin").get();
        String actorApiKey = actor.getApiKey();

        // IDENTITY 전략이라 첫 번째로 저장된 회원(system)의 id가 1이라는 전제
        int id = 1;

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/adm/members/" + id)
                                .header("Authorization", "Bearer " + actorApiKey)
                )
                .andDo(print());

        Member member = memberService.findById(id).get();

        resultActions
                .andExpect(handler().handlerType(ApiV1AdmMemberController.class))
                .andExpect(handler().methodName("getItem"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(member.getId()))
                .andExpect(jsonPath("$.createDate").value(Matchers.startsWith(member.getCreateDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.modifyDate").value(Matchers.startsWith(member.getModifyDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.username").value(member.getUsername()))
                .andExpect(jsonPath("$.name").value(member.getName()));
    }

    /**
     * 회원 단건 조회 - 권한 없음 시나리오.
     * <p>
     * 일반 회원(user1)이 관리자 단건 조회 API를 호출하면 403-1이 반환되는지 확인한다.
     * t3과 마찬가지로 인가 단계(accessDeniedHandler)에서 막히므로, 회원 조회(DB) 전에 거부된다.
     */
    @Test
    @DisplayName("단건조회, without permission")
    void t4() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        String actorApiKey = actor.getApiKey();

        int id = 1;

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/adm/members/" + id)
                                .header("Authorization", "Bearer " + actorApiKey)
                )
                .andDo(print());

        resultActions
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.resultCode").value("403-1"))
                .andExpect(jsonPath("$.msg").value("권한이 없습니다."));
    }
}