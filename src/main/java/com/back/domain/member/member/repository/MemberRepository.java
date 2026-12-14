package com.back.domain.member.member.repository;

import com.back.domain.member.member.entity.Member;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 회원(Member) 엔티티의 DB 접근을 담당하는 Spring Data JPA 리포지토리.
 * <p>
 * 인터페이스만 선언하면 Spring Data JPA가 실행 시점에 구현체(프록시)를 자동으로 만들어 빈으로 등록한다.
 * {@code JpaRepository<Member, Integer>}를 상속했으므로 save, findById, findAll, count, delete 같은
 * 기본 CRUD 메서드는 따로 작성하지 않아도 바로 쓸 수 있다.
 * 제네릭의 두 번째 타입(Integer)은 PK 타입으로, BaseEntity의 {@code int id}와 맞춘 것이다.
 * <p>
 * 이 리포지토리는 MemberService에서만 사용한다(컨트롤러가 직접 리포지토리를 부르지 않는 계층 구조).
 */
public interface MemberRepository extends JpaRepository<Member, Integer> {
    /**
     * 아이디(username)로 회원을 찾는다. 로그인, 회원가입 중복 체크에 사용된다.
     * <p>
     * 메서드 이름 규칙(쿼리 메서드)만으로 {@code where username = ?} 쿼리가 자동 생성된다.
     * 결과가 없을 수 있으므로 null 대신 Optional로 감싸서 반환한다(호출하는 쪽에서 "없음"을 강제로 처리하게 만드는 관례).
     *
     * @param username 찾을 아이디
     * @return 회원이 있으면 Optional에 담아서, 없으면 Optional.empty()
     */
    Optional<Member> findByUsername(String username);

    /**
     * apiKey로 회원을 찾는다. 요청마다 인증할 때(CustomAuthenticationFilter) 사용된다.
     * <p>
     * accessToken(JWT)이 없거나 만료되었을 때, apiKey로 DB에서 회원을 조회해 인증하고 새 accessToken을 재발급하는 데 쓰인다.
     * apiKey 컬럼은 unique 이므로 결과는 최대 1건이다.
     *
     * @param apiKey 요청에서 꺼낸 apiKey (Authorization 헤더 또는 쿠키)
     * @return 해당 apiKey를 가진 회원, 없으면 Optional.empty()
     */
    Optional<Member> findByApiKey(String apiKey);
}