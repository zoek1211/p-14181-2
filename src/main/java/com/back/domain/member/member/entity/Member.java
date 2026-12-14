package com.back.domain.member.member.entity;

import com.back.global.jpa.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * 회원 엔티티. DB의 member 테이블과 매핑된다.
 * <p>
 * id, createDate, modifyDate는 부모 클래스 {@link BaseEntity}에서 상속받는다(모든 엔티티 공통 컬럼).
 * <p>
 * 인증 관련 필드 정리:
 * <ul>
 *   <li>username / password : 로그인할 때 사용. password는 BCrypt로 암호화된 값이 저장된다(MemberService.join).</li>
 *   <li>apiKey : 로그인 성공 시 클라이언트에게 주는 "장기 인증 키". DB에 저장되므로 서버가 언제든 검증/폐기할 수 있다.</li>
 *   <li>accessToken(JWT)은 엔티티에 저장하지 않는다. 서명만 검증하면 되므로 DB에 둘 필요가 없다(AuthTokenService 참고).</li>
 * </ul>
 * <p>
 * Lombok 정리:
 * <ul>
 *   <li>{@code @Getter} : 모든 필드의 getter 생성. setter는 만들지 않아 아무 데서나 값을 바꾸지 못하게 한다(엔티티 무결성 보호).</li>
 *   <li>{@code @NoArgsConstructor} : JPA 스펙상 엔티티에는 기본 생성자가 반드시 있어야 한다.
 *       JPA(Hibernate)가 DB 조회 결과로 객체를 만들 때 기본 생성자 + 리플렉션을 사용하기 때문이다.</li>
 * </ul>
 */
@Entity
@Getter
@NoArgsConstructor
public class Member extends BaseEntity {
    // unique = true : 같은 아이디로 두 번 가입하지 못하도록 DB 레벨에서도 유니크 제약을 건다.
    // (서비스에서 중복 체크를 하더라도, 동시에 두 요청이 들어오는 경우를 막는 최후의 방어선은 DB 제약이다)
    @Column(unique = true)
    private String username;
    private String password;
    private String nickname;
    // apiKey로 회원을 찾아 인증하므로(findByApiKey) 반드시 회원마다 달라야 한다 → unique 제약
    @Column(unique = true)
    private String apiKey;

    /**
     * JWT(accessToken)의 payload만으로 "가벼운" 회원 객체를 만들 때 쓰는 생성자.
     * <p>
     * CustomAuthenticationFilter에서 accessToken이 유효하면 DB를 조회하지 않고
     * 토큰 안의 id, username, name으로 이 객체를 만든다. 매 요청마다 DB를 치지 않기 위한 최적화이다.
     * <p>
     * 주의: 이렇게 만든 객체는 JPA가 관리하는(영속 상태) 엔티티가 아니고, password/apiKey/날짜 등은 비어 있다.
     * 그래서 상세 정보가 필요한 곳(예: /me)에서는 id로 DB에서 다시 조회한다.
     *
     * @param id       회원 id (JWT payload의 id)
     * @param username 아이디 (JWT payload의 username)
     * @param name     닉네임 (JWT payload의 name)
     */
    public Member(int id, String username, String name) {
        // id의 setter는 BaseEntity에서 protected로 막혀 있어서 자식 클래스인 여기서만 호출 가능하다
        setId(id);
        this.username = username;
        setName(name);
    }

    /**
     * 회원가입 시 새 회원을 만드는 생성자. MemberService.join에서 사용한다.
     *
     * @param username 아이디
     * @param password 암호화(BCrypt)된 비밀번호. 평문을 넘기면 안 된다.
     * @param nickname 닉네임
     */
    public Member(String username, String password, String nickname) {
        this.username = username;
        this.password = password;
        this.nickname = nickname;
        // 가입 시점에 추측 불가능한 랜덤 값(UUID v4)으로 apiKey를 발급한다.
        // 순번(1, 2, 3...)처럼 예측 가능한 값을 쓰면 남의 키를 쉽게 추측할 수 있기 때문이다.
        this.apiKey = UUID.randomUUID().toString();
    }

    /**
     * 화면/응답에 표시할 이름을 반환한다. 현재는 nickname을 그대로 돌려준다.
     * <p>
     * 필드명(nickname)과 외부 노출 이름(name)을 분리해 두면, 나중에 "이름" 규칙이 바뀌어도
     * (예: 닉네임이 없으면 username 표시) 이 메서드만 고치면 된다.
     * Lombok @Getter가 만드는 getNickname()과는 별개로 직접 정의한 메서드이다.
     *
     * @return 표시용 이름(닉네임)
     */
    public String getName() {
        return nickname;
    }

    /**
     * 표시용 이름(닉네임)을 변경한다.
     *
     * @param name 새 이름
     */
    public void setName(String name) {
        this.nickname = name;
    }

    /**
     * apiKey를 교체한다.
     * <p>
     * 현재는 BaseInitData에서 개발/테스트 편의를 위해 apiKey를 username과 같은 값(예: "user1")으로 바꿀 때 사용한다.
     * 실무에서는 키가 유출되었을 때 새 키로 재발급(rotate)하는 용도로 쓰인다.
     * setter 대신 의도가 드러나는 이름(modifyXxx)을 쓰는 것이 엔티티 설계의 관례이다.
     * JPA 영속 상태의 엔티티라면 트랜잭션 커밋 시 변경 감지(dirty checking)로 UPDATE 쿼리가 자동 실행된다.
     *
     * @param apiKey 새 apiKey
     */
    public void modifyApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    /**
     * 관리자 여부를 판단한다.
     * <p>
     * CustomAuthenticationFilter가 이 값이 true인 회원에게 "ROLE_ADMIN" 권한을 부여하고,
     * SecurityConfig의 {@code hasRole("ADMIN")} 규칙이 그 권한으로 관리자 API(/api/v1/adm/...) 접근을 허용한다.
     * (예전에는 관리자 컨트롤러가 이 메서드를 직접 호출해 검사했다.)
     * <p>
     * 지금은 학습용으로 단순하게 username이 "system" 또는 "admin"이면 관리자로 본다.
     * 실무에서는 보통 role/authority 컬럼을 DB에 두고, 그 값으로 권한 목록을 만든다.
     * <p>
     * username만으로 판단하므로, JWT payload로 만든 가벼운 Member 객체에서도 DB 조회 없이 동작한다.
     *
     * @return 관리자이면 true
     */
    public boolean isAdmin() {
        // "system".equals(username) 처럼 상수를 앞에 두면 username이 null이어도 NPE가 나지 않는다
        if ("system".equals(username)) return true;
        if ("admin".equals(username)) return true;

        return false;
    }
}