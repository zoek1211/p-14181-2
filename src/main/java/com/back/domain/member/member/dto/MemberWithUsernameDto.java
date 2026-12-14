package com.back.domain.member.member.dto;

import com.back.domain.member.member.entity.Member;

import java.time.LocalDateTime;

/**
 * {@link MemberDto}에 username(로그인 아이디)까지 포함한 회원 응답 DTO.
 * <p>
 * 로그인 아이디는 아무에게나 보여줄 정보가 아니므로, "본인"이나 "관리자"가 보는 응답에서만 사용한다.
 * <ul>
 *   <li>GET /api/v1/members/me : 내 정보 조회 (본인)</li>
 *   <li>GET /api/v1/adm/members, /api/v1/adm/members/{id} : 관리자용 회원 조회</li>
 * </ul>
 * 이렇게 "누가 보느냐"에 따라 DTO를 나누는 것은 실무에서도 흔한 패턴이다(응답에 노출되는 정보를 최소화).
 * 마찬가지로 password, apiKey는 이 DTO에도 들어가지 않는다.
 */
public record MemberWithUsernameDto(
        int id,
        LocalDateTime createDate,
        LocalDateTime modifyDate,
        String username,
        String name
) {
    /**
     * 엔티티 → DTO 변환용 편의 생성자.
     * <p>
     * 생성자 참조 형태({@code MemberWithUsernameDto::new})로 stream의 map()에도 바로 넘길 수 있다
     * (ApiV1AdmMemberController.getItems 참고).
     *
     * @param member 변환할 회원 엔티티
     */
    public MemberWithUsernameDto(Member member) {
        this(
                member.getId(),
                member.getCreateDate(),
                member.getModifyDate(),
                member.getUsername(),
                // 엔티티의 nickname 필드를 name이라는 이름으로 노출
                member.getName()
        );
    }
}