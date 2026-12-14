package com.back.global.initData;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import com.back.domain.post.post.entity.Post;
import com.back.domain.post.post.service.PostService;
import com.back.global.app.AppConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.transaction.annotation.Transactional;

/**
 * 애플리케이션 시작 시 샘플 데이터(회원, 글, 댓글)를 넣어 주는 초기화 클래스.
 * 개발·테스트 중 매번 데이터를 손으로 만들지 않아도 되게 한다.
 */
@Configuration
// @RequiredArgsConstructor는 final 필드(postService, memberService)만 생성자 주입한다. self는 아래에서 필드 주입으로 받는다.
@RequiredArgsConstructor
public class BaseInitData {
    // 자기 자신(self) 주입: @Transactional은 프록시 기반이라, 같은 클래스 안에서 this.work1()로 호출하면
    // 프록시를 거치지 않아 트랜잭션이 적용되지 않는다(self-invocation 문제).
    // 그래서 스프링이 만든 "프록시 버전의 나"를 주입받아 self.work1()로 호출한다.
    // @Lazy: 자기 자신을 생성 도중에 주입하면 순환 참조가 생기므로, 실제 사용 시점에 꺼내 오도록 지연시킨다.
    @Autowired
    @Lazy
    private BaseInitData self;
    private final PostService postService;
    private final MemberService memberService;

    /**
     * 스프링 컨텍스트가 완전히 준비된 뒤 한 번 실행되는 ApplicationRunner를 빈으로 등록한다.
     * 각 작업을 self(프록시)로 호출해 작업마다 별도 트랜잭션이 적용되게 한다.
     *
     * @return 초기 데이터 생성 작업
     */
    @Bean
    ApplicationRunner baseInitDataApplicationRunner() {
        return args -> {
            self.work1();
            self.work2();
            self.work3();
        };
    }

    /**
     * 샘플 회원(system, admin, user1~3)을 생성한다. 비밀번호는 모두 "1234".
     * 이미 회원이 있으면 아무것도 하지 않는다.
     */
    @Transactional
    public void work1() {
        // 이미 데이터가 있으면 건너뛴다. dev는 파일 DB(./db_dev)라 재시작해도 데이터가 남으므로 중복 생성을 막는다.
        if (memberService.count() > 0) return;

        Member memberSystem = memberService.join("system", "1234", "시스템");
        // 개발 편의: apiKey를 username과 같게 바꿔서 Postman/Swagger에서 "Bearer user1"처럼 쉽게 테스트하게 한다.
        // @Transactional 안이므로 save()를 다시 부르지 않아도 변경 감지(dirty checking)로 커밋 시 UPDATE된다.
        if (AppConfig.isNotProd()) memberSystem.modifyApiKey(memberSystem.getUsername());

        Member memberAdmin = memberService.join("admin", "1234", "관리자");
        // 참고: 아래 회원들은 isNotProd() 조건 없이도 modifyApiKey를 호출하고 있어, 다음 줄의 조건문 호출은 중복이다.
        memberAdmin.modifyApiKey(memberAdmin.getUsername());
        if (AppConfig.isNotProd()) memberAdmin.modifyApiKey(memberAdmin.getUsername());

        Member memberUser1 = memberService.join("user1", "1234", "유저1");
        memberUser1.modifyApiKey(memberUser1.getUsername());
        if (AppConfig.isNotProd()) memberUser1.modifyApiKey(memberUser1.getUsername());

        Member memberUser2 = memberService.join("user2", "1234", "유저2");
        memberUser2.modifyApiKey(memberUser2.getUsername());
        if (AppConfig.isNotProd()) memberUser2.modifyApiKey(memberUser2.getUsername());

        Member memberUser3 = memberService.join("user3", "1234", "유저3");
        memberUser3.modifyApiKey(memberUser3.getUsername());
        if (AppConfig.isNotProd()) memberUser3.modifyApiKey(memberUser3.getUsername());
    }

    /**
     * 샘플 글 3개와 댓글 5개를 생성한다. 이미 글이 있으면 아무것도 하지 않는다.
     * work1()이 먼저 실행되어 user1~3이 존재한다는 전제로 동작한다.
     */
    @Transactional
    public void work2() {
        if (postService.count() > 0) return;

        // work1()에서 만들었으므로 반드시 존재한다고 보고 Optional.get()을 바로 사용한다.
        Member memberUser1 = memberService.findByUsername("user1").get();
        Member memberUser2 = memberService.findByUsername("user2").get();
        Member memberUser3 = memberService.findByUsername("user3").get();

        Post post1 = postService.write(memberUser1, "제목 1", "내용 1");
        Post post2 = postService.write(memberUser1, "제목 2", "내용 2");
        Post post3 = postService.write(memberUser2, "제목 3", "내용 3");

        // Post의 댓글 리스트에 추가만 하면 cascade = PERSIST 덕분에 트랜잭션 커밋(flush) 시 댓글도 INSERT된다.
        post1.addComment(memberUser1, "댓글 1-1");
        post1.addComment(memberUser1, "댓글 1-2");
        post1.addComment(memberUser2, "댓글 1-3");
        post2.addComment(memberUser3, "댓글 2-1");
        post2.addComment(memberUser3, "댓글 2-2");
    }

    /**
     * 추가 초기 데이터용 예비 작업. 현재는 비어 있다.
     */
    @Transactional
    public void work3() {
    }
}