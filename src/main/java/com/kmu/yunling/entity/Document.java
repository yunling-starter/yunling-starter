package com.kmu.yunling.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * 知识库文档 —— 对应 documents 表。
 *
 * 一篇文章一行。检索时把问题跟这些文章的标题和正文比对，找出最相关的几篇。
 *
 * 为什么先不切块（chunk）？
 *   因为现在的文章都很短（几百字），整篇检索已经够用。
 *   等文档变长、或者一篇里混了多个主题，才需要切块。
 *   先跑通，再优化 —— 这个顺序不能反。
 */
@Entity
@Table(name = "documents")
public class Document {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    /** 分类：景区 / 交通 / 美食 / 住宿 / 政策 */
    @Column(length = 50)
    private String category;

    /** 所在地区，比如「大理白族自治州」 */
    @Column(length = 50)
    private String region;

    /** 来源链接。做引用溯源和合规说明时要用。 */
    @Column(name = "source_url", length = 500)
    private String sourceUrl;

    /**
     * 来源补充说明。
     *
     * 为什么需要它？因为有些来源没有稳定的网页地址 —— 比如微信公众号发布的公告、
     * 线下门店的公开报价、景区门口的公示牌。
     * 这些内容同样可信，但填不进 sourceUrl（填个假链接更糟）。
     * 那就用一句话把出处讲清楚：
     *   「微信公众号「大理文旅」官方发布，2026-11 查阅」
     *
     * 比赛要求「说明数据来源」时，这个字段就是凭证。
     */
    @Column(name = "source_note", length = 300)
    private String sourceNote;

    @Column(nullable = false, length = 4000)
    private String content;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }

    public String getSourceUrl() { return sourceUrl; }
    public void setSourceUrl(String sourceUrl) { this.sourceUrl = sourceUrl; }

    public String getSourceNote() { return sourceNote; }
    public void setSourceNote(String sourceNote) { this.sourceNote = sourceNote; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
