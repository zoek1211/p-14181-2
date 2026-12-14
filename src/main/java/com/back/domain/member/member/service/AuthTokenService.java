package com.back.domain.member.member.service;

import com.back.domain.member.member.entity.Member;
import com.back.standard.util.Ut;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * accessToken(JWT)의 발급과 해석을 담당하는 서비스.
 * <p>
 * 이 프로젝트의 인증은 두 가지 키를 함께 쓴다.
 * <ul>
 *   <li>apiKey : DB에 저장된 장기 키. 검증하려면 DB 조회가 필요하지만, 서버가 언제든 폐기/교체할 수 있다.</li>
 *   <li>accessToken(JWT) : 서버 비밀키로 서명된 단기 토큰(기본 20분). 서명만 확인하면 되므로 DB 조회 없이 빠르게 인증할 수 있다.</li>
 * </ul>
 * 평소엔 accessToken으로 빠르게 인증하고, accessToken이 만료/위조되면 apiKey로 DB에서 회원을 찾아
 * 새 accessToken을 재발급한다(CustomAuthenticationFilter). 실무의 "access token + refresh token" 구조와
 * 같은 아이디어이며, 여기서는 apiKey가 refresh token 역할을 한다.
 * <p>
 * 실제 JWT 생성/파싱 로직은 {@code Ut.jwt}에 있고, 이 클래스는 "회원 정보 ↔ JWT payload" 변환을 책임진다.
 * 메서드들이 package-private(접근제어자 없음)인 이유: 외부(컨트롤러 등)에서는 MemberService를 통해서만 쓰게 하고,
 * 같은 패키지인 MemberService와 테스트(AuthTokenServiceTest)에서만 직접 호출하도록 범위를 좁힌 것이다.
 */
@Service
public class AuthTokenService {
    // application.yaml의 custom.accessToken.expirationSeconds 값을 주입받는다.
    // yaml 값은 "#{60*20}" 형태의 SpEL 식이라 주입 시점에 계산되어 1200초(20분)가 된다.
    @Value("${custom.accessToken.expirationSeconds}")
    private int expireSeconds;

    // JWT 서명(HMAC-SHA)에 쓸 비밀키. HS256 이상은 최소 256bit(32바이트) 이상의 키가 필요해서 yaml에 긴 문자열이 들어 있다.
    // 실무에서는 비밀키를 코드/설정 파일에 커밋하지 않고 환경변수나 Secret Manager로 주입한다.
    @Value("${custom.jwt.secretKey}")
    private String secret;

    /**
     * 회원 정보로 accessToken(JWT)을 발급한다.
     * <p>
     * payload에는 id, username, name만 넣는다. 이 세 값만 있으면 DB 조회 없이 "누가 요청했는지"와
     * 관리자 여부(Member.isAdmin은 username으로 판단)를 알 수 있기 때문이다.
     * JWT payload는 암호화가 아니라 Base64 인코딩일 뿐이라 누구나 디코딩해서 읽을 수 있다.
     * 그러므로 password, apiKey 같은 민감 정보는 절대 넣으면 안 된다.
     *
     * @param member 토큰을 발급받을 회원
     * @return 서명된 JWT 문자열
     */
    String genAccessToken(Member member) {
        long id = member.getId();
        String username = member.getUsername();
        String name = member.getName();

        return Ut.jwt.toString(
                secret,
                expireSeconds,
                Map.of("id", id, "username", username, "name", name)
        );
    }

    /**
     * accessToken을 검증하고 payload(회원 정보)를 꺼낸다.
     * <p>
     * Ut.jwt.payload는 서명 검증 실패, 만료, 형식 오류 등 어떤 이유로든 파싱에 실패하면 null을 반환한다.
     * 호출하는 쪽(인증 필터)은 null이면 "accessToken이 유효하지 않다"고 보고 apiKey로 재인증한다.
     *
     * @param accessToken 클라이언트가 보낸 JWT
     * @return id, username, name을 담은 Map. 토큰이 유효하지 않으면 null
     */
    Map<String, Object> payload(String accessToken) {
        Map<String, Object> parsedPayload = Ut.jwt.payload(secret, accessToken);

        if (parsedPayload == null) return null;

        // JSON에는 숫자 타입 구분이 없어서, 발급할 때 long으로 넣었어도 파싱하면 크기가 작은 값은 Integer로 돌아온다.
        // 그래서 (int)로 캐스팅한다. (값이 int 범위를 넘으면 Long이 되어 ClassCastException이 날 수 있다)
        int id = (int) parsedPayload.get("id");
        String username = (String) parsedPayload.get("username");
        String name = (String) parsedPayload.get("name");

        // iat(발급시각), exp(만료시각) 같은 JWT 표준 클레임은 버리고 필요한 세 값만 담아 반환한다.
        // Map.of는 불변 Map이라 호출한 쪽에서 실수로 수정할 수 없다.
        return Map.of("id", id, "username", username, "name", name);
    }
}