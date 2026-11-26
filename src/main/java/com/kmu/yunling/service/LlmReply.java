package com.kmu.yunling.service;

/**
 * 一次模型调用的结果，除了回答文本，还带上 token 用量和折算成本。
 *
 * 为什么要把这个包成一个类型，而不是继续返回 String？
 *   因为「回答内容」和「这次花了多少钱」是两个独立的信息，
 *   混在一个 String 里就只能靠解析文本，很不稳。
 *
 * 字段说明：
 *   promptTokens     输入 token 数（系统提示词 + 历史 + 参考资料 + 问题）
 *   completionTokens 输出 token 数（模型生成的回答）
 *   costYuan         按配置的单价折算出来的人民币金额
 */
public record LlmReply(
        String content,
        int promptTokens,
        int completionTokens,
        double costYuan
) {
    /** 只关心文本时的便捷构造。 */
    public static LlmReply textOnly(String content) {
        return new LlmReply(content, 0, 0, 0.0);
    }
}
