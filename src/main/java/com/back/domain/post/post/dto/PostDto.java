package com.back.domain.post.post.dto;

import com.back.domain.post.post.entity.Post;

import java.time.LocalDateTime;

/**
 * 글 정보를 클라이언트에 응답으로 보낼 때 쓰는 DTO(Data Transfer Object).
 * <p>
 * 엔티티(Post)를 그대로 JSON으로 내보내지 않고 DTO로 바꿔서 보내는 이유:
 * <ul>
 *   <li>보안: Member 엔티티의 password, apiKey 같은 민감한 필드가 응답에 섞여 나가는 것을 막는다.</li>
 *   <li>순환 참조: Post → comments → PostComment → post → ... 처럼 양방향 관계를 JSON으로 바꾸다 무한 루프가 날 수 있다.</li>
 *   <li>지연 로딩: 트랜잭션이 끝난 뒤 JSON 변환 중 LAZY 필드에 접근하면 예외가 날 수 있다.</li>
 *   <li>API 스펙 고정: 엔티티 구조(DB 설계)가 바뀌어도 API 응답 모양은 그대로 유지할 수 있다.</li>
 * </ul>
 * 작성자는 Member 객체 통째로가 아니라 authorId, authorName만 평평하게(flat) 담는다.
 * <p>
 * record: 필드, 생성자, getter(id() 형태), equals/hashCode/toString을 자동으로 만들어주는 불변 데이터 클래스(Java 16+).
 * Jackson이 record의 컴포넌트를 읽어 JSON으로 변환한다.
 */
public record PostDto(
        int id,
        LocalDateTime createDate,
        LocalDateTime modifyDate,
        int authorId,
        String authorName,
        String title,
        String content
) {
    /**
     * Post 엔티티를 받아 DTO로 변환하는 편의 생성자.
     * 컨트롤러에서 {@code .map(PostDto::new)}처럼 메서드 참조로 간단히 변환할 수 있다.
     * 엔티티의 필드를 읽으므로 트랜잭션 안에서 호출되어야 안전하다.
     *
     * @param post 변환할 글 엔티티
     */
    public PostDto(Post post) {
        // record의 보조 생성자는 반드시 this(...)로 정식(canonical) 생성자를 호출해야 한다.
        this(
                post.getId(),
                post.getCreateDate(),
                post.getModifyDate(),
                post.getAuthor().getId(),
                post.getAuthor().getName(),
                post.getTitle(),
                post.getContent()
        );
    }
}
