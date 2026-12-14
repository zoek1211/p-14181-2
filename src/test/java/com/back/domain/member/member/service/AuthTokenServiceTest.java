package com.back.domain.member.member.service;

import com.back.domain.member.member.entity.Member;
import com.back.standard.util.Ut;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JWT(accessToken) 발급/해석 기능을 단계별로 검증하는 테스트.
 * <p>
 * 학습 순서대로 구성되어 있다.
 * <ol>
 *   <li>t1 : AuthTokenService 빈이 존재하는지</li>
 *   <li>t2 : jjwt 라이브러리를 직접 써서 JWT 생성/파싱 (원리 이해)</li>
 *   <li>t3 : 그 로직을 감싼 유틸 Ut.jwt로 생성/검증/파싱</li>
 *   <li>t4 : 실제 서비스 메서드 AuthTokenService.genAccessToken / payload 로 회원 정보 왕복</li>
 * </ol>
 * 이 테스트 클래스가 AuthTokenService와 같은 패키지(com.back.domain.member.member.service)에 있기 때문에
 * package-private 메서드(genAccessToken, payload)를 직접 호출할 수 있다.
 */
// 전체 스프링 컨텍스트를 띄워서 AuthTokenService 빈과 yaml 설정값(@Value)을 실제와 똑같이 사용한다
@SpringBootTest
// test 프로필(메모리 H2 DB) 사용
@ActiveProfiles("test")
// 테스트마다 트랜잭션을 열고 끝나면 롤백한다. 지금 테스트들은 DB를 수정하지 않지만,
// 나중에 DB를 바꾸는 테스트가 추가되어도 다른 테스트에 영향이 없도록 안전장치로 붙여 둔 것이다.
// 참고: @SpringBootTest + 같은 @ActiveProfiles 조합이면 스프링이 테스트 컨텍스트를 캐시해 여러 테스트 클래스에서 재사용한다
@Transactional
public class AuthTokenServiceTest {
    @Autowired
    private MemberService memberService;

    @Autowired
    private AuthTokenService authTokenService;

    // 테스트에서도 운영 코드(AuthTokenService)와 같은 설정값을 주입받아 사용한다
    @Value("${custom.accessToken.expirationSeconds}")
    private int expireSeconds;

    @Value("${custom.jwt.secretKey}")
    private String secret;

    /**
     * AuthTokenService가 스프링 빈으로 정상 등록되어 주입되는지 확인하는 가장 기본적인 테스트.
     * (@Service 누락 같은 설정 실수를 잡아낸다)
     */
    @Test
    @DisplayName("authTokenService 서비스가 존재한다.")
    void t1() {
        assertThat(authTokenService).isNotNull();
    }

