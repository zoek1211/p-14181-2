package com.back.domain.home.home.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.SneakyThrows;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.InetAddress;

import static java.net.InetAddress.getLocalHost;
import static org.springframework.http.MediaType.TEXT_HTML_VALUE;

/**
 * 서버의 루트("/") 페이지와 간단한 테스트 페이지를 제공하는 컨트롤러.
 * <p>
 * API 서버라서 화면(뷰)은 없지만, 브라우저로 서버 주소에 접속했을 때 "서버가 살아 있는지", "어떤 서버(호스트)인지"를
 * 바로 확인하고 Swagger 문서로 이동할 수 있도록 간단한 HTML을 문자열로 반환한다.
 * (/api/로 시작하지 않으므로 CustomAuthenticationFilter의 인증 처리 대상이 아니고,
 * SecurityConfig에서도 마지막 규칙 anyRequest().permitAll()에 해당한다 → 누구나 접근 가능)
 */
@RestController
// Swagger 문서에서 이 컨트롤러를 "HomeController" 그룹으로 표시한다.
@Tag(name = "HomeController", description = "홈 컨트롤러")
public class HomeController {
    /**
     * 메인 페이지.
     * <p>
     * GET / — 권한: 누구나. 서버의 호스트 이름/IP와 Swagger UI 링크가 담긴 HTML을 반환한다.
     * 서버를 여러 대 띄우는 환경(로드밸런서 뒤)에서 "지금 어느 서버가 응답했는지" 확인할 때 유용하다.
     *
     * @return HTML 문자열
     */
    // getLocalHost()는 체크 예외(UnknownHostException)를 던진다. @SneakyThrows(Lombok)는 throws 선언이나
    // try-catch 없이 컴파일되게 해준다. 편리하지만 예외를 숨기는 효과가 있어 실무에서는 신중히 쓴다.
    @SneakyThrows
    // @GetMapping에 경로를 안 쓰면 클래스에 @RequestMapping도 없으므로 루트 경로("/")에 매핑된다.
    // produces = TEXT_HTML_VALUE: 응답 Content-Type을 text/html로 지정 → 브라우저가 문자열을 HTML로 렌더링한다.
    // (@RestController의 String 반환은 기본적으로 text/plain 등으로 나가서 태그가 그대로 보일 수 있다.)
    @GetMapping(produces = TEXT_HTML_VALUE)
    @Operation(summary = "메인 페이지")
    public String main() {
        InetAddress localHost = getLocalHost();

        // """ ... """ 는 텍스트 블록(Java 15+): 여러 줄 문자열을 이스케이프 없이 쓸 수 있다. %s 자리에 formatted() 값이 들어간다.
        return """
                <h1>API 서버</h1>
                <p>Host Name: %s</p>
                <p>Host Address: %s</p>
                <div>
                    <a href="/swagger-ui/index.html">API 문서로 이동</a>
                </div>
                """.formatted(localHost.getHostName(), localHost.getHostAddress());
    }

    /**
     * 브라우저에서 글 조회 API(fetch)를 직접 호출해보는 테스트 페이지.
     * <p>
     * GET /test/fetchPosts — 권한: 누구나. 반환된 HTML 안의 JavaScript가 실행되면서
     * /api/v1/posts(목록)와 /api/v1/posts/1(단건)을 호출하고 결과를 개발자 도구 콘솔에 출력한다.
     * 같은 서버(같은 출처, same-origin)에서 호출하므로 CORS 설정 없이도 동작한다.
     *
     * @return 테스트용 스크립트가 담긴 HTML 문자열
     */
    @GetMapping(value = "/test/fetchPosts", produces = TEXT_HTML_VALUE)
    @Operation(summary = "fetchPosts 테스트")
    public String testFetchPosts() {
        return """
                <script>
                console.clear();
                
                fetch("/api/v1/posts")
                  .then(response => response.json())
                  .then(data => {
                    console.log(data);
                    console.log(data[0].title);
                  });
                
                fetch("/api/v1/posts/1")
                  .then(response => response.json())
                  .then(data => {
                    console.log(data);
                  });
                </script>
                """;
    }
}