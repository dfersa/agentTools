package org.ouri.hermestools.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.ouri.hermestools.common.result.Result;
import org.ouri.hermestools.model.domain.WebMessage;
import org.ouri.hermestools.service.WebLlmService;

/**
 * 网页大模型消息 REST 接口.
 * <p>
 * GET /api/webllm/messages/{id} 是 Hermes 的 await 轮询面:
 * status 翻终态后 reply 即回复文本(FAILED 时看 error)。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@RestController
@RequestMapping("/api/webllm/messages")
public class WebMessageController {

    private final WebLlmService webLlmService;

    /**
     * 构造器.
     *
     * @param webLlmService 网页端大模型服务
     */
    public WebMessageController(WebLlmService webLlmService) {
        this.webLlmService = webLlmService;
    }

    /**
     * 消息详情(轮询面).
     *
     * @param id 消息主键
     * @return 消息记录
     */
    @GetMapping("/{id}")
    public Result<WebMessage> get(@PathVariable("id") String id) {
        return Result.ok(webLlmService.getMessage(id));
    }
}
