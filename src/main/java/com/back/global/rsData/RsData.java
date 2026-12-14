package com.back.global.rsData;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * 모든 API 응답의 공통 포맷(Response Data). JSON으로는 {@code {"resultCode": "200-1", "msg": "...", "data": {...}}} 형태가 된다.
 * <p>
 * 응답 모양을 통일하면 프론트엔드가 항상 같은 방식으로 성공/실패를 처리할 수 있다. (실무에서도 흔한 패턴)
 * <p>
 * record(자바 16+): 불변 데이터 객체. 필드·생성자·getter·equals/hashCode/toString을 자동 생성한다.
 * getter 이름은 getXxx()가 아니라 {@code resultCode()}, {@code msg()}처럼 필드명 그대로다.
 *
 * @param <T> 응답 본문 데이터 타입 (없으면 Void)
 */
public record RsData<T>(
        String resultCode,
        // @JsonIgnore: JSON 응답 본문에는 포함하지 않는다. ResponseAspect 등이 HTTP 상태코드로 쓰기 위한 내부용 값이다.
        @JsonIgnore int statusCode,
        String msg,
        T data
) {
    /**
     * 데이터 없이 코드와 메시지만 있는 응답을 만든다. (예: 삭제 성공, 에러 응답)
     *
     * @param resultCode 결과 코드 (예: "200-1")
     * @param msg        메시지
     */
    public RsData(String resultCode, String msg) {
        this(resultCode, msg, null);
    }

    /**
     * resultCode에서 HTTP 상태코드를 뽑아내 statusCode를 자동으로 채우는 생성자.
     * 예: "201-1" → statusCode 201. 그래서 호출하는 쪽은 상태코드를 따로 넘길 필요가 없다.
     *
     * @param resultCode 결과 코드
     * @param msg        메시지
     * @param data       응답 데이터
     */
    public RsData(String resultCode, String msg, T data) {
        // split("-", 2): 최대 2조각으로만 나눈다. [0]이 "201" 같은 상태코드 부분.
        // record의 추가 생성자는 반드시 this(...)로 정식(canonical) 생성자를 호출해야 한다.
        this(resultCode, Integer.parseInt(resultCode.split("-", 2)[0]), msg, data);
    }
}