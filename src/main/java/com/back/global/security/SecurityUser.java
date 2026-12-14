package com.back.global.security;

import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.Collection;

/**
 * 스프링 시큐리티의 SecurityContext에 담을 "로그인한 사용자" 객체.
 * <p>
 * 스프링 시큐리티는 사용자 정보를 UserDetails 인터페이스 형태로 다룬다.
 * 직접 구현하는 대신 시큐리티가 제공하는 기본 구현체 User를 상속해 username/password/authorities 처리를 그대로 물려받고,
 * 우리 서비스에 필요한 정보(회원 id, 이름)만 필드로 추가했다.
 * <p>
 * JPA 엔티티(Member)를 SecurityContext에 직접 넣지 않고 별도 클래스를 두는 이유:
 * 보안 계층이 엔티티(영속성 컨텍스트, 지연 로딩 등)에 묶이지 않게 하고, 시큐리티가 요구하는 형식을 맞추기 위해서다.
 * <p>
 * CustomAuthenticationFilter가 요청마다 이 객체를 만들어 Authentication의 principal로 넣는다.
 */
// Lombok @Getter: id, name의 getter 생성. (username, authorities 등의 getter는 부모 User가 이미 제공한다.)
@Getter
public class SecurityUser extends User {
    // 부모 User에는 없는, 우리 회원 테이블의 PK. principal만으로도 "몇 번 회원인지" 알 수 있게 담아 둔다.
    private final int id;
    // 화면에 보여줄 회원 이름(닉네임). username(로그인 아이디)과는 다른 값이다.
    private final String name;

    /**
     * 인증된 회원 정보로 SecurityUser를 만든다.
     *
     * @param id          회원 id(PK)
     * @param username    로그인 아이디
     * @param name        회원 이름
     * @param authorities 부여할 권한 목록(관리자면 ROLE_ADMIN, 일반 회원이면 빈 목록)
     */
    public SecurityUser(
            int id,
            String username,
            String name,
            Collection<? extends GrantedAuthority> authorities
    ) {
        // 인증은 이미 apiKey/JWT로 끝난 뒤라 비밀번호를 다시 비교할 일이 없다. 다만 User 생성자가 null을 허용하지 않으므로 빈 문자열을 넘긴다.
        super(username, "", authorities); // 우리의 시나리오(REST API)에서는 이 객체의 비밀번호 필드를 활용할 일이 없다.
        this.id = id;
        this.name = name;
    }
}