package com.back.domain.post.post.controller;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import com.back.domain.post.post.entity.Post;
import com.back.domain.post.post.service.PostService;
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

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * ApiV1PostController(글 CRUD API)의 통합 테스트.
 *
 * <p>테스트 환경 설정(클래스에 붙은 어노테이션 4개):
 * <ul>
 *   <li>{@code @ActiveProfiles("test")} : application-test.yaml 을 추가로 읽는다.
 *       → 메모리 H2 DB(jdbc:h2:mem:db_test)를 쓰므로 개발용 DB 파일(db_dev)을 건드리지 않는다.</li>
 *   <li>{@code @SpringBootTest} : 실제 애플리케이션처럼 스프링 컨텍스트 전체(컨트롤러, 서비스, 리포지터리, 시큐리티 필터 등)를 띄운다.
 *       → 부품 하나만 떼어 보는 단위 테스트가 아니라 "통합 테스트". 느리지만 실제 동작과 가장 가깝다.</li>
 *   <li>{@code @AutoConfigureMockMvc} : 진짜 서버(톰캣)를 띄우지 않고 HTTP 요청을 흉내 낼 수 있는 MockMvc 를 빈으로 등록해 준다.
 *       (Spring Boot 4 부터 이 어노테이션의 패키지가 org.springframework.boot.webmvc.test.autoconfigure 로 바뀌었다.)</li>
 *   <li>{@code @Transactional} : 테스트 메서드가 끝나면 트랜잭션을 롤백한다. MockMvc 요청은 테스트와 같은 스레드에서 실행되므로
 *       컨트롤러/서비스의 트랜잭션도 테스트 트랜잭션에 합류했다가 함께 롤백된다.
 *       → 글을 지우거나 수정한 테스트가 다른 테스트에 영향을 주지 않는다(테스트 독립성).</li>
 * </ul>
 *
 * <p>테스트 데이터: 앱이 뜰 때 BaseInitData 가 아래 데이터를 미리 넣어 둔다(테스트 트랜잭션 밖에서 들어가므로 모든 테스트가 공유).
 * <ul>
 *   <li>회원: system, admin, user1, user2, user3 (비밀번호 1234). prod 가 아니면 apiKey = username (예: user1 의 apiKey 는 "user1")</li>
 *   <li>글: 1번(user1, "제목 1"), 2번(user1, "제목 2"), 3번(user2, "제목 3")</li>
 *   <li>댓글: 1번 글에 1~3번 댓글(user1, user1, user2), 2번 글에 4~5번 댓글(user3, user3)</li>
 * </ul>
 *
 * <p>인증 방식: CustomAuthenticationFilter 가 아래 순서로 로그인 사용자를 알아낸다.
 * <ol>
 *   <li>Authorization 헤더가 있으면 "Bearer {apiKey} {accessToken}" 형식으로 해석한다(accessToken 은 생략 가능).</li>
 *   <li>헤더가 없으면 apiKey / accessToken 쿠키를 읽는다.</li>
 *   <li>accessToken(JWT)이 유효하면 그 안의 정보로 회원을 만들고, 아니면 apiKey 로 DB 에서 회원을 찾는다.</li>
 *   <li>찾은 회원을 Rq(actor)와 SecurityContext 에 넣는다.</li>
 * </ol>
 * 그다음 SecurityConfig 의 인가 규칙이 검사한다(글 조회 GET 은 공개, 작성/수정/삭제는 로그인 필요).
 * 통과하면 컨트롤러가 rq.getActor() 로 회원을 꺼내 작성자 지정/소유권 검사(403-1, 403-2)를 한다.
 * 인가 단계에서 막힌 요청(401-1)은 컨트롤러에 도달하지 않으므로 handler() 검증을 할 수 없다.
 *
 * <p>참고: 메서드 이름이 t1, t2... 이지만 JUnit 은 이 순서대로 실행한다고 보장하지 않는다.
 * 각 테스트는 순서와 상관없이 혼자서도 통과해야 한다(롤백이 그걸 가능하게 해 준다).
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public class ApiV1PostControllerTest {
    // MockMvc: 가짜 HTTP 요청을 보내고 응답을 검증하는 도구.
    // 테스트 클래스는 스프링이 직접 생성자를 호출하는 일반 빈이 아니어서, 관례적으로 @Autowired 필드 주입을 많이 쓴다.
    @Autowired
    private MockMvc mvc;
    // 응답값과 비교할 "정답"을 DB 에서 직접 꺼내오기 위해 서비스도 주입받는다.
    @Autowired
    private PostService postService;
    // 테스트용 로그인 사용자(actor)를 username 으로 찾기 위해 사용
    @Autowired
    private MemberService memberService;


    /**
     * 글 작성 성공 케이스 (happy path).
     *
     * <p>given: user1 로 로그인한 상태(Authorization: Bearer {user1의 apiKey})
     * <br>when: POST /api/v1/posts 에 제목/내용 JSON 을 보낸다
     * <br>then: 201 Created, resultCode "201-1", msg "{id}번 글이 작성되었습니다.", data 에 방금 만든 글 정보
     *
     * <p>응답의 각 필드(id, 날짜, 작성자, 제목, 내용)를 DB 에 실제 저장된 값과 하나하나 비교해서
     * "API 가 저장도 제대로 하고, 응답도 제대로 만든다"는 것을 함께 확인한다.
     */
    @Test
    @DisplayName("글 작성")
    void t1() throws Exception {
        // given: 요청을 보낼 사용자(actor)를 준비한다. 테스트 데이터에서 user1 의 apiKey 는 "user1" 이다.
        // Optional.get() 을 바로 쓰는 건 테스트라서 괜찮다(없으면 테스트가 바로 실패하는 게 오히려 원하는 동작).
        Member actor = memberService.findByUsername("user1").get();
        String actorApiKey = actor.getApiKey();

        // when: mvc.perform(...) 으로 요청을 보낸다. 실제 네트워크 없이 요청이 DispatcherServlet 으로 전달되고,
        // 시큐리티 필터 → 컨트롤러 → 예외 핸들러까지 실제 서버와 똑같은 경로를 거친다.
        // 결과는 ResultActions 로 받아 두었다가 아래에서 andExpect 로 검증한다.
        ResultActions resultActions = mvc
                .perform(
                        // post(...) 는 MockMvcRequestBuilders.post (static import) - HTTP POST 요청을 만든다.
                        post("/api/v1/posts")
                                // 인증: Authorization 헤더에 "Bearer {apiKey}" 를 넣는다. (accessToken 없이 apiKey 만으로 인증)
                                .header("Authorization", "Bearer " + actorApiKey)
                                // 본문이 JSON 이라고 알려야 @RequestBody 가 JSON → PostWriteReqBody 객체로 변환해 준다.
                                .contentType(MediaType.APPLICATION_JSON)
                                // """ ... """ 는 Java 텍스트 블록(여러 줄 문자열). JSON 을 사람이 읽기 좋게 쓸 수 있다.
                                .content("""
                                        {
                                            "title": "제목",
                                            "content": "내용"
                                        }
                                        """)
                )
                // andDo(print()): 요청/응답 전체(헤더, 본문 등)를 콘솔에 출력한다. 테스트가 실패했을 때 원인 파악에 아주 유용하다.
                .andDo(print());

        // 응답과 비교할 기준값: 방금 생성된 글을 DB 에서 다시 꺼낸다(findLatest = id 가 가장 큰 글).
        // id 를 4 처럼 하드코딩하지 않는 이유: 롤백된 다른 테스트의 insert 도 auto increment 번호를 소비하므로
        // 실행 순서에 따라 새 글의 id 가 달라질 수 있기 때문이다.
        Post post = postService.findLatest().get();

        // then: 응답 검증
        resultActions
                // handler(): 요청을 실제로 처리한 컨트롤러 클래스와 메서드 이름을 검증한다.
                // → URL + HTTP 메서드가 의도한 메서드(write)로 매핑됐는지 확인. 매핑 실수를 잡아 준다.
                .andExpect(handler().handlerType(ApiV1PostController.class))
                .andExpect(handler().methodName("write"))
                // HTTP 상태코드 201(Created). ResponseAspect 가 RsData 의 resultCode 앞자리("201")를 응답 상태코드로 설정해 준다.
                .andExpect(status().isCreated())
                // jsonPath: 응답 JSON 에서 값을 꺼내는 경로 문법. $ 는 JSON 루트, $.resultCode 는 루트의 resultCode 필드.
                .andExpect(jsonPath("$.resultCode").value("201-1"))
                .andExpect(jsonPath("$.msg").value("%d번 글이 작성되었습니다.".formatted(post.getId())))
                // $.data.id → 루트 아래 data 객체 안의 id 필드 (RsData 의 data 자리에 PostDto 가 들어 있다)
                .andExpect(jsonPath("$.data.id").value(post.getId()))
                // 날짜 비교 트릭: LocalDateTime.toString() 은 "2025-01-01T12:34:56.123456789" 같은 형태다.
                // DB 저장(H2 는 기본 마이크로초까지)이나 JSON 직렬화 과정에서 소수점 아래 자릿수가 달라질 수 있어 완전 일치 비교는 깨지기 쉽다.
                // 그래서 앞 20글자("yyyy-MM-ddTHH:mm:ss.")까지, 즉 초 단위까지만 같은지 startsWith 로 비교한다.
                // Matchers 는 Hamcrest 라이브러리의 매처로, value(...) 에 값 대신 매처를 넣으면 "조건"으로 비교할 수 있다.
                .andExpect(jsonPath("$.data.createDate").value(Matchers.startsWith(post.getCreateDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.data.modifyDate").value(Matchers.startsWith(post.getModifyDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.data.authorId").value(post.getAuthor().getId()))
                .andExpect(jsonPath("$.data.authorName").value(post.getAuthor().getName()))
                // 요청으로 보낸 값이 그대로 저장되고 응답되었는지 확인
                .andExpect(jsonPath("$.data.title").value("제목"))
                .andExpect(jsonPath("$.data.content").value("내용"));
    }

    /**
     * 글 작성 - apiKey 는 틀렸지만 accessToken(JWT)은 유효한 경우.
     *
     * <p>given: Authorization 헤더 = "Bearer wrong-api-key {user1의 유효한 accessToken}"
     * <br>when: POST /api/v1/posts
     * <br>then: 201 Created (작성 성공)
     *
     * <p>왜 중요한가: 인증 로직은 accessToken 을 먼저 확인하고, 유효하면 apiKey 로 DB 를 조회하지 않는다.
     * 즉 "accessToken 만 유효하면 인증된다"(매 요청마다 DB 조회 없이 JWT 로 인증)는 설계를 검증하는 테스트다.
     */
    @Test
    @DisplayName("글 쓰기, with wrong apiKey, with valid accessToken")
    void t14() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        // 서버가 로그인 때 발급하는 것과 같은 방법으로 JWT accessToken 을 직접 만든다.
        String actorAccessToken = memberService.genAccessToken(actor);

        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/posts")
                                // "Bearer {apiKey} {accessToken}" 형식: 공백으로 나눠 두 번째 값은 apiKey, 세 번째 값은 accessToken 으로 해석된다.
                                .header("Authorization", "Bearer wrong-api-key " + actorAccessToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "title": "제목",
                                            "content": "내용"
                                        }
                                        """)
                )
                .andDo(print());

        // 인증이 통과됐는지가 핵심이므로 상태코드까지만 검증한다(응답 본문의 상세 검증은 t1 에서 이미 했다).
        resultActions
                .andExpect(handler().handlerType(ApiV1PostController.class))
                .andExpect(handler().methodName("write"))
                .andExpect(status().isCreated());
    }

    /**
     * 글 작성 - 헤더 대신 쿠키로 인증. apiKey 쿠키는 틀렸지만 accessToken 쿠키는 유효한 경우.
     *
     * <p>given: 쿠키 apiKey=wrong-api-key, accessToken={user1의 유효한 accessToken} (Authorization 헤더 없음)
     * <br>when: POST /api/v1/posts
     * <br>then: 201 Created
     *
     * <p>왜 중요한가: 브라우저(프론트엔드)는 로그인 후 쿠키로 인증 정보를 보낸다. Authorization 헤더가 없을 때
     * 쿠키에서 인증 정보를 읽는 경로도 t14 와 똑같이 동작하는지 확인한다. (위 t14 와 동일한 패턴, 전달 수단만 다름)
     */
    @Test
    @DisplayName("글 쓰기, with wrong apiKey cookie, with valid accessToken cookie")
    void t15() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        String actorAccessToken = memberService.genAccessToken(actor);

        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/posts")
                                // .cookie(...): 요청에 쿠키를 실어 보낸다. 쿠키 이름(apiKey, accessToken)은 Rq.getCookieValue 로 읽는 이름과 같아야 한다.
                                .cookie(
                                        new Cookie("apiKey", "wrong-api-key"),
                                        new Cookie("accessToken", actorAccessToken)
                                )
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "title": "제목",
                                            "content": "내용"
                                        }
                                        """)
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1PostController.class))
                .andExpect(handler().methodName("write"))
                .andExpect(status().isCreated());
    }

    /**
     * 글 작성 실패 - 제목이 빈 문자열인 경우 (유효성 검사).
     *
     * <p>given: user1 로그인, title = ""
     * <br>when: POST /api/v1/posts
     * <br>then: 400 Bad Request, resultCode "400-1", msg 에 어떤 필드가 어떤 규칙을 어겼는지가 나온다
     *
     * <p>왜 중요한가: 잘못된 입력이 DB 까지 가지 않고 {@code @Valid} 단계에서 막히는지 확인한다.
     * PostWriteReqBody 의 title 에는 {@code @NotBlank}, {@code @Size(min = 2, max = 100)} 가 붙어 있어서 빈 문자열은 두 규칙을 모두 어긴다.
     */
    @Test
    @DisplayName("글 작성, without title")
    void t7() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/posts")
                                .header("Authorization", "Bearer " + actorApiKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                // title 을 빈 문자열로 보내 검증 실패를 유도한다.
                                .content("""
                                        {
                                            "title": "",
                                            "content": "내용"
                                        }
                                        """)
                )
                .andDo(print());

        resultActions
                // 검증은 컨트롤러 메서드 본문 실행 직전(인자 변환 단계)에 실패하지만,
                // 어떤 핸들러로 매핑될지는 이미 정해진 뒤라서 handler() 검증이 가능하다.
                .andExpect(handler().handlerType(ApiV1PostController.class))
                .andExpect(handler().methodName("write"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.resultCode").value("400-1"))
                // msg 형식: "필드명-검증어노테이션-기본메시지" 를 정렬한 뒤 줄바꿈으로 이어 붙인 것 (GlobalExceptionHandler 참고).
                // 정렬하는 이유: 검증 오류가 나오는 순서는 보장되지 않으므로, 정렬해야 테스트가 항상 같은 문자열을 기대할 수 있다.
                // 텍스트 블록은 끝에 줄바꿈이 붙고 들여쓰기가 섞이므로 stripIndent().trim() 으로 정리한 뒤 비교한다.
                .andExpect(jsonPath("$.msg").value("""
                        title-NotBlank-must not be blank
                        title-Size-size must be between 2 and 100
                        """.stripIndent().trim()));
    }

    /**
     * 글 작성 실패 - 내용이 빈 문자열인 경우 (유효성 검사).
     *
     * <p>given: user1 로그인, content = ""
     * <br>when: POST /api/v1/posts
     * <br>then: 400 Bad Request, resultCode "400-1",
     * msg = "content-NotBlank-..." + "content-Size-..." (content 는 {@code @Size(min = 2, max = 5000)})
     *
     * <p>위 t7 과 동일한 패턴으로, 검증 대상 필드만 content 로 바뀌었다.
     */
    @Test
    @DisplayName("글 작성, without content")
    void t8() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/posts")
                                .header("Authorization", "Bearer " + actorApiKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "title": "제목",
                                            "content": ""
                                        }
                                        """)
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1PostController.class))
                .andExpect(handler().methodName("write"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.resultCode").value("400-1"))
                .andExpect(jsonPath("$.msg").value("""
                        content-NotBlank-must not be blank
                        content-Size-size must be between 2 and 5000
                        """.stripIndent().trim()));
    }

    /**
     * 글 작성 실패 - JSON 문법 자체가 깨진 경우.
     *
     * <p>given: 따옴표/중괄호가 빠진 잘못된 JSON
     * <br>when: POST /api/v1/posts
     * <br>then: 400 Bad Request, resultCode "400-1", msg "요청 본문이 올바르지 않습니다."
     *
     * <p>t7/t8 은 "JSON 은 맞는데 값이 규칙에 안 맞음"(MethodArgumentNotValidException)이고,
     * 이건 "JSON 을 객체로 바꾸는 것 자체가 실패"(HttpMessageNotReadableException)하는 경우다.
     * 클라이언트 실수에 서버가 500 이 아니라 400 으로 응답하는지 확인한다.
     */
    @Test
    @DisplayName("글 작성, with wrong json syntax")
    void t9() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        String actorApiKey = actor.getApiKey();

        // 일부러 깨뜨린 JSON: 제목" 앞에 여는 따옴표 없음, content" 앞에 여는 따옴표 없음, 닫는 } 없음
        String wrongJsonBody = """
                {
                    "title": 제목",
                    content": "내용"
                """;

        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/posts")
                                .header("Authorization", "Bearer " + actorApiKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(wrongJsonBody)
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1PostController.class))
                .andExpect(handler().methodName("write"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.resultCode").value("400-1"))
                // 한 줄짜리 일반 문자열이라 .stripIndent().trim() 은 사실상 아무 효과가 없다(다른 테스트에서 복사해 온 흔적으로 보인다).
                .andExpect(jsonPath("$.msg").value("요청 본문이 올바르지 않습니다.".stripIndent().trim()));
    }

    /**
     * 글 작성 실패 - 인증 정보 없이 요청한 경우.
     *
     * <p>given: Authorization 헤더도, 인증 쿠키도 없음
     * <br>when: POST /api/v1/posts
     * <br>then: 401 Unauthorized, resultCode "401-1", msg "로그인 후 이용해주세요."
     *
     * <p>흐름: CustomAuthenticationFilter 는 apiKey/accessToken 이 둘 다 없으면 SecurityContext 를 비운 채(익명) 그냥 통과시킨다.
     * 그 뒤 SecurityConfig 의 인가 규칙에서 POST /api/v1/posts 는 authenticated() 대상이라 거부되고,
     * authenticationEntryPoint 가 401-1 JSON 응답을 직접 쓴다.
     * 요청이 컨트롤러(write)까지 가지 않으므로 이 테스트에는 handler() 검증이 없다.
     *
     * <p>왜 중요한가: 로그인하지 않은 사용자가 글을 쓸 수 없도록 막는지 확인한다. 실패/보안 케이스 테스트는 성공 케이스만큼 중요하다.
     */
    @Test
    @DisplayName("글 쓰기, without authorization header")
    void t10() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/posts")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "title": "제목",
                                            "content": "내용"
                                        }
                                        """)
                )
                .andDo(print());

        resultActions
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-1"))
                .andExpect(jsonPath("$.msg").value("로그인 후 이용해주세요."));
    }

    /**
     * 글 작성 실패 - Authorization 헤더에 존재하지 않는 apiKey 를 넣은 경우.
     *
     * <p>given: Authorization: Bearer wrong-api-key (accessToken 없음)
     * <br>when: POST /api/v1/posts
     * <br>then: 401 Unauthorized, resultCode "401-3", msg "API 키가 유효하지 않습니다."
     *
     * <p>t10 과의 차이: t10 은 인가 단계(authenticationEntryPoint)에서 막히지만, 이번에는 그보다 앞선
     * CustomAuthenticationFilter 단계에서 apiKey 로 회원을 못 찾아 바로 ServiceException 이 나고, 필터가 JSON 응답을 직접 써 버린다.
     * 두 경우 모두 요청이 컨트롤러까지 가지 않으므로 handler() 검증이 없다(요청을 처리한 핸들러가 없기 때문).
     */
    @Test
    @DisplayName("글 쓰기, with wrong authorization header")
    void t11() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/posts")
                                .header("Authorization", "Bearer wrong-api-key")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "title": "제목",
                                            "content": "내용"
                                        }
                                        """)
                )
                .andDo(print());

        resultActions
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-3"))
                .andExpect(jsonPath("$.msg").value("API 키가 유효하지 않습니다."));
    }


    /**
     * 글 수정 성공 - 작성자 본인이 수정하는 경우.
     *
     * <p>given: 1번 글과 그 작성자(user1)의 apiKey
     * <br>when: PUT /api/v1/posts/1 에 새 제목/내용 JSON 을 보낸다
     * <br>then: 200 OK, resultCode "200-1", msg "1번 글이 수정되었습니다."
     */
    @Test
    @DisplayName("글 수정")
    void t2() throws Exception {
        int id = 1;
        // 작성자를 "user1" 로 하드코딩하지 않고 글에서 직접 꺼낸다 → 테스트 데이터가 바뀌어도 "작성자 본인"이라는 의도가 유지된다.
        Post post = postService.findById(id).get();
        Member actor = post.getAuthor();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        // put(...): HTTP PUT 요청. 수정할 글 id 는 URL 경로(@PathVariable)로 전달한다.
                        put("/api/v1/posts/" + id)
                                .header("Authorization", "Bearer " + actorApiKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "title": "제목 new",
                                            "content": "내용 new"
                                        }
                                        """)
                )
                .andDo(print());

        // 응답 메시지까지만 검증한다. 더 꼼꼼하게 하려면 DB 에서 글을 다시 조회해
        // 제목/내용이 실제로 "제목 new"/"내용 new" 로 바뀌었는지도 확인하면 좋다(응답만 보고 저장을 믿지 않기).
        resultActions
                .andExpect(handler().handlerType(ApiV1PostController.class))
                .andExpect(handler().methodName("modify"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCode").value("200-1"))
                .andExpect(jsonPath("$.msg").value("%d번 글이 수정되었습니다.".formatted(id)));
    }

    /**
     * 글 수정 실패 - 작성자가 아닌 사용자가 수정하려는 경우 (권한 없는 사용자 차단).
     *
     * <p>given: 1번 글(작성자 user1) + 다른 사용자 user3 의 apiKey
     * <br>when: PUT /api/v1/posts/1
     * <br>then: 403 Forbidden, resultCode "403-1", msg "1번 글 수정 권한이 없습니다."
     *
     * <p>401(인증 실패: 누구인지 모름)과 403(인가 실패: 누구인지는 알지만 권한이 없음)의 차이를 기억하자.
     * 권한 검사는 Post.checkActorCanModify(actor) 에서 한다.
     */
    @Test
    @DisplayName("글 수정, without permission")
    void t12() throws Exception {
        int id = 1;

        Member actor = memberService.findByUsername("user3").get();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        put("/api/v1/posts/" + id)
                                .header("Authorization", "Bearer " + actorApiKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "title": "제목 new",
                                            "content": "내용 new"
                                        }
                                        """)
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1PostController.class))
                .andExpect(handler().methodName("modify"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.resultCode").value("403-1"))
                .andExpect(jsonPath("$.msg").value("%d번 글 수정 권한이 없습니다.".formatted(id)));
    }


    /**
     * 글 삭제 성공 - 작성자 본인이 삭제하는 경우.
     *
     * <p>given: 1번 글과 그 작성자의 apiKey
     * <br>when: DELETE /api/v1/posts/1
     * <br>then: 200 OK, resultCode "200-1", msg "1번 글이 삭제되었습니다."
     *
     * <p>테스트가 끝나면 롤백되므로 1번 글이 지워진 상태가 다른 테스트(1번 글을 쓰는 t2, t4 등)에 남지 않는다.
     */
    @Test
    @DisplayName("글 삭제")
    void t3() throws Exception {
        int id = 1;
        Post post = postService.findById(id).get();
        Member actor = post.getAuthor();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        // delete(...): HTTP DELETE 요청. 보낼 본문이 없으므로 contentType/content 도 없다.
                        delete("/api/v1/posts/" + id)
                                .header("Authorization", "Bearer " + actorApiKey)
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1PostController.class))
                .andExpect(handler().methodName("delete"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCode").value("200-1"))
                .andExpect(jsonPath("$.msg").value("%d번 글이 삭제되었습니다.".formatted(id)));
    }

    /**
     * 글 삭제 실패 - 작성자가 아닌 사용자가 삭제하려는 경우 (권한 없는 사용자 차단).
     *
     * <p>given: 1번 글(작성자 user1) + user3 의 apiKey
     * <br>when: DELETE /api/v1/posts/1
     * <br>then: 403 Forbidden, resultCode "403-2", msg "1번 글 삭제 권한이 없습니다."
     *
     * <p>t12 와 동일한 패턴. 수정은 403-1, 삭제는 403-2 로 resultCode 를 구분해 어떤 권한 검사에서 막혔는지 알 수 있게 했다.
     */
    @Test
    @DisplayName("글 삭제, without permission")
    void t13() throws Exception {
        int id = 1;

        Member actor = memberService.findByUsername("user3").get();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        delete("/api/v1/posts/" + id)
                                .header("Authorization", "Bearer " + actorApiKey)
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1PostController.class))
                .andExpect(handler().methodName("delete"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.resultCode").value("403-2"))
                .andExpect(jsonPath("$.msg").value("%d번 글 삭제 권한이 없습니다.".formatted(id)));
    }


    /**
     * 글 단건 조회 성공.
     *
     * <p>given: 1번 글 (조회는 로그인이 필요 없으므로 인증 헤더 없이 요청)
     * <br>when: GET /api/v1/posts/1
     * <br>then: 200 OK, 응답 JSON 의 각 필드가 DB 의 1번 글과 같다
     *
     * <p>조회 API 는 RsData 로 감싸지 않고 PostDto 를 그대로 반환하므로 경로가 $.data.id 가 아니라 $.id 다.
     */
    @Test
    @DisplayName("글 단건조회")
    void t4() throws Exception {
        int id = 1;

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/posts/" + id)
                )
                .andDo(print());

        // 응답과 비교할 기준값을 서비스로 직접 조회한다(응답이 DB 값을 정확히 반영하는지 확인하기 위함).
        Post post = postService.findById(id).get();

        resultActions
                .andExpect(handler().handlerType(ApiV1PostController.class))
                .andExpect(handler().methodName("getItem"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(post.getId()))
                // 날짜는 t1 과 같은 이유로 앞 20글자(초 단위)까지만 비교
                .andExpect(jsonPath("$.createDate").value(Matchers.startsWith(post.getCreateDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.modifyDate").value(Matchers.startsWith(post.getModifyDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.authorId").value(post.getAuthor().getId()))
                .andExpect(jsonPath("$.authorName").value(post.getAuthor().getName()))
                .andExpect(jsonPath("$.title").value(post.getTitle()))
                .andExpect(jsonPath("$.content").value(post.getContent()));
    }

    /**
     * 글 단건 조회 실패 - 존재하지 않는 글.
     *
     * <p>given: 존재할 수 없는 id (Integer.MAX_VALUE)
     * <br>when: GET /api/v1/posts/2147483647
     * <br>then: 404 Not Found, resultCode "404-1", msg "해당 데이터가 존재하지 않습니다."
     *
     * <p>흐름: 컨트롤러의 postService.findById(id).get() 이 빈 Optional 에서 NoSuchElementException 을 던지고,
     * GlobalExceptionHandler 가 이를 404 로 바꿔 준다. 500 에러 대신 의미 있는 404 를 주는지 확인한다.
     */
    @Test
    @DisplayName("글 단건조회, 404")
    void t6() throws Exception {
        // 999 같은 숫자는 언젠가 실제로 생길 수 있지만, int 최댓값은 사실상 생기지 않으므로 "없는 데이터"로 쓰기 안전하다.
        int id = Integer.MAX_VALUE;

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/posts/" + id)
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1PostController.class))
                .andExpect(handler().methodName("getItem"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.resultCode").value("404-1"))
                .andExpect(jsonPath("$.msg").value("해당 데이터가 존재하지 않습니다."));
    }


    /**
     * 글 다건(목록) 조회.
     *
     * <p>given: BaseInitData 로 들어간 글 3개
     * <br>when: GET /api/v1/posts
     * <br>then: 200 OK, 응답 JSON 배열의 길이와 각 원소가 DB 의 글 목록과 순서대로 일치한다
     */
    @Test
    @DisplayName("글 다건조회")
    void t5() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/posts")
                )
                .andDo(print());

        // 기준값: DB 의 전체 글 목록. 개수를 3 으로 하드코딩하지 않아 테스트 데이터가 바뀌어도 테스트가 깨지지 않는다.
        List<Post> posts = postService.findAll();

        resultActions
                .andExpect(handler().handlerType(ApiV1PostController.class))
                .andExpect(handler().methodName("getItems"))
                .andExpect(status().isOk())
                // $.length() : 루트가 JSON 배열이므로 배열의 길이를 구하는 jsonPath 함수
                .andExpect(jsonPath("$.length()").value(posts.size()));

        // 배열의 i 번째 원소는 $[i] 로 접근한다. "$[%d].id".formatted(i) → "$[0].id", "$[1].id" ...
        // 각 원소의 필드 비교는 t4(단건 조회)와 동일한 패턴
        for (int i = 0; i < posts.size(); i++) {
            Post post = posts.get(i);
            resultActions
                    .andExpect(jsonPath("$[%d].id".formatted(i)).value(post.getId()))
                    .andExpect(jsonPath("$[%d].createDate".formatted(i)).value(Matchers.startsWith(post.getCreateDate().toString().substring(0, 20))))
                    .andExpect(jsonPath("$[%d].modifyDate".formatted(i)).value(Matchers.startsWith(post.getModifyDate().toString().substring(0, 20))))
                    .andExpect(jsonPath("$[%d].authorId".formatted(i)).value(post.getAuthor().getId()))
                    .andExpect(jsonPath("$[%d].authorName".formatted(i)).value(post.getAuthor().getName()))
                    .andExpect(jsonPath("$[%d].title".formatted(i)).value(post.getTitle()))
                    .andExpect(jsonPath("$[%d].content".formatted(i)).value(post.getContent()));
        }
    }
}