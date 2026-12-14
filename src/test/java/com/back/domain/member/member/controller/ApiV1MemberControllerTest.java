package com.back.domain.member.member.controller;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import jakarta.servlet.http.Cookie;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * {@link ApiV1MemberController}(회원가입/로그인/로그아웃/내 정보)의 통합 테스트.
 * <p>
 * 실제 HTTP 서버를 띄우지 않고 MockMvc로 가짜 요청을 보내지만, 필터(CustomAuthenticationFilter) → 컨트롤러 → 서비스 → DB(H2)까지
 * 전 계층이 실제로 동작하므로 "API가 끝까지 제대로 동작하는지"를 검증할 수 있다.
 * <p>
 * 테스트 데이터: BaseInitData(ApplicationRunner)가 앱 시작 시 system, admin, user1~3 회원을 만든다.
 * 개발/테스트 환경에서는 apiKey를 username과 같은 값으로 바꿔 두므로 user1의 apiKey는 "user1"이다. 비밀번호는 모두 "1234".
 */
// application-test.yaml 설정을 활성화한다 → 메모리 H2 DB(jdbc:h2:mem:db_test)를 사용해 개발 DB(db_dev 파일)를 건드리지 않는다
@ActiveProfiles("test")
// 실제 애플리케이션과 같은 전체 스프링 컨텍스트(모든 빈)를 띄운다. 무겁지만 가장 실제와 가까운 테스트
@SpringBootTest
// MockMvc 빈을 자동 구성해 주입받을 수 있게 한다. Security 필터 체인도 MockMvc에 함께 적용된다
@AutoConfigureMockMvc
// 테스트 메서드마다 트랜잭션을 열고, 끝나면 무조건 롤백한다 → 회원가입 테스트가 만든 데이터가 다른 테스트에 영향을 주지 않는다(테스트 격리).
// MockMvc는 같은 스레드에서 실행되므로 컨트롤러의 @Transactional도 이 테스트 트랜잭션에 참여해 함께 롤백된다.
@Transactional
public class ApiV1MemberControllerTest {
    // 테스트 클래스는 스프링이 직접 생성하지 않으므로(JUnit이 생성) 생성자 주입 대신 필드 주입(@Autowired)을 쓰는 것이 일반적이다
    @Autowired
    private MemberService memberService;
    @Autowired
    private MockMvc mvc;

    /**
     * 회원가입 성공 시나리오.
     * <p>
     * POST /api/v1/members 로 새 회원 정보를 보내면 201 Created와 함께 resultCode 201-1, 환영 메시지,
     * 그리고 DB에 실제로 저장된 회원과 일치하는 data가 응답되는지 확인한다.
     * 응답 값만 보는 게 아니라 DB에서 다시 조회한 값과 비교해서 "정말 저장되었는지"까지 검증한다.
     */
    @Test
    // 테스트 리포트/IDE에서 메서드명(t1) 대신 보여줄 사람이 읽기 쉬운 이름
    @DisplayName("회원가입")
    void t1() throws Exception {
        ResultActions resultActions = mvc
                // perform : 가짜 HTTP 요청을 실행하고 결과(ResultActions)를 돌려준다
                .perform(
                        post("/api/v1/members")
                                // body가 JSON이라고 알려야 @RequestBody가 Jackson으로 변환할 수 있다 (없으면 415 오류)
                                .contentType(MediaType.APPLICATION_JSON)
                                // Java 텍스트 블록(""" ... """)으로 JSON을 그대로 작성
                                .content("""
                                        {
                                            "username": "usernew",
                                            "password": "1234",
                                            "nickname": "무명"
                                        }
                                        """.stripIndent())
                )
                // 요청/응답 전체(헤더, body 등)를 콘솔에 출력 → 테스트 실패 시 디버깅에 유용
                .andDo(print());

        // 가입 요청 후 DB에서 직접 조회해서 기대값으로 사용 (없으면 get()에서 예외 → 테스트 실패)
        Member member = memberService.findByUsername("usernew").get();

        resultActions
                // 요청을 처리한 컨트롤러 클래스와 메서드가 의도한 것인지 확인 (URL 매핑 검증)
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("join"))
                // HTTP 상태코드 201. ResponseAspect가 resultCode "201-1"의 앞자리를 상태코드로 설정했는지 검증하는 셈
                .andExpect(status().isCreated())
                // jsonPath : 응답 JSON에서 경로로 값을 꺼내 비교. "$"는 JSON 최상위(root)를 뜻한다
                .andExpect(jsonPath("$.resultCode").value("201-1"))
                .andExpect(jsonPath("$.msg").value("%s님 환영합니다. 회원가입이 완료되었습니다.".formatted(member.getName())))
                .andExpect(jsonPath("$.data").exists())
                .andExpect(jsonPath("$.data.id").value(member.getId()))
                // 날짜는 JSON 직렬화/DB 저장 과정에서 소수점 이하(나노초) 자릿수가 달라질 수 있어서,
                // 앞 20글자("2025-01-01T12:34:56." 처럼 초 단위와 소수점까지)만 비교한다
                .andExpect(jsonPath("$.data.createDate").value(Matchers.startsWith(member.getCreateDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.data.modifyDate").value(Matchers.startsWith(member.getModifyDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.data.name").value(member.getName()));
    }

