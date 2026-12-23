package org.ouri.hermestools.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import org.ouri.hermestools.common.exception.BizException;
import org.ouri.hermestools.common.exception.ErrorCode;
import org.ouri.hermestools.common.result.Result;
import org.ouri.hermestools.model.domain.Conversation;
import org.ouri.hermestools.model.enums.ConversationType;
import org.ouri.hermestools.model.vo.ConversationStats;
import org.ouri.hermestools.service.ConversationService;

/**
 * 对话计时 REST 接口.
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@RestController
@RequestMapping("/api/conversations")
public class ConversationController {

    private final ConversationService conversationService;

    /**
     * 构造器.
     *
     * @param conversationService 对话计时服务
     */
    public ConversationController(ConversationService conversationService) {
        this.conversationService = conversationService;
    }

    /**
     * 对话列表.
     *
     * @param type  类型过滤(可选:subbot_dispatch/web_llm,大小写不敏感)
     * @param limit 最大条数(可选)
     * @return 对话记录列表
     */
    @GetMapping
    public Result<List<Conversation>> list(@RequestParam(value = "type", required = false) String type,
                                           @RequestParam(value = "limit", required = false) Integer limit) {
        return Result.ok(conversationService.list(parseType(type), limit));
    }

    /**
     * 对话详情.
     *
     * @param id 对话主键
     * @return 对话记录
     */
    @GetMapping("/{id}")
    public Result<Conversation> get(@PathVariable("id") String id) {
        return Result.ok(conversationService.getById(id));
    }

    /**
     * 分类型统计.
     *
     * @return 统计结果
     */
    @GetMapping("/stats")
    public Result<ConversationStats> stats() {
        return Result.ok(conversationService.stats());
    }

    /**
     * 解析类型查询参数(大小写不敏感);空值返回 null,非法值抛参数错误.
     *
     * @param type 原始参数
     * @return 类型枚举或 null
     */
    private ConversationType parseType(String type) {
        if (type == null || type.isBlank()) {
            return null;
        }
        try {
            return ConversationType.fromValue(type);
        } catch (IllegalArgumentException e) {
            throw new BizException(ErrorCode.PARAM_INVALID, "非法对话类型: " + type);
        }
    }
}
