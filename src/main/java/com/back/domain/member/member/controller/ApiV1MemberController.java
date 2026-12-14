package com.back.domain.member.member.controller;


import com.back.domain.member.member.dto.MemberDto;
import com.back.domain.member.member.dto.MemberWithUsernameDto;
import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import com.back.global.exception.ServiceException;
import com.back.global.rq.Rq;
import com.back.global.rsData.RsData;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/**
 * 일반 사용자용 회원 API 컨트롤러 (회원가입, 로그인, 로그아웃, 내 정보).
 * <p>
 * 인증 흐름 요약:
 * <ol>
 *   <li>회원가입(POST /api/v1/members) : 회원 생성 + apiKey 랜덤 발급</li>
 *   <li>로그인(POST /api/v1/members/login) : 비밀번호 확인 후 apiKey와 accessToken(JWT)을
 *       응답 body와 HttpOnly 쿠키 두 곳에 담아 준다</li>
 *   <li>이후 요청 : 클라이언트는 {@code Authorization: Bearer {apiKey} {accessToken}} 헤더 또는 쿠키로 인증 정보를 보낸다.
 *       CustomAuthenticationFilter가 이를 해석해 "현재 로그인한 회원(actor)"을 알아내고, Rq와 SecurityContext에 넣어 둔다.
 *       → SecurityConfig의 인가 규칙이 로그인 필요 여부를 검사 → 컨트롤러는 rq.getActor()로 그 회원을 꺼내 쓴다</li>
 *   <li>로그아웃(DELETE /api/v1/members/logout) : 인증 쿠키를 삭제</li>
 * </ol>
 * <p>
 * URL에 v1을 넣는 이유: API 스펙이 크게 바뀌면 /api/v2를 새로 만들어, 기존 클라이언트를 깨뜨리지 않고 공존시킬 수 있다(API 버저닝).
 * <p>
 * {@code @RestController} = @Controller + @ResponseBody. 반환 객체를 뷰 이름이 아니라 JSON으로 직렬화해서 응답한다.
 */
@RestController
@RequestMapping("/api/v1/members")
@RequiredArgsConstructor
// @Tag : Swagger(SpringDoc) UI에서 API를 묶어 보여줄 그룹 이름/설명
@Tag(name = "ApiV1MemberController", description = "API 회원 컨트롤러")
// @SecurityRequirement : Swagger UI에서 이 컨트롤러의 API를 호출할 때 "bearerAuth" 인증 방식(Authorization 헤더)을 쓰도록 표시.
// 문서화용일 뿐 실제 보안 검사를 하지는 않는다. bearerAuth 정의는 SpringDocConfig에 있다.
@SecurityRequirement(name = "bearerAuth")
public class ApiV1MemberController {
    private final MemberService memberService;
    // Rq는 "현재 요청(Request)"을 다루는 도우미. 로그인 회원(actor) 조회, 쿠키/헤더 읽기·쓰기를 담당한다.
    // Rq는 @RequestScope 빈이라 싱글톤 컨트롤러에는 프록시가 주입되고, 호출할 때마다 현재 요청의 Rq 인스턴스로 연결된다.
    // 그래서 동시에 여러 요청이 와도 서로의 actor가 섞이지 않는다.
    private final Rq rq;


    /**
     * 회원가입 요청 body.
     * <p>
     * 컨트롤러 안에 record로 선언한 이유: 이 API에서만 쓰는 요청 형식이라, 사용하는 곳 가까이에 두어 찾기 쉽게 한 것이다.
     * 필드에 붙은 Bean Validation 어노테이션은 컨트롤러 파라미터의 {@code @Valid}가 있어야 실제로 검사된다.
     * 검사에 실패하면 MethodArgumentNotValidException이 발생하고 GlobalExceptionHandler가 400-1로 응답한다.
     *
     * @param username 아이디 (공백 불가, 2~30자)
     * @param password 비밀번호 (공백 불가, 2~30자)
     * @param nickname 닉네임 (공백 불가, 2~30자)
     */
    public record MemberJoinReqBody(
            // @NotBlank : null, "", "   " (공백만) 모두 거부. @NotNull/@NotEmpty보다 문자열에 가장 엄격한 검사
            @NotBlank
            @Size(min = 2, max = 30)
            String username,
            @NotBlank
            @Size(min = 2, max = 30)
            String password,
            @NotBlank
            @Size(min = 2, max = 30)
            String nickname
    ) {
    }

