package com.back.global.jpa.entity;

import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;
import java.util.Objects;

import static jakarta.persistence.GenerationType.IDENTITY;
import static lombok.AccessLevel.PROTECTED;

/**
 * 모든 엔티티(Member, Post, PostComment 등)가 상속하는 공통 부모 클래스.
 * id, 생성일(createDate), 수정일(modifyDate)과 id 기반 equals/hashCode를 한 곳에서 제공해 중복을 없앤다.
 */
// @MappedSuperclass: 이 클래스 자체는 테이블이 되지 않고, 필드만 자식 엔티티의 테이블 컬럼으로 물려준다.
@MappedSuperclass
// @EntityListeners(AuditingEntityListener): 저장(persist)/수정(update) 시점에 @CreatedDate, @LastModifiedDate 값을 자동으로 넣어 준다.
// BackApplication의 @EnableJpaAuditing이 켜져 있어야 동작한다.
@EntityListeners(AuditingEntityListener.class)
// Lombok @Getter: 모든 필드의 getter를 컴파일 시점에 자동 생성한다.
@Getter
// abstract: 공통 부모일 뿐 단독으로 new 할 일이 없으므로 추상 클래스로 막아 둔다.
public abstract class BaseEntity {
    @Id
    // IDENTITY: id 생성을 DB의 auto_increment에 맡긴다.
    // 주의: id를 알려면 INSERT가 필요하므로 persist() 즉시 INSERT 쿼리가 나간다(쓰기 지연이 적용되지 않음).
    @GeneratedValue(strategy = IDENTITY)
    // @Setter(PROTECTED): 외부에서 id를 함부로 바꾸지 못하게 하고, 자식 클래스만 쓸 수 있게 한다.
    // (Member가 JWT 정보로 임시 객체를 만들 때 setId()를 사용한다)
    @Setter(PROTECTED)
    private int id;

    @CreatedDate
    private LocalDateTime createDate;

    @LastModifiedDate
    private LocalDateTime modifyDate;

    /**
     * id가 같으면 같은 엔티티로 본다. (같은 DB 행 = 같은 객체)
     * <p>
     * 필드(this.id) 대신 getId(), getClass() 비교 대신 instanceof를 쓴 것은
     * Hibernate 지연 로딩 프록시 객체(실제 클래스를 상속한 가짜 객체)와 비교해도 올바르게 동작하게 하기 위함이다.
     * <p>
     * 주의: 저장 전(id가 기본값 0)인 엔티티끼리는 서로 같다고 판단될 수 있다.
     *
     * @param o 비교 대상
     * @return id가 같으면 true
     */
    @Override
    public boolean equals(Object o) {
        if (o == this) return true;
        if (!(o instanceof BaseEntity that)) return false;
        return getId() == that.getId();
    }

    /**
     * equals를 재정의하면 hashCode도 반드시 같은 기준(id)으로 재정의해야 HashSet/HashMap에서 올바르게 동작한다.
     *
     * @return id 기반 해시값
     */
    @Override
    public int hashCode() {
        return Objects.hashCode(getId());
    }
}