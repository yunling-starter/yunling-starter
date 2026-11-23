package com.kmu.yunling.repository;

import com.kmu.yunling.entity.Message;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MessageRepository extends JpaRepository<Message, Long> {

    /**
     * 查某个会话的全部消息，按时间正序（最早的在最上面）。
     *
     * 为什么最后要加 IdAsc？
     * 因为用户消息和助手消息可能在同一毫秒插入，createdAt 相同。
     * 只按 createdAt 排序，顺序不确定，可能把回答排到问题前面。
     */
    List<Message> findByConversationIdOrderByCreatedAtAscIdAsc(Long conversationId);

    /**
     * 取某个会话**最近**的 6 条消息，倒序（最新的在最前面）。
     *
     * 为什么是 6？因为一轮问答 = 用户 1 条 + 助手 1 条，6 条正好是最近 3 轮。
     * 多轮对话只需要「上文的语境」，不需要把整段历史都塞给模型 ——
     * 全塞进去会让提示词越来越长，成本上升、速度变慢，还会稀释当前问题。
     *
     * 方法名拆解：findTop6 + By + ConversationId + OrderBy + IdDesc
     *   → SELECT * FROM messages WHERE conversation_id = ? ORDER BY id DESC LIMIT 6
     */
    List<Message> findTop6ByConversationIdOrderByIdDesc(Long conversationId);
}
