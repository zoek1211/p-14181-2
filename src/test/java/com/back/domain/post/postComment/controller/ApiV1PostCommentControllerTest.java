package com.back.domain.post.postComment.controller;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import com.back.domain.post.post.entity.Post;
import com.back.domain.post.post.service.PostService;
import com.back.domain.post.postComment.entity.PostComment;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * ApiV1PostCommentController(댓글 CRUD API)의 통합 테스트.
 *
 * <p>설정은 ApiV1PostControllerTest 와 같다 (자세한 설명은 그 클래스의 주석 참고):
 * {@code @ActiveProfiles("test")}(메모리 H2), {@code @SpringBootTest}(컨텍스트 전체),
 * {@code @AutoConfigureMockMvc}(MockMvc), {@code @Transactional}(테스트마다 롤백 → 서로 영향 없음).
 *
 * <p>테스트 데이터(BaseInitData):
 * <ul>
 *   <li>1번 글(작성자 user1)의 댓글: 1번(user1, "댓글 1-1"), 2번(user1, "댓글 1-2"), 3번(user2, "댓글 1-3")</li>
 *   <li>2번 글(작성자 user1)의 댓글: 4번(user3), 5번(user3)</li>
 *   <li>회원 apiKey = username (예: user3 의 apiKey 는 "user3")</li>
 * </ul>
 *
 * <p>댓글 API 의 URL 은 /api/v1/posts/{postId}/comments/{id} 처럼 "어느 글의 댓글인지"가 경로에 들어가는 중첩 리소스 구조다.
 * 댓글은 PostCommentService 가 아니라 Post 엔티티(post.getComments(), post.findCommentById())를 통해 다룬다.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public class ApiV1PostCommentControllerTest {
    // MockMvc: 가짜 HTTP 요청을 보내고 응답을 검증하는 도구
    @Autowired
    private MockMvc mvc;
    // 응답과 비교할 기준값(글, 댓글)을 DB 에서 꺼내기 위해 주입
    @Autowired
    private PostService postService;
    // 테스트용 사용자(user1, user3 등)를 username 으로 찾기 위해 주입
    @Autowired
    private MemberService memberService;

    /**
     * 댓글 단건 조회 성공.
     *
     * <p>given: 1번 글의 1번 댓글 (조회는 로그인 불필요 → 인증 헤더 없음)
     * <br>when: GET /api/v1/posts/1/comments/1
     * <br>then: 200 OK, 응답 JSON 의 각 필드가 DB 의 1번 댓글과 같다
     *
     * <p>조회 API 는 RsData 로 감싸지 않고 PostCommentDto 를 그대로 반환하므로 경로가 $.data.id 가 아니라 $.id 다.
     */
    @Test
    @DisplayName("댓글 단건조회")
    void t1() throws Exception {
        int postId = 1;
        int id = 1;

        ResultActions resultActions = mvc
                .perform(
                        // "%d".formatted(...) 로 URL 경로에 글 id 와 댓글 id 를 채워 넣는다 → /api/v1/posts/1/comments/1
                        get("/api/v1/posts/%d/comments/%d".formatted(postId, id))
                )
                .andDo(print());

        // 응답과 비교할 기준값: 글을 먼저 찾고, 그 글의 댓글 목록에서 id 로 댓글을 찾는다.
        Post post = postService.findById(postId).get();
        PostComment postComment = post.findCommentById(id).get();

        // handler() 로 매핑된 컨트롤러/메서드를 확인하고, 응답 JSON 의 각 필드를 DB 값과 비교한다.
        resultActions
                .andExpect(handler().handlerType(ApiV1PostCommentController.class))
                .andExpect(handler().methodName("getItem"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(postComment.getId()))
                // 날짜 비교 트릭: 소수점 아래(나노/마이크로초) 자릿수가 DB 저장·JSON 직렬화 과정에서 달라질 수 있어서
                // toString() 의 앞 20글자("yyyy-MM-ddTHH:mm:ss.") = 초 단위까지만 같은지 startsWith 로 비교한다.
                .andExpect(jsonPath("$.createDate").value(Matchers.startsWith(postComment.getCreateDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.modifyDate").value(Matchers.startsWith(postComment.getModifyDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.authorId").value(postComment.getAuthor().getId()))
                .andExpect(jsonPath("$.authorName").value(postComment.getAuthor().getName()))
                // 이 댓글이 경로의 postId(1번 글)에 속한 댓글인지도 확인
                .andExpect(jsonPath("$.postId").value(postComment.getPost().getId()))
                .andExpect(jsonPath("$.content").value(postComment.getContent()));
    }

    /**
     * 댓글 다건(목록) 조회.
     *
     * <p>given: 1번 글 (댓글 3개)
     * <br>when: GET /api/v1/posts/1/comments
     * <br>then: 200 OK, 응답 배열의 길이와 각 원소가 1번 글의 댓글 목록과 순서대로 일치한다
     */
    @Test
    @DisplayName("댓글 다건조회")
    void t2() throws Exception {
        int postId = 1;

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/posts/%d/comments".formatted(postId))
                )
                .andDo(print());

        // 기준값: 1번 글의 댓글 목록. 개수를 3 으로 하드코딩하지 않는다.
        Post post = postService.findById(postId).get();
        List<PostComment> comments = post.getComments();

        resultActions
                .andExpect(handler().handlerType(ApiV1PostCommentController.class))
                .andExpect(handler().methodName("getItems"))
                .andExpect(status().isOk())
                // $.length() : 루트가 JSON 배열이므로 배열 길이를 구하는 jsonPath 함수
                .andExpect(jsonPath("$.length()").value(comments.size()));

        // 배열의 i 번째 원소는 $[i] 로 접근한다 ("$[%d].id".formatted(i) → "$[0].id" ...). 필드 비교는 t1 과 동일한 패턴
        for (int i = 0; i < comments.size(); i++) {
            PostComment postComment = comments.get(i);

            resultActions
                    .andExpect(jsonPath("$[%d].id".formatted(i)).value(postComment.getId()))
                    .andExpect(jsonPath("$[%d].createDate".formatted(i)).value(Matchers.startsWith(postComment.getCreateDate().toString().substring(0, 20))))
                    .andExpect(jsonPath("$[%d].modifyDate".formatted(i)).value(Matchers.startsWith(postComment.getModifyDate().toString().substring(0, 20))))
                    .andExpect(jsonPath("$[%d].authorId".formatted(i)).value(postComment.getAuthor().getId()))
                    .andExpect(jsonPath("$[%d].authorName".formatted(i)).value(postComment.getAuthor().getName()))
                    .andExpect(jsonPath("$[%d].postId".formatted(i)).value(postComment.getPost().getId()))
                    .andExpect(jsonPath("$[%d].content".formatted(i)).value(postComment.getContent()));
        }
    }


    /**
     * 댓글 삭제 성공 - 댓글 작성자 본인이 삭제하는 경우.
     *
     * <p>given: 1번 글의 1번 댓글과 그 작성자(user1)의 apiKey
     * <br>when: DELETE /api/v1/posts/1/comments/1 (Authorization: Bearer {apiKey})
     * <br>then: 200 OK, resultCode "200-1", msg "1번 댓글이 삭제되었습니다."
     *
     * <p>테스트가 끝나면 롤백되므로 댓글이 지워진 상태가 다른 테스트에 남지 않는다.
     */
    @Test
    @DisplayName("댓글 삭제")
    void t3() throws Exception {
        int postId = 1;
        int id = 1;

        Post post = postService.findById(postId).get();
        PostComment postComment = post.findCommentById(id).get();
        // 작성자를 하드코딩하지 않고 댓글에서 직접 꺼낸다 → "댓글 작성자 본인"이라는 테스트 의도가 코드에 드러난다.
        Member actor = postComment.getAuthor();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        delete("/api/v1/posts/%d/comments/%d".formatted(postId, id))
                                // 인증: Authorization 헤더에 "Bearer {apiKey}" (accessToken 없이 apiKey 만으로 인증)
                                .header("Authorization", "Bearer " + actorApiKey)
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1PostCommentController.class))
                .andExpect(handler().methodName("delete"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCode").value("200-1"))
                .andExpect(jsonPath("$.msg").value("%d번 댓글이 삭제되었습니다.".formatted(id)));
    }

    /**
     * 댓글 삭제 실패 - 댓글 작성자가 아닌 사용자가 삭제하려는 경우 (권한 없는 사용자 차단).
     *
     * <p>given: 1번 댓글(작성자 user1) + 다른 사용자 user3 의 apiKey
     * <br>when: DELETE /api/v1/posts/1/comments/1
     * <br>then: 403 Forbidden, resultCode "403-2", msg "1번 댓글 삭제 권한이 없습니다."
     *
     * <p>로그인은 되어 있지만(인증 O) 권한이 없으므로(인가 X) 401 이 아니라 403 이다.
     * 권한 검사는 PostComment.checkActorCanDelete(actor) 에서 한다.
     */
    @Test
    @DisplayName("댓글 삭제, without permission")
    void t7() throws Exception {
        int postId = 1;
        int id = 1;

        Member actor = memberService.findByUsername("user3").get();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        delete("/api/v1/posts/%d/comments/%d".formatted(postId, id))
                                .header("Authorization", "Bearer " + actorApiKey)
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1PostCommentController.class))
                .andExpect(handler().methodName("delete"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.resultCode").value("403-2"))
                .andExpect(jsonPath("$.msg").value("%d번 댓글 삭제 권한이 없습니다.".formatted(id)));
    }


    /**
     * 댓글 수정 성공 - 댓글 작성자 본인이 수정하는 경우.
     *
     * <p>given: 1번 댓글과 그 작성자의 apiKey
     * <br>when: PUT /api/v1/posts/1/comments/1 에 {"content": "내용 new"} 를 보낸다
     * <br>then: 200 OK, resultCode "200-1", msg "1번 댓글이 수정되었습니다."
     *
     * <p>위 t3(삭제)와 동일한 패턴에 JSON 본문만 추가됐다.
     */
    @Test
    @DisplayName("댓글 수정")
    void t4() throws Exception {
        int postId = 1;
        int id = 1;

        Post post = postService.findById(postId).get();
        PostComment postComment = post.findCommentById(id).get();
        Member actor = postComment.getAuthor();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        put("/api/v1/posts/%d/comments/%d".formatted(postId, id))
                                .header("Authorization", "Bearer " + actorApiKey)
                                // 본문이 JSON 임을 알려야 @RequestBody 가 PostCommentModifyReqBody 로 변환해 준다.
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "content": "내용 new"
                                        }
                                        """)
                )
                .andDo(print());

        // 응답 메시지까지만 검증한다. 더 꼼꼼하게 하려면 댓글을 다시 조회해 content 가 "내용 new" 로 바뀌었는지도 확인하면 좋다.
        resultActions
                .andExpect(handler().handlerType(ApiV1PostCommentController.class))
                .andExpect(handler().methodName("modify"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCode").value("200-1"))
                .andExpect(jsonPath("$.msg").value("%d번 댓글이 수정되었습니다.".formatted(id)));
    }

    /**
     * 댓글 수정 실패 - 댓글 작성자가 아닌 사용자가 수정하려는 경우 (권한 없는 사용자 차단).
     *
     * <p>given: 1번 댓글(작성자 user1) + user3 의 apiKey
     * <br>when: PUT /api/v1/posts/1/comments/1
     * <br>then: 403 Forbidden, resultCode "403-1", msg "1번 댓글 수정 권한이 없습니다."
     *
     * <p>t7 과 동일한 패턴. 수정은 403-1, 삭제는 403-2 로 구분한다(PostComment.checkActorCanModify).
     */
    @Test
    @DisplayName("댓글 수정, without permission")
    void t6() throws Exception {
        int postId = 1;
        int id = 1;

        Member actor = memberService.findByUsername("user3").get();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        put("/api/v1/posts/%d/comments/%d".formatted(postId, id))
                                .header("Authorization", "Bearer " + actorApiKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "content": "내용 new"
                                        }
                                        """)
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1PostCommentController.class))
                .andExpect(handler().methodName("modify"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.resultCode").value("403-1"))
                .andExpect(jsonPath("$.msg").value("%d번 댓글 수정 권한이 없습니다.".formatted(id)));
    }


    /**
     * 댓글 작성 성공.
     *
     * <p>given: user1 로그인, 대상은 1번 글
     * <br>when: POST /api/v1/posts/1/comments 에 {"content": "내용"} 을 보낸다
     * <br>then: 201 Created, resultCode "201-1", msg "{댓글id}번 댓글이 작성되었습니다.", data 에 방금 만든 댓글 정보
     */
    @Test
    @DisplayName("댓글 작성")
    void t5() throws Exception {
        int postId = 1;
        Member actor = memberService.findByUsername("user1").get();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        // post(...): HTTP POST 요청. 어느 글에 댓글을 다는지는 URL 의 postId 로 전달한다.
                        post("/api/v1/posts/%d/comments".formatted(postId))
                                .header("Authorization", "Bearer " + actorApiKey)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "content": "내용"
                                        }
                                        """)
                )
                .andDo(print());

        // 응답과 비교할 기준값: 1번 글의 댓글 목록에서 마지막 댓글 = 방금 작성한 댓글.
        // getLast() 는 Java 21 에 추가된 List(SequencedCollection) 메서드로, get(size() - 1) 과 같다.
        // 댓글 id 를 하드코딩하지 않는 이유: 롤백된 다른 테스트의 insert 도 auto increment 번호를 소비해 id 가 달라질 수 있기 때문.
        Post post = postService.findById(postId).get();
        PostComment postComment = post.getComments().getLast();

        // 상태코드 201 은 ResponseAspect 가 resultCode 앞자리("201")를 보고 설정해 준다.
        // 작성 API 는 RsData 로 감싸서 응답하므로 댓글 정보는 $.data 아래에 있다.
        resultActions
                .andExpect(handler().handlerType(ApiV1PostCommentController.class))
                .andExpect(handler().methodName("write"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resultCode").value("201-1"))
                .andExpect(jsonPath("$.msg").value("%d번 댓글이 작성되었습니다.".formatted(postComment.getId())))
                .andExpect(jsonPath("$.data.id").value(postComment.getId()))
                .andExpect(jsonPath("$.data.createDate").value(Matchers.startsWith(postComment.getCreateDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.data.modifyDate").value(Matchers.startsWith(postComment.getModifyDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.data.authorId").value(postComment.getAuthor().getId()))
                .andExpect(jsonPath("$.data.authorName").value(postComment.getAuthor().getName()))
                .andExpect(jsonPath("$.data.postId").value(postComment.getPost().getId()))
                .andExpect(jsonPath("$.data.content").value("내용"));
    }
}