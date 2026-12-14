package com.back.domain.post.postComment.dto;

import com.back.domain.post.postComment.entity.PostComment;

import java.time.LocalDateTime;

/**
 * 댓글 정보를 클라이언트에 응답으로 보낼 때 쓰는 DTO(record).
 * <p>
 * 엔티티(PostComment)를 그대로 반환하지 않는 이유는 PostDto와 같다:
 * 민감 정보(작성자의 비밀번호/API 키) 노출 방지, 양방향 관계(post ↔ comments)로 인한 JSON 무한 순환 방지,
 * 지연 로딩 예외 방지, 엔티티가 바뀌어도 API 응답 형태를 유지하기 위함.
 * 연관된 글은 Post 객체 대신 postId만 담는다.
 */
public record PostCommentDto(
        int id,
        LocalDateTime createDate,
        LocalDateTime modifyDate,
        int authorId,
        String authorName,
        int postId,
        String content
) {
    /**
     * PostComment 엔티티를 DTO로 변환하는 편의 생성자. {@code .map(PostCommentDto::new)}처럼 쓸 수 있다.
     *
     * @param postComment 변환할 댓글 엔티티
     */
    public PostCommentDto(PostComment postComment) {
        this(
                postComment.getId(),
                postComment.getCreateDate(),
                postComment.getModifyDate(),
                postComment.getAuthor().getId(),
                postComment.getAuthor().getName(),
                // post는 LAZY(프록시)지만 getId()는 프록시가 이미 알고 있는 값이라 보통 추가 쿼리가 나가지 않는다.
                postComment.getPost().getId(),
                postComment.getContent()
        );
    }
}
