package com.kmu.yunling.repository;

import com.kmu.yunling.entity.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    /**
     * 查所有会话，按最后更新时间倒序。
     *
     * 方法名拆解：findAll + OrderBy + UpdatedAt + Desc
     *   findAllByOrderByUpdatedAtDesc  →  SELECT * FROM conversations ORDER BY updated_at DESC
     *
     * 注意：这里**不能**顺手加「消息条数」。
     * 如果每个会话都去 count 一次消息，10 个会话就是 11 次查询 —— 这就是 N+1，
     * 数据量一大直接拖垮。真要做，得用一次 GROUP BY 查询搞定（M4 再处理）。
     */
    List<Conversation> findAllByOrderByUpdatedAtDesc();
}
