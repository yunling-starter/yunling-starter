-- ============================================================
-- 云岭智游 建表语句 · 第二刀：会话与消息
-- 数据库：H2（MODE=MySQL）/ MySQL 8 均可用
-- ============================================================

CREATE TABLE IF NOT EXISTS conversations (
    id         BIGINT       AUTO_INCREMENT PRIMARY KEY,
    title      VARCHAR(100) NOT NULL,
    created_at TIMESTAMP    NOT NULL,
    updated_at TIMESTAMP    NOT NULL
);

CREATE TABLE IF NOT EXISTS messages (
    id              BIGINT       AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT       NOT NULL,
    role            VARCHAR(20)  NOT NULL,
    content         VARCHAR(8000) NOT NULL,
    latency_ms      INT,
    created_at      TIMESTAMP    NOT NULL
);

-- 按会话查消息是最频繁的查询，必须有索引
CREATE INDEX IF NOT EXISTS idx_messages_conversation ON messages (conversation_id);

-- ------------------------------------------------------------
-- 四个设计决定，面试会问：
--
-- 1. 为什么 messages 不建外键约束？
--    外键能保证「消息所属的会话一定存在」，但高并发写入时外键检查会加锁，
--    很多互联网公司选择在应用层保证一致性，不建物理外键。
--    学生项目建外键更规范，这一版为了简单先不建，但你要知道这个取舍。
--
-- 2. 为什么 conversations 要同时有 created_at 和 updated_at？
--    created_at 是「什么时候开的会话」，updated_at 是「最后一次说话」。
--    列表按 updated_at 排序，用户才会觉得「最近的会话在最上面」。
--    只用一个时间字段，做不到这件事。
--
-- 3. 为什么 role 存字符串而不是数字枚举？
--    可读性。查数据库时看到 'user'/'assistant' 一眼就懂，
--    看到 0/1 还得翻代码。空间换可读性，在这里值得。
--
-- 4. 为什么 content 给 8000 而不是 TEXT？
--    H2 和 MySQL 对 TEXT 的处理略有差异，用具体的 VARCHAR 长度
--    两边行为一致，不会踩类型映射的坑。8000 字足够放一次回答。
-- ------------------------------------------------------------