    /**
     * jjwt 라이브러리 API를 직접 사용해서 JWT를 만들고, 같은 비밀키로 검증/파싱해 payload를 되찾는 과정을 검증한다.
     * <p>
     * JWT 구조: header.payload.signature (각각 Base64URL 인코딩, 점으로 구분).
     * signature는 비밀키로 header+payload를 HMAC 서명한 값이라, 비밀키를 모르는 사람은 payload를 바꾼 뒤 올바른 서명을 만들 수 없다(위조 방지).
     */
    @Test
    @DisplayName("jjwt 최신 방식으로 JWT 생성, {name=\"Paul\", age=23}, 그리고 payload 추출")
    void t2() {
        // 토큰 만료기간: 1년
        // (참고: 위 주석과 달리 실제 값은 yaml의 expirationSeconds = 60*20 = 1200초, 즉 20분이다)
        long expireMillis = 1000L * expireSeconds;

        // 문자열 비밀키를 바이트로 바꿔 HMAC-SHA용 SecretKey 객체를 만든다.
        // 키 길이에 따라 HS256/384/512가 자동 선택되며, 256bit(32바이트)보다 짧으면 WeakKeyException이 난다
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        SecretKey secretKey = Keys.hmacShaKeyFor(keyBytes);

        // 발행 시간과 만료 시간 설정
        Date issuedAt = new Date();
        Date expiration = new Date(issuedAt.getTime() + expireMillis);

        Map<String, Object> payload = Map.of(
                "name", "Paul",
                "age", 23
        );

        String jwt = Jwts.builder()
                .claims(payload) // 내용
                .issuedAt(issuedAt) // 생성날짜
                .expiration(expiration) // 만료날짜
                .signWith(secretKey) // 키 서명
                .compact();

        assertThat(jwt).isNotBlank();

        // 키가 유효한지 테스트
        // verifyWith(secretKey) : 이 키로 서명을 검증. 서명이 틀리거나 만료되었으면 parseSignedClaims에서 예외가 발생한다
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(jwt)
                .getPayload();

        // Claims는 Map을 구현하므로 일반 Map으로 복사해서 비교한다
        Map<String, Object> parsedPayload = new LinkedHashMap<>(claims);

        // parsedPayload에는 iat, exp 같은 표준 클레임이 추가로 들어 있으므로 isEqualTo가 아니라
        // "넣었던 값들이 모두 포함되어 있는지(containsAllEntriesOf)"로 검증한다
        assertThat(parsedPayload)
                .containsAllEntriesOf(payload);
    }

    /**
     * t2의 JWT 생성/파싱 로직을 유틸 클래스 Ut.jwt로 옮긴 뒤에도 똑같이 동작하는지 검증한다.
     * <p>
     * 생성(toString) → 유효성 검사(isValid) → payload 추출(payload)의 흐름을 확인한다.
     * 이렇게 반복되는 로직을 유틸로 분리하고 테스트로 동작을 고정해 두면, 이후 리팩터링해도 안심할 수 있다.
     */
    @Test
    @DisplayName("Ut.jwt.toString 를 통해서 JWT 생성, {name=\"Paul\", age=23}, 그리고 jwt 유효성 체크, 그리고 payload 추출")
    void t3() {
        Map<String, Object> payload = Map.of("name", "Paul", "age", 23);

        String jwt = Ut.jwt.toString(
                secret,
                expireSeconds,
                payload
        );

        assertThat(jwt).isNotBlank();

        assertThat(
                Ut.jwt.isValid(secret, jwt)
        )
                .isTrue();

        Map<String, Object> parsedPayload = Ut.jwt.payload(secret, jwt);

        assertThat(parsedPayload).containsAllEntriesOf(payload);
    }

    /**
     * 실제 인증에서 쓰는 AuthTokenService로 회원(user1)의 accessToken을 발급하고,
     * 다시 해석했을 때 id, username, name이 원래 회원 정보와 일치하는지(왕복 검증) 확인한다.
     * <p>
     * 특히 id는 발급 시 long으로 넣고 해석 시 int로 꺼내므로, 타입 변환이 올바른지도 함께 검증된다
     * (Map 비교는 equals를 쓰므로 Long 1과 Integer 1은 다른 값으로 취급된다).
     */
    @Test
    @DisplayName("authTokenService.genAccessToken(member); authTokenService.payload(accessToken);")
    void t4() {
        Member memberUser1 = memberService.findByUsername("user1").get();

        String accessToken = authTokenService.genAccessToken(memberUser1);

        assertThat(accessToken).isNotBlank();

        // 발급된 토큰을 출력해 두면 jwt.io 같은 사이트에 붙여 넣어 payload 내용을 눈으로 확인해 볼 수 있다(학습용)
        System.out.println("accessToken = " + accessToken);

        Map<String, Object> parsedPayload = authTokenService.payload(accessToken);

        assertThat(parsedPayload)
                .containsAllEntriesOf(
                        Map.of(
                                "id", memberUser1.getId(),
                                "username", memberUser1.getUsername(),
                                "name", memberUser1.getName()
                        )
                );
    }
}