package com.back.domain.member.member.dto;

import com.back.domain.member.member.entity.Member;

import java.time.LocalDateTime;

/**
 * 회원 정보를 API 응답으로 내보낼 때 쓰는 DTO(Data Transfer Object). "공개용" 회원 정보.
 * <p>
 * 왜 엔티티(Member)를 그대로 JSON으로 반환하지 않고 DTO로 바꿔서 내보낼까?
 * <ul>
 *   <li>보안: Member에는 password(암호화된 값), apiKey 같은 민감 정보가 있다. 엔티티를 그대로 직렬화하면 그대로 노출된다.</li>
 *   <li>API 스펙 고정: 엔티티 필드가 바뀌어도 응답 JSON 모양은 DTO가 정하므로 프론트엔드와의 계약이 깨지지 않는다.</li>
 *   <li>JPA 문제 회피: 지연 로딩(LAZY) 프록시나 양방향 연관관계를 Jackson이 직렬화하다가 생기는 예외/무한루프를 피한다.</li>
 * </ul>
 * 이 DTO는 username(로그인 아이디)조차 포함하지 않는다. 다른 사람에게 보여줘도 되는 정보(id, 날짜, 닉네임)만 담는다.
 * 아이디까지 필요한 경우(내 정보, 관리자 조회)에는 {@link MemberWithUsernameDto}를 쓴다.
 * <p>
 * Java record를 써서 불변(immutable) 객체 + 생성자/getter/equals/hashCode/toString이 자동 생성된다.
 * Jackson은 record의 컴포넌트 이름(id, createDate, ...)을 그대로 JSON 필드명으로 사용한다.
 */
public record MemberDto(
        int id,
        LocalDateTime createDate,
        LocalDateTime modifyDate,
        String name
) {
    /**
     * 엔티티 → DTO 변환용 편의 생성자. 컨트롤러에서 {@code new MemberDto(member)} 한 줄로 변환할 수 있게 해 준다.
     *
     * @param member 변환할 회원 엔티티
     */
    public MemberDto(Member member) {
        // record의 보조 생성자는 반드시 this(...)로 정식(canonical) 생성자를 호출해야 한다는 Java 규칙
        this(
                member.getId(),
                member.getCreateDate(),
                member.getModifyDate(),
                // 엔티티 필드명은 nickname이지만 외부에는 name이라는 이름으로 노출한다 (Member.getName() 참고)
                member.getName()
        );
    }
}