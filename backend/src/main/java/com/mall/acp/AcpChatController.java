package com.mall.acp;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商家智能体接口（阶段 4，课程扩展）：
 *   POST /api/agent/chat
 * 回答 feed 覆盖不到的深度问题（定制、售后、规格细节）。
 */
@RestController
@RequestMapping("/api/agent")
@RequiredArgsConstructor
public class AcpChatController {

    private final AcpChatService chatService;

    @PostMapping("/chat")
    public AcpDtos.ChatResponse chat(@RequestBody(required = false) AcpDtos.ChatRequest req) {
        return chatService.chat(req);
    }
}
