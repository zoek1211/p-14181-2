package com.back.global.globalExceptionHandler;

import com.back.global.exception.ServiceException;
import com.back.global.rsData.RsData;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Comparator;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * 전역 예외 처리기. 컨트롤러(및 그 아래 서비스)에서 발생한 예외를 한 곳에서 잡아
 * 일관된 RsData JSON 에러 응답과 알맞은 HTTP 상태코드로 바꿔 준다.
 * <p>
 * 이렇게 하면 컨트롤러마다 try-catch를 쓰지 않아도 되고, 에러 응답 형식도 통일된다. (실무 표준 패턴)
 * 단, 필터 단계에서 생긴 에러는 DispatcherServlet 바깥이라 여기서 잡히지 않는다.
 * 그래서 CustomAuthenticationFilter는 자기 ServiceException(401-2, 401-3)을 직접 JSON으로 쓰고,
 * 시큐리티 인가 실패(401-1 로그인 필요, 403-1 관리자 아님)는 SecurityConfig의 authenticationEntryPoint/accessDeniedHandler가 응답한다.
 */
// @RestControllerAdvice = @ControllerAdvice + @ResponseBody: 모든 컨트롤러에 적용되는 예외 처리기이며, 반환값을 JSON 본문으로 쓴다.
@RestControllerAdvice
// 현재 주입받는 final 필드가 없어서 @RequiredArgsConstructor는 실질적인 역할이 없다.
@RequiredArgsConstructor
public class GlobalExceptionHandler {
    /**
     * 데이터를 찾지 못했을 때(404). 주로 {@code findById(id).get()}처럼 빈 Optional에 get()을 호출하면 발생한다.
     *
     * @param ex 발생한 예외
     * @return 404 응답
     */
    // @ExceptionHandler(X.class): X 타입(및 하위 타입) 예외가 컨트롤러에서 던져지면 이 메서드가 호출된다.
    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<RsData<Void>> handle(NoSuchElementException ex) {
        return new ResponseEntity<>(
                new RsData<>(
                        "404-1",
                        "해당 데이터가 존재하지 않습니다."
                ),
                NOT_FOUND
        );
    }

    /**
     * 메서드 파라미터 검증 실패(400). 클래스에 @Validated가 붙은 컨트롤러에서
     * {@code @PathVariable @Positive int id} 같은 파라미터 단위 검증이 실패하면 발생한다.
     * 메시지는 "필드명-검증코드-메시지" 형식으로, 여러 개면 정렬 후 줄바꿈으로 이어 붙인다.
     *
     * @param ex 발생한 예외
     * @return 400 응답
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<RsData<Void>> handle(ConstraintViolationException ex) {
        String message = ex.getConstraintViolations()
                .stream()
                .map(violation -> {
                    // propertyPath는 "메서드명.파라미터명" 형태라서 첫 번째 '.' 뒤(파라미터명)만 꺼낸다.
                    String field = violation.getPropertyPath().toString().split("\\.", 2)[1];
                    // messageTemplate은 "{jakarta.validation.constraints.NotBlank.message}" 형태라서 '.'으로 자르면 끝에서 두 번째가 "NotBlank" 같은 검증 코드다.
                    String[] messageTemplateBits = violation.getMessageTemplate()
                            .split("\\.");
                    String code = messageTemplateBits[messageTemplateBits.length - 2];
                    String _message = violation.getMessage();

                    // 아래 MethodArgumentNotValidException 처리와 같은 "필드-코드-메시지" 형식으로 맞춰 클라이언트·테스트가 일관되게 다룰 수 있게 한다.
                    return "%s-%s-%s".formatted(field, code, _message);
                })
                // 여러 검증 오류의 순서는 매번 달라질 수 있으므로 정렬해서 응답(과 테스트 결과)을 항상 같게 만든다.
                .sorted(Comparator.comparing(String::toString))
                .collect(Collectors.joining("\n"));

        return new ResponseEntity<>(
                new RsData<>(
                        "400-1",
                        message
                ),
                BAD_REQUEST
        );
    }

    /**
     * 요청 본문(DTO) 검증 실패(400). {@code @Valid @RequestBody} DTO의 @NotBlank, @Size 등 검증이 실패하면 발생한다.
     *
     * @param ex 발생한 예외 (BindingResult에 필드별 오류가 담겨 있음)
     * @return 400 응답, msg는 "필드명-검증코드-메시지"를 정렬해 줄바꿈으로 연결한 문자열
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<RsData<Void>> handle(MethodArgumentNotValidException ex) {
        String msg = ex.getBindingResult()
                .getAllErrors()
                .stream()
                // 필드 단위 오류(FieldError)만 골라낸다. (클래스 단위 오류 ObjectError는 제외)
                .filter(error -> error instanceof FieldError)
                .map(error -> (FieldError) error)
                .map(error -> error.getField() + "-" + error.getCode() + "-" + error.getDefaultMessage())
                .sorted()
                .collect(Collectors.joining("\n"));

        return new ResponseEntity<>(
                new RsData<>(
                        "400-1",
                        msg
                ),
                BAD_REQUEST
        );
    }

    /**
     * 요청 본문을 읽을 수 없을 때(400). JSON 문법 오류, 타입 불일치, 본문 누락 등에서 발생한다.
     *
     * @param ex 발생한 예외
     * @return 400 응답
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<RsData<Void>> handle(HttpMessageNotReadableException ex) {
        return new ResponseEntity<>(
                new RsData<>(
                        "400-1",
                        "요청 본문이 올바르지 않습니다."
                ),
                BAD_REQUEST
        );
    }

    /**
     * 필수 요청 헤더가 없을 때(400). {@code @RequestHeader}로 받는 필수 헤더가 빠지면 발생한다.
     *
     * @param ex 발생한 예외
     * @return 400 응답, msg는 "헤더명-NotBlank-메시지" 형식
     */
    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<RsData<Void>> handle(MissingRequestHeaderException ex) {
        return new ResponseEntity<>(
                new RsData<>(
                        "400-1",
                        "%s-%s-%s".formatted(
                                ex.getHeaderName(),
                                "NotBlank",
                                ex.getLocalizedMessage()
                        )
                ),
                BAD_REQUEST
        );
    }

    /**
     * 비즈니스 예외(ServiceException) 처리. 예외에 담긴 resultCode의 앞자리 숫자를 HTTP 상태코드로 쓴다.
     * <p>
     * ResponseEntity 대신 HttpServletResponse를 파라미터로 받아 상태코드를 직접 설정한다.
     * (ResponseAspect는 컨트롤러 매핑 메서드에만 적용되므로 예외 처리기에서는 여기서 직접 설정해야 한다)
     *
     * @param ex       발생한 ServiceException
     * @param response 현재 응답 객체 (@ExceptionHandler 메서드는 이렇게 파라미터로 받을 수 있다)
     * @return 예외 정보를 담은 RsData
     */
    @ExceptionHandler(ServiceException.class)
    public RsData<Void> handle(ServiceException ex, HttpServletResponse response) {
        RsData<Void> rsData = ex.getRsData();

        response.setStatus(rsData.statusCode());

        return rsData;
    }
}