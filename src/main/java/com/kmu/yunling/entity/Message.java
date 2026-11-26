package com.kmu.yunling.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * 消息实体 —— 对应 messages 表。
 *
 * 一个会话有多条消息。每条消息要么是用户问的（role=user），
 * 要么是模型答的（role=assistant）。
 *
 * 这里用 conversationId（普通 Long）而不是 @ManyToOne 关联对象，
 * 原因有两条：
 *   1. 简单，不会出现 JSON 序列化时的循环引用
 *   2. 查询时不会触发懒加载，少踩坑
 * 等后面熟悉了，可以改成 @ManyToOne(fetch = FetchType.LAZY)。
 */
@Entity
@Table(
        name = "messages",
        indexes = {
                // 按会话查消息是最频繁的操作，这个索引必须有
                @Index(name = "idx_messages_conversation", columnList = "conversation_id")
        }
)
public class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "conversation_id", nullable = false)
    private Long conversationId;

    /** user 或 assistant。长度 20 足够。 */
    @Column(nullable = false, length = 20)
    private String role;

    /** 消息正文。模型回答可能上千字，所以给到 8000。 */
    @Column(nullable = false, length = 8000)
    private String content;

    /** 只有 assistant 消息才有值：这次生成花了多少毫秒。 */
    @Column(name = "latency_ms")
    private Integer latencyMs;

    /**
     * 只有 assistant 消息才有值：这次调用折合多少人民币。
     *
     * 用 BigDecimal 而不是 double，因为金额要精确到小数点后 6 位，
     * double 在累加时会出现 0.1 + 0.2 = 0.30000000000000004 这类误差。
     */
    @Column(name = "cost_yuan", precision = 12, scale = 6)
    private java.math.BigDecimal costYuan;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
    }

    public java.math.BigDecimal getCostYuan() {
        return costYuan;
    }

    public void setCostYuan(java.math.BigDecimal costYuan) {
        this.costYuan = costYuan;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getConversationId() {
        return conversationId;
    }

    public void setConversationId(Long conversationId) {
        this.conversationId = conversationId;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public Integer getLatencyMs() {
        return latencyMs;
    }

    public void setLatencyMs(Integer latencyMs) {
        this.latencyMs = latencyMs;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
