package com.back.standard.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ClaimsBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.security.Key;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 프로젝트 전반에서 쓰는 정적 유틸리티 모음(Ut = Util).
 * 기능별로 중첩 클래스로 나눠 {@code Ut.jwt.toString(...)}처럼 네임스페이스처럼 호출한다.
 */
public class Ut {
    /**
     * JWT(JSON Web Token) 생성·검증·파싱 유틸. (jjwt 라이브러리 사용)
     * <p>
     * JWT는 "header.payload.signature" 구조의 문자열이다. payload는 누구나 디코딩해서 볼 수 있으므로
     * 비밀번호 같은 민감 정보는 넣으면 안 되고, signature(서명) 덕분에 위조 여부만 검증할 수 있다.
     * 클래스 이름을 소문자(jwt)로 지은 것은 일반 관례와 다르지만, 호출부를 Ut.jwt.xxx() 형태로 읽기 좋게 하려는 의도다.
     */
    public static class jwt {
        /**
         * payload(body)를 담아 서명된 JWT 문자열을 만든다.
         * (이름이 toString이지만 Object.toString()을 재정의한 것이 아니라 파라미터가 다른 별개의 static 메서드다)
         *
         * @param secret        서명용 비밀키 문자열. HMAC-SHA 키는 최소 256비트(32바이트) 이상이어야 한다.
         * @param expireSeconds 만료까지 남은 시간(초)
         * @param body          토큰에 담을 정보 (예: id, username, name)
         * @return "header.payload.signature" 형식의 JWT 문자열
         */
        public static String toString(String secret, int expireSeconds, Map<String, Object> body) {
            // claims: JWT payload에 들어갈 key-value 정보
            ClaimsBuilder claimsBuilder = Jwts.claims();

            for (Map.Entry<String, Object> entry : body.entrySet()) {
                claimsBuilder.add(entry.getKey(), entry.getValue());
            }

            Claims claims = claimsBuilder.build();

            Date issuedAt = new Date();
            // 1000L(long): 밀리초 계산 시 int 범위를 넘어 오버플로되는 것을 막는다.
            Date expiration = new Date(issuedAt.getTime() + 1000L * expireSeconds);

            // 문자열 비밀키로 HMAC 서명 키를 만든다. 키가 256비트보다 짧으면 WeakKeyException이 발생한다.
            Key secretKey = Keys.hmacShaKeyFor(secret.getBytes());

            String jwt = Jwts.builder()
                    .claims(claims)
                    .issuedAt(issuedAt)
                    .expiration(expiration)
                    // 키 길이에 맞는 알고리즘(HS256/384/512)으로 서명한다.
                    .signWith(secretKey)
                    // compact(): 최종 "header.payload.signature" 문자열로 직렬화
                    .compact();

            return jwt;
        }

        /**
         * JWT가 유효한지(서명이 맞고 만료되지 않았는지) 검사한다.
         *
         * @param secret 서명 검증용 비밀키 (생성 때와 같아야 함)
         * @param jwtStr 검사할 JWT 문자열
         * @return 유효하면 true, 만료·위조·형식 오류면 false
         */
        public static boolean isValid(String secret, String jwtStr) {
            SecretKey secretKey = Keys.hmacShaKeyFor(secret.getBytes());

            try {
                // parseSignedClaims(): 서명 검증 + 만료 확인을 하고, 문제가 있으면 예외(ExpiredJwtException, SignatureException 등)를 던진다.
                Jwts.parser()
                        .verifyWith(secretKey)
                        .build()
                        .parseSignedClaims(jwtStr);
            } catch (Exception e) {
                return false;
            }

            return true;
        }

        /**
         * JWT를 검증하고 payload를 Map으로 꺼낸다.
         * <p>
         * 참고: 생성 시 long으로 넣은 숫자도 파싱 후에는 값이 작으면 Integer로 돌아온다.
         * 그래서 CustomAuthenticationFilter에서 {@code (int) payload.get("id")} 형변환이 가능하다.
         *
         * @param secret 서명 검증용 비밀키
         * @param jwtStr 파싱할 JWT 문자열
         * @return payload Map (만료·위조 등으로 무효하면 null)
         */
        public static Map<String, Object> payload(String secret, String jwtStr) {
            SecretKey secretKey = Keys.hmacShaKeyFor(secret.getBytes());

            try {
                // Claims를 일반 LinkedHashMap으로 복사해 jjwt 타입에 의존하지 않는 Map으로 돌려준다(입력 순서 유지).
                return new LinkedHashMap<>(
                        Jwts.parser()
                                .verifyWith(secretKey)
                                .build()
                                .parseSignedClaims(jwtStr)
                                .getPayload()
                );
                // 실패 이유(만료/위조/형식 오류)를 구분하지 않고 null로 통일한다. 호출부는 null이면 "무효한 토큰"으로 처리한다.
            } catch (Exception e) {
                return null;
            }
        }
    }
}