    /**
     * 로그인 성공 시나리오.
     * <p>
     * user1 / 1234 로 로그인하면 200-1 응답과 함께
     * <ul>
     *   <li>body에 회원 정보(item), apiKey, accessToken이 담기는지</li>
     *   <li>apiKey, accessToken 쿠키가 path=/, HttpOnly로 설정되는지</li>
     * </ul>
     * 를 확인한다. 쿠키 속성까지 검증하는 이유는 HttpOnly가 빠지면 XSS로 토큰이 탈취될 수 있는 보안 문제가 되기 때문이다.
     */
    @Test
    @DisplayName("로그인")
    void t2() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/members/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "user1",
                                            "password": "1234"
                                        }
                                        """.stripIndent())
                )
                .andDo(print());

        Member member = memberService.findByUsername("user1").get();

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("login"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCode").value("200-1"))
                .andExpect(jsonPath("$.msg").value("%s님 환영합니다.".formatted(member.getName())))
                .andExpect(jsonPath("$.data").exists())
                .andExpect(jsonPath("$.data.item").exists())
                .andExpect(jsonPath("$.data.item.id").value(member.getId()))
                .andExpect(jsonPath("$.data.item.createDate").value(Matchers.startsWith(member.getCreateDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.data.item.modifyDate").value(Matchers.startsWith(member.getModifyDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.data.item.name").value(member.getName()))
                .andExpect(jsonPath("$.data.apiKey").value(member.getApiKey()))
                // JWT는 발급 시각이 들어가 매번 값이 달라지므로 정확한 값 대신 "비어 있지 않음"만 확인한다
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(
                        // andExpect에는 람다(ResultMatcher)도 넘길 수 있다. jsonPath로 표현하기 어려운 검증(쿠키 속성 등)을 직접 작성
                        result -> {
                            Cookie apiKeyCookie = result.getResponse().getCookie("apiKey");
                            assertThat(apiKeyCookie.getValue()).isEqualTo(member.getApiKey());
                            // path가 "/"여야 사이트의 모든 경로 요청에 쿠키가 함께 전송된다
                            assertThat(apiKeyCookie.getPath()).isEqualTo("/");
                            assertThat(apiKeyCookie.isHttpOnly()).isTrue();

                            Cookie accessTokenCookie = result.getResponse().getCookie("accessToken");
                            assertThat(accessTokenCookie.getValue()).isNotBlank();
                            assertThat(accessTokenCookie.getPath()).isEqualTo("/");
                            // 참고: 이 줄은 accessTokenCookie가 아니라 apiKeyCookie를 다시 검사하고 있다(복붙 실수로 보임).
                            // 의도대로라면 accessTokenCookie.isHttpOnly()를 검사해야 한다.
                            assertThat(apiKeyCookie.isHttpOnly()).isTrue();
                        }
                );
    }

    /**
     * 내 정보 조회 - Authorization 헤더 방식.
     * <p>
     * {@code Authorization: Bearer {apiKey}} 헤더만 보내도(accessToken 없이) 인증되어
     * 본인 정보(username 포함)가 반환되는지 확인한다. 모바일 앱/Postman 같은 비브라우저 클라이언트의 사용 방식이다.
     * /me는 RsData로 감싸지 않고 DTO를 바로 반환하므로 jsonPath가 "$.data.id"가 아니라 "$.id"이다.
     */
    @Test
    @DisplayName("내 정보")
    void t3() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                // "Bearer " 접두사는 OAuth2 표준(RFC 6750)에서 온 관례. "이 토큰을 가진 사람(bearer)에게 권한을 준다"는 뜻
                                .header("Authorization", "Bearer " + actorApiKey)
                )
                .andDo(print());

        Member member = memberService.findByUsername("user1").get();

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(member.getId()))
                .andExpect(jsonPath("$.createDate").value(Matchers.startsWith(member.getCreateDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.modifyDate").value(Matchers.startsWith(member.getModifyDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.username").value(member.getUsername()))
                .andExpect(jsonPath("$.name").value(member.getName()));
    }

    /**
     * 내 정보 조회 - 쿠키 방식.
     * <p>
     * Authorization 헤더 없이 apiKey 쿠키만 보내도 인증되는지 확인한다.
     * 브라우저는 로그인 때 받은 쿠키를 자동으로 보내므로, 이것이 브라우저(웹 프론트엔드) 클라이언트의 사용 방식이다.
     * 헤더(t3)와 쿠키(t4) 두 경로를 모두 테스트해서 Rq/필터의 분기가 각각 동작함을 보장한다.
     */
    @Test
    @DisplayName("내 정보, with apiKey Cookie")
    void t4() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                // 요청에 쿠키를 실어 보낸다 (브라우저가 자동으로 보내는 상황을 흉내)
                                .cookie(new Cookie("apiKey", actorApiKey))
                )
                .andDo(print());

        Member member = memberService.findByUsername("user1").get();

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(member.getId()))
                .andExpect(jsonPath("$.createDate").value(Matchers.startsWith(member.getCreateDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.modifyDate").value(Matchers.startsWith(member.getModifyDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.username").value(member.getUsername()))
                .andExpect(jsonPath("$.name").value(member.getName()));
    }

    /**
     * 로그아웃 시나리오.
     * <p>
     * DELETE /api/v1/members/logout 요청 시 200-1 응답과 함께 apiKey, accessToken 쿠키가
     * "빈 값 + maxAge 0"으로 내려오는지 확인한다. 브라우저는 Max-Age=0 쿠키를 받으면 기존 쿠키를 즉시 삭제하므로,
     * 이 값들이 곧 "쿠키 삭제 지시"가 제대로 나갔다는 증거이다.
     * path가 로그인 때와 같은 "/"여야 브라우저가 같은 쿠키로 인식해 지워 준다는 점도 함께 검증한다.
     */
    @Test
    @DisplayName("로그아웃")
    void t6() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        delete("/api/v1/members/logout")
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("logout"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCode").value("200-1"))
                .andExpect(jsonPath("$.msg").value("로그아웃 되었습니다."))
                .andExpect(result -> {
                    Cookie apiKeyCookie = result.getResponse().getCookie("apiKey");
                    assertThat(apiKeyCookie.getValue()).isEmpty();
                    assertThat(apiKeyCookie.getMaxAge()).isEqualTo(0);
                    assertThat(apiKeyCookie.getPath()).isEqualTo("/");
                    assertThat(apiKeyCookie.isHttpOnly()).isTrue();

                    Cookie accessTokenCookie = result.getResponse().getCookie("accessToken");
                    assertThat(accessTokenCookie.getValue()).isEmpty();
                    assertThat(accessTokenCookie.getMaxAge()).isEqualTo(0);
                    assertThat(accessTokenCookie.getPath()).isEqualTo("/");
                    assertThat(accessTokenCookie.isHttpOnly()).isTrue();
                });
    }

    /**
     * accessToken 자동 재발급 시나리오.
     * <p>
     * 유효한 apiKey와 함께 잘못된(위조/만료된 것과 같은 취급) accessToken을 보내면,
     * 서버가 요청을 거부하지 않고 apiKey로 회원을 확인한 뒤 새 accessToken을 발급해
     * 응답 헤더(Authorization)와 accessToken 쿠키에 담아 주는지 확인한다.
     * <p>
     * 이 동작 덕분에 accessToken 만료(20분) 때마다 사용자가 다시 로그인할 필요가 없다.
     * (짧은 수명의 accessToken + 긴 수명의 키로 재발급 = refresh token 패턴)
     */
    @Test
    @DisplayName("엑세스 토큰이 만료되었거나 유효하지 않다면 apiKey를 통해서 재발급")
    void t7() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                // 형식: "Bearer {apiKey} {accessToken}". 두 번째 값은 서명 검증에 실패하는 가짜 토큰
                                .header("Authorization", "Bearer " + actorApiKey + " wrong-access-token")
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("me"))
                // 토큰이 잘못됐어도 apiKey가 유효하므로 401이 아니라 정상 응답
                .andExpect(status().isOk())
                // 응답 헤더 Authorization에 새 토큰이 들어 있어야 한다 (null이나 빈 문자열이 아님)
                .andExpect(header().string("Authorization", not(blankOrNullString())))
                .andExpect(
                        result -> {
                            Cookie accessTokenCookie = result.getResponse().getCookie("accessToken");
                            assertThat(accessTokenCookie.getValue()).isNotBlank();
                            assertThat(accessTokenCookie.getPath()).isEqualTo("/");
                            assertThat(accessTokenCookie.isHttpOnly()).isTrue();

                            String headerAuthorization = result.getResponse().getHeader("Authorization");
                            assertThat(headerAuthorization).isNotBlank();

                            // 헤더와 쿠키에 같은 새 토큰이 담겼는지 확인 (헤더 방식/쿠키 방식 클라이언트 모두 갱신 가능)
                            assertThat(headerAuthorization).isEqualTo(accessTokenCookie.getValue());
                        }
                );
    }
}