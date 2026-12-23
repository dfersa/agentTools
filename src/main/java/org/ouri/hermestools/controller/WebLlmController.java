package org.ouri.hermestools.controller;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.ouri.hermestools.common.result.Result;
import org.ouri.hermestools.model.domain.WebMessage;
import org.ouri.hermestools.model.dto.WebMessageSendRequest;
import org.ouri.hermestools.model.vo.ChannelInfo;
import org.ouri.hermestools.service.WebLlmService;

/**
 * 网页端大模型 REST 接口.
 * <p>
 * 渠道下的 message 与 session 均为资源:message POST 创建(异步,202 Accepted)
 * 后经 GET 轮询取回复;session POST 打开(人工登录)、DELETE 关闭。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@RestController
@RequestMapping("/api/webllm/channels")
public class WebLlmController {

    /** 人工登录提示语 */
    private static final String LOGIN_HINT =
            "可见浏览器已打开,请在该窗口完成登录;登录态将持久化到 profile 目录,之后可保持无头模式使用。";

    private final WebLlmService webLlmService;

    /**
     * 构造器.
     *
     * @param webLlmService 网页端大模型服务
     */
    public WebLlmController(WebLlmService webLlmService) {
        this.webLlmService = webLlmService;
    }

    /**
     * 渠道清单.
     *
     * @return 渠道信息列表
     */
    @GetMapping
    public Result<List<ChannelInfo>> listChannels() {
        return Result.ok(webLlmService.listChannels());
    }

    /**
     * 发送消息(异步)。立即返回 202 Accepted,Location 指向消息资源;
     * 用 GET /api/webllm/messages/{id} 轮询至终态取回复.
     *
     * @param channelId 渠道 id
     * @param request   发送请求
     * @return 消息记录(status=running)
     */
    @PostMapping("/{channelId}/messages")
    public ResponseEntity<Result<WebMessage>> sendMessage(@PathVariable("channelId") String channelId,
                                                          @Valid @RequestBody WebMessageSendRequest request) {
        WebMessage message = webLlmService.sendMessage(channelId, request);
        URI location = URI.create("/api/webllm/messages/" + message.getId());
        return ResponseEntity.accepted().location(location).body(Result.ok(message));
    }

    /**
     * 打开会话(人工登录用).
     *
     * @param channelId 渠道 id
     * @return 提示语
     */
    @PostMapping("/{channelId}/session")
    public Result<String> openSession(@PathVariable("channelId") String channelId) {
        webLlmService.openSession(channelId);
        return Result.ok(LOGIN_HINT);
    }

    /**
     * 关闭会话(REST:204 No Content).
     *
     * @param channelId 渠道 id
     */
    @DeleteMapping("/{channelId}/session")
    public ResponseEntity<Void> closeSession(@PathVariable("channelId") String channelId) {
        webLlmService.closeSession(channelId);
        return ResponseEntity.noContent().build();
    }
}
