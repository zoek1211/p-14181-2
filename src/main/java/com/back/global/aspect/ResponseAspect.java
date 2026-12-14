package com.back.global.aspect;

import com.back.global.rsData.RsData;
import jakarta.servlet.http.HttpServletResponse;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

/**
 * 컨트롤러 응답의 HTTP 상태코드를 자동으로 맞춰 주는 AOP(관점 지향 프로그래밍) 클래스.
 * <p>
 * 컨트롤러가 {@link RsData}를 반환하면, resultCode 앞자리 숫자(예: "201-1" → 201)로 만든
 * {@code statusCode}를 실제 HTTP 응답 상태코드로 설정한다.
 * 덕분에 컨트롤러는 ResponseEntity로 감쌀 필요 없이 RsData만 반환하면 된다.
 * <p>
 * 요청 흐름: 필터 → DispatcherServlet → (이 Aspect가 감싼) 컨트롤러 메서드 → 응답 상태코드 설정 → JSON 변환
 */
@Aspect
// @Aspect만으로는 빈이 되지 않는다. @Component로 빈 등록까지 해야 스프링 AOP가 이 Aspect를 적용한다.
@Component
public class ResponseAspect {
    // 싱글톤 빈인데 요청마다 다른 HttpServletResponse가 필요하다.
    // 스프링은 여기에 "현재 요청 스레드의 실제 response로 위임하는 프록시"를 주입하므로 동시 요청에서도 안전하다.
    private final HttpServletResponse response;

    /**
     * 생성자 주입.
     *
     * @param response 현재 요청의 응답 객체(프록시)
     */
    public ResponseAspect(HttpServletResponse response) {
        this.response = response;
    }

    // @Around: 대상 메서드 실행 "전후"를 통째로 감싸는 advice. 아래 문자열은 어떤 메서드에 적용할지 정하는 포인트컷 표현식이다.
    // - execution(public RsData *(..)): 반환 타입이 RsData인 public 메서드
    // - within(@Controller *) || within(@RestController *): 해당 어노테이션이 붙은 클래스 안의 메서드
    //   (@RestController는 @Controller를 메타 어노테이션으로 갖지만, within(@X *)은 클래스에 "직접" 붙은 어노테이션만 보므로 둘 다 적어 준다)
    // - @annotation(...Mapping): 요청 매핑 어노테이션이 붙은 메서드 (즉, 실제 API 핸들러)
    // 참고: @PatchMapping은 목록에 없어서 PATCH 핸들러에는 적용되지 않는다.
    @Around("""
                execution(public com.back.global.rsData.RsData *(..)) &&
                (
                    within(@org.springframework.stereotype.Controller *) ||
                    within(@org.springframework.web.bind.annotation.RestController *)
                ) &&
                (
                    @annotation(org.springframework.web.bind.annotation.GetMapping) ||
                    @annotation(org.springframework.web.bind.annotation.PostMapping) ||
                    @annotation(org.springframework.web.bind.annotation.PutMapping) ||
                    @annotation(org.springframework.web.bind.annotation.DeleteMapping) ||
                    @annotation(org.springframework.web.bind.annotation.RequestMapping)
                )
            """)
    /**
     * 컨트롤러 메서드를 실행한 뒤, 반환된 RsData의 statusCode를 HTTP 응답 상태코드로 설정한다.
     *
     * @param joinPoint 실제 호출될 컨트롤러 메서드 정보 (proceed()로 실행)
     * @return 컨트롤러가 반환한 값 그대로 (Jackson이 JSON으로 변환)
     * @throws Throwable 컨트롤러에서 발생한 예외는 그대로 다시 던져 GlobalExceptionHandler가 처리하게 한다
     */
    public Object handleResponse(ProceedingJoinPoint joinPoint) throws Throwable {
        // proceed(): 여기서 진짜 컨트롤러 메서드가 실행된다. 호출하지 않으면 컨트롤러가 아예 실행되지 않는다.
        Object proceed = joinPoint.proceed();

        // 포인트컷에서 반환 타입을 RsData로 제한했으므로 형변환이 안전하다.
        RsData<?> rsData = (RsData<?>) proceed;
        response.setStatus(rsData.statusCode());

        return proceed;
    }
}