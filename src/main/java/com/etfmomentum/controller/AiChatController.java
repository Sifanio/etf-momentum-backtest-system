package com.etfmomentum.controller;

import com.etfmomentum.service.AiService;
import com.etfmomentum.web.HostedRequestFilter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

import java.util.List;
import java.util.Map;

/** AI 助手:前端 → 本接口(服务端持有密钥)→ 智谱 GLM;工具调用由前端执行后回传 */
@RestController
public class AiChatController {

    private final AiService aiService;
    private final ObjectProvider<HostedRequestFilter> hostedFilter;

    public AiChatController(AiService aiService, ObjectProvider<HostedRequestFilter> hostedFilter) {
        this.aiService = aiService;
        this.hostedFilter = hostedFilter;
    }

    @GetMapping("/api/ai/configured")
    public Map<String, Object> configured(
            @RequestAttribute(name = HostedRequestFilter.PUBLIC_AI, required = false) Boolean publicAi,
            @SessionAttribute(name = HostedRequestFilter.OWNER_SESSION, required = false) Boolean ownerUnlocked) {
        return Map.of("configured", aiService.configured(), "publicAi", Boolean.TRUE.equals(publicAi),
                "ownerUnlocked", Boolean.TRUE.equals(ownerUnlocked));
    }

    @PostMapping("/api/ai/chat")
    public ResponseEntity<Map<String, Object>> chat(@RequestBody ChatRequest req,
            @SessionAttribute(name = HostedRequestFilter.OWNER_SESSION, required = false) Boolean ownerUnlocked) {
        HostedRequestFilter hosted = hostedFilter.getIfAvailable();
        if (hosted != null && !Boolean.TRUE.equals(ownerUnlocked) && !hosted.allowVisitorCall()) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(Map.of("message", "访客 AI 共享额度已用完，请稍后再试。"));
        }
        if (req.toolResults != null && !req.toolResults.isEmpty()) {
            return ResponseEntity.ok(aiService.chatWithToolResults(req.question, req.context, req.history,
                    req.toolCalls, req.toolResults));
        }
        return ResponseEntity.ok(aiService.chat(req.question, req.context, req.history,
                req.tools == null ? Boolean.TRUE : req.tools));
    }

    public static class ChatRequest {
        public String question;
        public String context;
        public List<Map<String, String>> history;
        public Boolean tools;                       // 是否允许模型调用页面工具
        public List<Map<String, Object>> toolCalls; // 上一轮模型返回的工具调用
        public List<Map<String, String>> toolResults; // 前端执行结果 [{id, content}]
    }
}
