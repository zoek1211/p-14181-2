package com.back.global.exception;

import com.back.global.rsData.RsData;

/**
 * 비즈니스 규칙 위반을 알리는 커스텀 예외. (예: "401-3 API 키가 유효하지 않습니다.", "403-1 1번 글 수정 권한이 없습니다.")
 * <p>
 * 서비스/컨트롤러/엔티티/필터 어디서든 {@code throw new ServiceException("코드", "메시지")}로 던지면
 * GlobalExceptionHandler(또는 필터 안에서는 CustomAuthenticationFilter)가 잡아서 RsData JSON 응답으로 바꿔 준다.
 * <p>
 * 참고: "로그인 필요(401-1)"와 "관리자 권한 없음(403-1)"은 이 예외가 아니라
 * SecurityConfig의 authenticationEntryPoint / accessDeniedHandler가 직접 응답한다.
 * 이 예외로 나가는 403은 글/댓글 작성자 확인 같은 소유권 검사 실패다.
 * <p>
 * RuntimeException(unchecked)을 상속한 이유: 메서드마다 throws 선언을 강제하지 않고,
 * @Transactional은 기본적으로 unchecked 예외가 나야 롤백하기 때문이다.
 */
public class ServiceException extends RuntimeException {
    private final String resultCode;
    private final String msg;

    /**
     * @param resultCode "상태코드-세부번호" 형식의 결과 코드 (예: "404-1"). 앞자리가 HTTP 상태코드가 된다.
     * @param msg        사용자에게 보여 줄 메시지
     */
    public ServiceException(String resultCode, String msg) {
        // 부모(RuntimeException) 메시지에도 넣어 두면 로그·스택트레이스에서 어떤 예외였는지 바로 보인다.
        super(resultCode + " : " + msg);
        this.resultCode = resultCode;
        this.msg = msg;
    }

    /**
     * 이 예외를 클라이언트 응답용 RsData로 변환한다. (data는 없으므로 null)
     *
     * @return resultCode와 msg를 담은 RsData
     */
    public RsData<Void> getRsData() {
        return new RsData<>(resultCode, msg, null);
    }
}