    /**
     * 회원가입.
     * <p>
     * POST /api/v1/members
     * <ul>
     *   <li>성공: 201-1 (HTTP 201 Created) + 가입한 회원 정보(MemberDto)</li>
     *   <li>실패: 409-1 이미 존재하는 아이디 / 400-1 요청 값 검증 실패</li>
     * </ul>
     * REST 관례상 "새 리소스 생성"이므로 URL은 /members(복수형 컬렉션)에 POST, 성공 코드는 201을 쓴다.
     * resultCode 앞자리(201)는 ResponseAspect가 실제 HTTP 상태코드로 설정해 준다.
     *
     * @param reqBody 회원가입 정보(JSON body)
     * @return 결과 코드, 환영 메시지, 가입한 회원 정보
     */
    @PostMapping
    // 쓰기 작업(INSERT)이 있으므로 일반 트랜잭션. 메서드가 예외 없이 끝나면 커밋, RuntimeException이 나면 롤백된다.
    @Transactional
    public RsData<MemberDto> join(
            // @RequestBody : HTTP body의 JSON을 Jackson이 record로 변환 / @Valid : 위의 검증 어노테이션을 실행
            @RequestBody @Valid MemberJoinReqBody reqBody
    ) {
        Member member = memberService.join(
                reqBody.username(),
                reqBody.password(),
                reqBody.nickname()
        );

        return new RsData<>(
                "201-1",
                "%s님 환영합니다. 회원가입이 완료되었습니다.".formatted(member.getName()),
                // 엔티티를 그대로 반환하지 않고 DTO로 변환 (password, apiKey 노출 방지)
                new MemberDto(member)
        );
    }


    /**
     * 로그인 요청 body.
     *
     * @param username 아이디 (공백 불가, 2~30자)
     * @param password 비밀번호 (공백 불가, 2~30자)
     */
    public record MemberLoginReqBody(
            @NotBlank
            @Size(min = 2, max = 30)
            String username,
            @NotBlank
            @Size(min = 2, max = 30)
            String password
    ) {
    }

    /**
     * 로그인 응답 body(RsData의 data 부분).
     * <p>
     * apiKey와 accessToken을 쿠키뿐 아니라 body로도 주는 이유: 쿠키를 자동으로 다루지 못하는 클라이언트
     * (모바일 앱, Postman, 다른 서버 등)는 이 값을 받아 저장해 두었다가 Authorization 헤더에 직접 실어 보내야 하기 때문이다.
     *
     * @param item        로그인한 회원 정보
     * @param apiKey      장기 인증 키 (DB 저장, accessToken 재발급에 사용)
     * @param accessToken 단기 인증 토큰(JWT, 기본 20분)
     */
    public record MemberLoginResBody(
            MemberDto item,
            String apiKey,
            String accessToken
    ) {
    }

    /**
     * 로그인.
     * <p>
     * POST /api/v1/members/login
     * <ul>
     *   <li>성공: 200-1 + 회원 정보, apiKey, accessToken (그리고 apiKey/accessToken 쿠키 설정)</li>
     *   <li>실패: 401-1 존재하지 않는 아이디 / 401-1 비밀번호 불일치 / 400-1 요청 값 검증 실패</li>
     * </ul>
     * 로그인은 "세션(토큰) 생성" 행위라서 GET이 아닌 POST를 쓴다. 비밀번호가 URL(쿼리스트링)에 남으면
     * 서버 로그, 브라우저 기록 등에 노출되므로 반드시 body로 받아야 한다.
     *
     * @param reqBody 아이디/비밀번호(JSON body)
     * @return 결과 코드, 환영 메시지, 로그인 결과(회원 정보 + 인증 키들)
     */
    @PostMapping("/login")
    // 조회만 하므로 readOnly 트랜잭션. Hibernate가 변경 감지(dirty checking)용 스냅샷을 만들지 않아 약간 더 가볍고,
    // "이 메서드는 데이터를 바꾸지 않는다"는 의도를 코드로 드러낸다.
    @Transactional(readOnly = true)
    public RsData<MemberLoginResBody> login(
            @RequestBody @Valid MemberLoginReqBody reqBody
    ) {
        Member member = memberService.findByUsername(reqBody.username())
                // Optional이 비어 있으면 예외를 던짐. 404가 아니라 401(인증 실패)로 응답한다.
                // 참고: 보안상 실무에서는 "아이디가 없음"과 "비밀번호 틀림"을 같은 메시지로 응답하는 경우가 많다.
                // (메시지가 다르면 공격자가 어떤 아이디가 가입되어 있는지 알아낼 수 있기 때문)
                .orElseThrow(() -> new ServiceException("401-1", "존재하지 않는 아이디입니다."));

        memberService.checkPassword(
                member,
                reqBody.password()
        );

        String accessToken = memberService.genAccessToken(member);

        // 브라우저 클라이언트용: 인증 정보를 쿠키로 내려주면 이후 요청마다 브라우저가 자동으로 보내준다.
        // Rq.setCookie는 HttpOnly 쿠키를 만든다 → 자바스크립트(document.cookie)로 읽을 수 없어서
        // XSS 공격으로 스크립트가 주입되더라도 토큰을 훔쳐가기 어렵다.
        rq.setCookie("apiKey", member.getApiKey());
        rq.setCookie("accessToken", accessToken);

        return new RsData<>(
                "200-1",
                "%s님 환영합니다.".formatted(member.getName()),
                new MemberLoginResBody(
                        new MemberDto(member),
                        member.getApiKey(),
                        accessToken
                )
        );
    }


