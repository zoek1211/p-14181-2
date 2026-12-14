package com.back.global.security;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import com.back.global.exception.ServiceException;
import com.back.global.rq.Rq;
import com.back.global.rsData.RsData;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 모든 /api/ 요청마다 실행되는 커스텀 인증 필터.
 * <p>
 * 요청의 Authorization 헤더("Bearer {apiKey} {accessToken}") 또는 쿠키(apiKey, accessToken)를 읽어서
 * 1) accessToken(JWT)이 유효하면 DB 조회 없이 통과,
 * 2) JWT가 없거나 만료됐으면 apiKey로 DB에서 회원을 확인하고,
 * 3) JWT가 만료됐던 경우에는 새 accessToken을 발급해 쿠키/헤더로 돌려준다(자동 재발급).
 * 회원이 확인되면 4) rq.setActor()로 Rq에 저장하고, 5) SecurityContextHolder에 Authentication을 넣어
 * 스프링 시큐리티에게 "이 요청은 인증된 사용자의 요청"이라고 알려 준다.
 * <p>
 * 인증 정보가 아예 없으면 SecurityContext를 비워 둔 채(익명 사용자) 그냥 통과시킨다.
 * 이후 SecurityConfig의 인가 규칙이 로그인 필요 여부를 판단하고, 막히면 authenticationEntryPoint가 401-1을 응답한다.
 * 반면 인증 정보가 있는데 잘못된 경우(401-2 형식 오류, 401-3 잘못된 apiKey)는 이 필터가 직접 에러 응답을 쓴다.
 * <p>
 * 요청 흐름: 클라이언트 → [Security 필터 체인: 이 필터(인증) → 인가 규칙 검사(SecurityConfig)]
 * → DispatcherServlet → 컨트롤러(rq.getActor()로 현재 회원 사용, 소유권 검사)
 */
@Component
@RequiredArgsConstructor
// OncePerRequestFilter: 한 요청에 딱 한 번만 실행되도록 보장하는 필터 베이스 클래스.
// @Component 필터는 서블릿 필터로도 자동 등록되고 SecurityConfig에서 체인에도 추가되므로, 중복 실행을 막는 데 도움이 된다.
public class CustomAuthenticationFilter extends OncePerRequestFilter {
    private final MemberService memberService;
    private final Rq rq;

