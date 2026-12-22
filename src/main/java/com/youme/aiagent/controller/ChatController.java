package com.youme.aiagent.controller;

import com.youme.aiagent.dto.ChatRequest;
import com.youme.aiagent.dto.ChatResponse;
import com.youme.aiagent.service.ChatService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 对话接口，前端页面的主要入口 */
@RestController
@RequestMapping("/api")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    /**
     * mode 可选：simple（只有对话）/ memory（带记忆）/ hero（工具 + 记忆，默认）。
     * 不传就是 hero，老的前端调用不受影响。
     */
    @PostMapping("/chat")
    public ChatResponse chat(@Valid @RequestBody ChatRequest request) {
        return chatService.chat(request.sessionOrDefault(), request.modeOrDefault(), request.message().trim());
    }
}
