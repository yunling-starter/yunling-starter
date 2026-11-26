package com.kmu.yunling.service;

/**
 * 一条引用来源，会原样返回给调用方，让用户知道答案是从哪来的。
 *
 * docId       文档编号，可以据此去数据库查原文
 * title       文档标题，直接展示给用户
 * category    分类（景区/交通/美食……）
 * score       相关度得分，越高越相关
 * snippet     正文摘要，方便用户快速判断
 * sourceNote  来源补充说明。有些来源是公众号、线下门店、景区公示牌，没有网页地址，
 *             但它们同样是真实来源，用一句话讲清楚出处。
 */
public record Citation(
        Long docId,
        String title,
        String category,
        int score,
        String snippet,
        String sourceNote
) {
}