    /**
     * 필터 진입점. 실제 로직은 work()에 맡기고, 여기서는 ServiceException을 잡아 JSON 에러 응답으로 바꾼다.
     *
     * @param request     현재 요청
     * @param response    현재 응답
     * @param filterChain 다음 필터로 넘기기 위한 체인
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        // logger: 부모(GenericFilterBean)가 제공하는 로거. debug 레벨이라 로그 설정에 따라 보이지 않을 수 있다.
        logger.debug("Processing request for " + request.getRequestURI());

        try {
            work(request, response, filterChain);
        // 필터는 DispatcherServlet 바깥에서 실행되므로 @RestControllerAdvice(GlobalExceptionHandler)가 예외를 잡지 못한다.
        // 그래서 여기서 직접 잡아 RsData 형식의 JSON을 응답 본문에 써 준다.
        } catch (ServiceException e) {
            RsData<Void> rsData = e.getRsData();
            response.setContentType("application/json; charset=UTF-8");
            response.setStatus(rsData.statusCode());
            // 문자열로 JSON을 직접 조립한다. msg에 큰따옴표(")가 들어가면 JSON이 깨질 수 있어 실무에선 ObjectMapper로 직렬화하는 편이 안전하다.
            response.getWriter().write("""
                    {
                        "resultCode": "%s",
                        "msg": "%s"
                    }
                    """.formatted(rsData.resultCode(), rsData.msg()));
        }
    }

    /**
     * 실제 인증 처리 로직.
     *
     * @param request     현재 요청
     * @param response    현재 응답
     * @param filterChain 다음 필터로 넘기기 위한 체인
     * @throws ServiceException 형식이 잘못되었거나 apiKey가 유효하지 않을 때 (doFilterInternal에서 잡아 응답으로 변환)
     */
    private void work(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        // API 요청이 아니라면 패스
        if (!request.getRequestURI().startsWith("/api/")) {
            // doFilter(): 다음 필터(최종적으로 컨트롤러)로 요청을 넘긴다. 호출하지 않으면 요청이 여기서 멈춘다.
            filterChain.doFilter(request, response);
            return;
        }

        // 인증, 인가가 필요없는 API 요청이라면 패스
        // (예: 쿠키에 만료/잘못된 apiKey가 남아 있어도 로그인·로그아웃은 401-3 없이 동작해야 한다.)
        // 참고: 실제 회원가입 URL은 POST /api/v1/members라서 "/join"은 매칭되지 않는다.
        // 회원가입은 인증 정보가 없으면 아래에서 익명으로 통과하고, SecurityConfig의 permitAll 규칙으로 허용된다.
        if (List.of("/api/v1/members/login", "/api/v1/members/logout", "/api/v1/members/join").contains(request.getRequestURI())) {
            filterChain.doFilter(request, response);
            return;
        }

        // 인증 정보 추출: 1순위 Authorization 헤더, 없으면 2순위 쿠키.
        // 헤더 형식은 "Bearer {apiKey} {accessToken}" — 이 프로젝트만의 약속이다. (표준은 보통 "Bearer {토큰}" 하나)
        String apiKey;
        String accessToken;

        String headerAuthorization = rq.getHeader("Authorization", "");

        if (!headerAuthorization.isBlank()) {
            // 값 없이 "Bearer"만 온 경우 뒤에 공백을 붙여 "Bearer " 형식 검사를 통과시킨다.
            // 그러면 apiKey가 빈 문자열이 되어 "인증 정보 없음(익명)"으로 처리되고,
            // 401-2(형식 오류) 대신 인가 단계에서 401-1(로그인 필요)이 나가게 된다.
            if (headerAuthorization.equals("Bearer")) headerAuthorization += " ";

            if (!headerAuthorization.startsWith("Bearer "))
                throw new ServiceException("401-2", "Authorization 헤더가 Bearer 형식이 아닙니다.");

            // split(" ", 3): 최대 3조각 → [0]"Bearer", [1]apiKey, [2]accessToken(없을 수도 있음)
            String[] headerAuthorizationBits = headerAuthorization.split(" ", 3);

            apiKey = headerAuthorizationBits[1];
            accessToken = headerAuthorizationBits.length == 3 ? headerAuthorizationBits[2] : "";
        } else {
            apiKey = rq.getCookieValue("apiKey", "");
            accessToken = rq.getCookieValue("accessToken", "");
        }

        logger.debug("apiKey : " + apiKey);
        logger.debug("accessToken : " + accessToken);

        boolean isApiKeyExists = !apiKey.isBlank();
        boolean isAccessTokenExists = !accessToken.isBlank();

        // 인증 정보가 하나도 없으면 비로그인 요청으로 보고 그냥 통과시킨다(SecurityContext는 비어 있음 = 익명).
        // 여기서 401을 내지 않는 이유: GET 글 목록처럼 비로그인도 쓸 수 있는 API가 있기 때문이다.
        // 로그인이 필요한 URL인지는 SecurityConfig의 인가 규칙이 판단하고, 막히면 authenticationEntryPoint가 401-1을 응답한다.
        if (!isApiKeyExists && !isAccessTokenExists) {
            filterChain.doFilter(request, response);
            return;
        }

        Member member = null;
        boolean isAccessTokenValid = false;

        // accessToken(JWT)을 먼저 확인: 서명 검증만으로 회원 정보를 얻으므로 DB 조회가 필요 없다(JWT의 장점).
        if (isAccessTokenExists) {
            Map<String, Object> payload = memberService.payload(accessToken);

            // payload가 null이면 만료됐거나 위조된 토큰이다.
            if (payload != null) {
                int id = (int) payload.get("id");
                String username = (String) payload.get("username");
                String name = (String) payload.get("name");
                // DB에서 가져온 엔티티가 아니라 JWT 정보로 만든 임시 Member 객체다(영속성 컨텍스트가 관리하지 않음).
                member = new Member(id, username, name);

                isAccessTokenValid = true;
            }
        }

        // JWT가 없거나 무효하면 apiKey로 DB에서 회원을 찾는다(fallback). 못 찾으면 401.
        if (member == null) {
            member = memberService
                    .findByApiKey(apiKey)
                    .orElseThrow(() -> new ServiceException("401-3", "API 키가 유효하지 않습니다."));
        }

        // 토큰을 보냈는데 무효했다면(대개 만료) 새 accessToken을 발급해 쿠키와 응답 헤더로 내려준다.
        // 클라이언트는 다시 로그인하지 않아도 다음 요청부터 새 토큰을 쓰게 된다.
        if (isAccessTokenExists && !isAccessTokenValid) {
            String actorAccessToken = memberService.genAccessToken(member);

            rq.setCookie("accessToken", actorAccessToken);
            rq.setHeader("Authorization", actorAccessToken);
        }

        // 확인된 회원을 요청 스코프 빈 Rq에 저장해 둔다.
        // 컨트롤러는 rq.getActor()로 이 값을 꺼내 쓰므로, 헤더/쿠키 파싱을 다시 할 필요가 없다.
        rq.setActor(member);

        // 권한(GrantedAuthority) 목록: 스프링 시큐리티가 인가 판단(hasRole 등)에 쓰는 값이다.
        // hasRole("ADMIN")은 내부적으로 "ROLE_ADMIN" 권한이 있는지 검사하므로, 여기서는 반드시 "ROLE_" 접두사를 붙여야 한다.
        // (접두사 없이 비교하고 싶다면 hasAuthority("ADMIN")을 쓰는 방식도 있다.)
        // 일반 회원은 별도 권한이 없으므로 빈 목록을 준다.
        Collection<? extends GrantedAuthority> authorities = member.isAdmin() ?
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")) : List.of();

        // UserDetails: 스프링 시큐리티가 이해하는 "사용자 정보" 형식.
        // 우리 엔티티 Member를 그대로 쓰지 않고, 시큐리티용 객체(SecurityUser)로 감싸 id, name까지 함께 담는다.
        UserDetails user = new SecurityUser(
                member.getId(),
                member.getUsername(),
                member.getName(),
                authorities
        );

        // Authentication: "누가(principal), 어떤 자격으로(credentials), 어떤 권한(authorities)을 가졌는지"를 담는 인증 결과 객체.
        // 권한 목록을 받는 3-인자 생성자를 쓰면 isAuthenticated()가 true인 "인증 완료" 토큰이 만들어진다.
        // 이름은 UsernamePassword지만 폼 로그인 전용은 아니다. 이미 인증을 마친 사용자를 표현할 때도 흔히 쓰인다.
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                user,
                user.getPassword(),
                user.getAuthorities()
        );

        // 이 시점 이후부터는 시큐리티가 이 요청을 인증된 사용자의 요청이다.
        // SecurityContextHolder: 현재 요청(스레드)의 인증 정보를 보관하는 곳.
        // 뒤에 오는 인가 검사(SecurityConfig의 authenticated(), hasRole(...))가 여기 담긴 Authentication을 보고 통과 여부를 결정한다.
        // 세션에 로그인 상태를 저장하는 방식이 아니라, 이 필터가 요청마다 헤더/쿠키를 보고 새로 채우는 구조다.
        SecurityContextHolder
                .getContext()
                .setAuthentication(authentication);

        filterChain.doFilter(request, response);
    }
}