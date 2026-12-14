package com.back;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * 스프링 부트 애플리케이션의 시작점(엔트리 포인트).
 * <p>
 * main()이 실행되면 스프링 컨테이너가 뜨고, 이 클래스가 있는 패키지(com.back)와
 * 그 하위 패키지를 스캔해서 @Component/@Service/@Controller/@Configuration 등을 빈으로 등록한다.
 * 그래서 이 클래스는 항상 최상위 패키지에 두는 것이 관례다.
 * <p>
 * {@code @SpringBootApplication} = {@code @Configuration} + {@code @EnableAutoConfiguration} + {@code @ComponentScan}
 */
@SpringBootApplication
// @EnableJpaAuditing: JPA Auditing 기능을 켠다.
// 이게 있어야 BaseEntity의 @CreatedDate / @LastModifiedDate 필드가 저장·수정 시점에 자동으로 채워진다.
// (실무에서는 테스트 슬라이스(@WebMvcTest 등) 충돌을 피하려고 별도 @Configuration 클래스로 분리하기도 한다.)
@EnableJpaAuditing
public class BackApplication {

    /**
     * 애플리케이션 실행 메서드. 내장 톰캣을 띄우고 스프링 컨텍스트를 초기화한다.
     *
     * @param args 커맨드라인 인자 (예: --spring.profiles.active=prod)
     */
    public static void main(String[] args) {
        SpringApplication.run(BackApplication.class, args);
    }

}