    /**
     * 로그아웃.
     * <p>
     * DELETE /api/v1/members/logout
     * <ul>
     *   <li>성공: 200-1 (항상 성공)</li>
     * </ul>
     * "인증 정보(쿠키)를 삭제한다"는 의미라서 DELETE 메서드를 쓴다.
     * 서버는 쿠키 삭제만 지시할 뿐, 서버 쪽에서 apiKey나 JWT를 무효화하지는 않는다.
     * (JWT는 상태가 없어서 만료 전까지 유효하다. 헤더 방식 클라이언트는 스스로 키를 버려야 한다)
     * CustomAuthenticationFilter에서 /logout은 인증 처리 없이 통과하고, SecurityConfig에서도 permitAll이라 로그인 없이 호출할 수 있다.
     *
     * @return 결과 코드와 메시지 (data 없음)
     */
    @DeleteMapping("/logout")
    public RsData<Void> logout() {
        // 쿠키는 서버가 직접 지울 수 없다. 같은 이름·같은 path에 빈 값 + Max-Age=0인 쿠키를 내려보내면
        // 브라우저가 기존 쿠키를 즉시 만료시켜 삭제한다 (Rq.setCookie 참고).
        rq.deleteCookie("apiKey");
        rq.deleteCookie("accessToken");

        return new RsData<>(
                "200-1",
                "로그아웃 되었습니다."
        );
    }


    /**
     * 내 정보 조회.
     * <p>
     * GET /api/v1/members/me
     * <ul>
     *   <li>성공: HTTP 200 + MemberWithUsernameDto (RsData로 감싸지 않고 DTO를 바로 반환)</li>
     *   <li>실패: 401-1 로그인 필요(인증 정보 없음 → SecurityConfig의 authenticationEntryPoint)
     *       / 401-2 Authorization 헤더가 Bearer 형식이 아님 / 401-3 유효하지 않은 apiKey (둘 다 CustomAuthenticationFilter)
     *       / 404-1 회원이 존재하지 않음(NoSuchElementException → GlobalExceptionHandler)</li>
     * </ul>
     * 401 계열은 모두 컨트롤러에 도달하기 전 시큐리티 필터 단계에서 응답된다(/me는 authenticated() 규칙 대상).
     * 본인 정보이므로 username까지 포함한 DTO를 반환한다.
     *
     * @return 현재 로그인한 회원 정보
     */
    @GetMapping("/me")
    @Transactional(readOnly = true)
    public MemberWithUsernameDto me() {
        // rq.getActor()는 필터가 넣어 둔 회원을 돌려준다. accessToken이 유효했다면 JWT payload로 만든 "가벼운" 객체다(id, username, name만 있음).
        // 응답에 createDate/modifyDate가 필요하므로 id로 DB에서 완전한 엔티티를 다시 조회한다.
        // Optional.get()은 값이 없으면 NoSuchElementException → GlobalExceptionHandler가 404-1로 응답한다.
        Member actor = memberService.findById(rq.getActor().getId()).get();

        return new MemberWithUsernameDto(actor);
    }
}