package com.back.global.rq;

import com.back.domain.member.member.entity.Member;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;

import java.util.Arrays;
import java.util.Optional;

/**
 * 현재 HTTP 요청/응답을 편하게 다루기 위한 도우미(Request Helper) 빈.
 * <p>
 * 헤더/쿠키 읽기·쓰기와 함께, 이번 요청을 보낸 "현재 회원(actor)"을 보관한다.
 * actor는 CustomAuthenticationFilter가 인증에 성공했을 때 setActor()로 넣어 주고,
 * 컨트롤러는 rq.getActor()로 꺼내 글 작성자 지정, 소유권(수정/삭제 권한) 검사 등에 쓴다.
 * <p>
 * 예전에는 getActor() 안에서 헤더/쿠키를 직접 파싱하고 401을 던졌지만,
 * 이제 인증은 필터, 로그인 필요 여부·관리자 권한 판단은 SecurityConfig가 맡으므로 여기에는 단순 getter만 남았다.
 * 그래서 로그인이 필요한 URL에서는 컨트롤러에 도달했다면 actor가 이미 채워져 있다고 볼 수 있다.
 * (비로그인도 허용된 URL에서 비로그인 요청이면 actor는 null이다.)
 */
// @RequestScope: HTTP 요청마다 새 Rq 인스턴스를 만든다(요청이 끝나면 버려짐).
// actor처럼 "요청별 상태"를 필드에 저장하게 되었기 때문에 필요하다.
// 기본(싱글톤)이면 모든 요청이 하나의 Rq를 공유해서, A의 요청 처리 중에 B의 회원 정보가 actor에 덮어써지는 사고가 날 수 있다.
// 싱글톤인 필터/컨트롤러에 주입될 때는 프록시가 주입되고, 메서드를 호출할 때마다 현재 요청의 실제 Rq로 연결된다.
@RequestScope
@Component
@RequiredArgsConstructor
public class Rq {
    private final HttpServletRequest req;
    private final HttpServletResponse resp;

    // 이번 요청의 로그인 회원. 필터가 setActor()로 채우고 컨트롤러가 getActor()로 읽는다.
    // Lombok @Getter/@Setter를 필드에만 붙여 이 필드의 getter/setter만 생성한다.
    @Getter
    @Setter
    private Member actor;

    /**
     * 요청 헤더 값을 읽는다. 헤더가 없거나 공백이면 기본값을 돌려준다.
     *
     * @param name         헤더 이름
     * @param defaultValue 값이 없을 때 반환할 기본값
     * @return 헤더 값 또는 기본값
     */
    public String getHeader(String name, String defaultValue) {
        return Optional
                .ofNullable(req.getHeader(name))
                .filter(headerValue -> !headerValue.isBlank())
                .orElse(defaultValue);
    }

    /**
     * 응답 헤더를 설정한다.
     * <p>
     * 값이 null이거나 비어 있으면 빈 문자열("")로 헤더 값을 덮어쓴다.
     * (setHeader는 같은 이름의 기존 값을 교체하므로, 앞서 넣은 값을 비우는 효과가 있다.)
     *
     * @param name  헤더 이름
     * @param value 헤더 값 (null 또는 공백이면 빈 문자열로 설정)
     */
    public void setHeader(String name, String value) {
        if (value == null) value = "";

        if (value.isBlank()) {
            resp.setHeader(name, "");
        } else {
            resp.setHeader(name, value);
        }
    }

    /**
     * 요청 쿠키 중 이름이 일치하는 쿠키의 값을 읽는다.
     *
     * @param name         쿠키 이름
     * @param defaultValue 쿠키가 없거나 값이 비었을 때 반환할 기본값
     * @return 쿠키 값 또는 기본값
     */
    public String getCookieValue(String name, String defaultValue) {
        // req.getCookies()는 쿠키가 하나도 없으면 빈 배열이 아니라 null을 반환하므로 Optional로 감싸 빈 배열로 바꾼다.
        return Arrays.stream(Optional.ofNullable(req.getCookies()).orElse(new Cookie[0]))
                .filter(cookie -> name.equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(value -> value != null && !value.isBlank())
                .findFirst()
                .orElse(defaultValue);
    }

    /**
     * 응답에 쿠키를 설정한다. 값이 비어 있으면 해당 쿠키를 삭제한다.
     *
     * @param name  쿠키 이름
     * @param value 쿠키 값 (null 또는 공백이면 삭제)
     */
    public void setCookie(String name, String value) {
        if (value == null) value = "";

        Cookie cookie = new Cookie(name, value);
        // Path "/": 사이트의 모든 경로 요청에 이 쿠키가 전송되게 한다.
        cookie.setPath("/");
        // HttpOnly: 자바스크립트(document.cookie)로 읽을 수 없게 해 XSS 공격으로 토큰이 탈취되는 것을 막는다.
        // 실무에서는 HTTPS 전용(Secure), SameSite 속성도 함께 설정하는 경우가 많다.
        cookie.setHttpOnly(true);

        // 값이 없다면 해당 쿠키변수를 삭제하라는 뜻
        if (value.isBlank()) {
            // MaxAge 0: 브라우저에게 이 쿠키를 즉시 만료(삭제)하라고 알린다.
            cookie.setMaxAge(0);
        }

        resp.addCookie(cookie);
    }

    /**
     * 쿠키를 삭제한다. (로그아웃 시 apiKey, accessToken 쿠키 제거에 사용)
     *
     * @param name 삭제할 쿠키 이름
     */
    public void deleteCookie(String name) {
        setCookie(name, null);
    }
}