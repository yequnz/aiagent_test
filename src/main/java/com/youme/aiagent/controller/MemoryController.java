package com.youme.aiagent.controller;

import com.youme.aiagent.service.MemoryService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 记忆接口：查看、手动记一条、清空本对话、忘记跨对话事实。
 *
 * facts 是跨对话共享的用户档案（data/memory/_profile.json），
 * rounds / notes 属于当前对话（data/memory/{sessionId}.json）。
 */
@RestController
@RequestMapping("/api/memory")
public class MemoryController {

    private final MemoryService memoryService;

    public MemoryController(MemoryService memoryService) {
        this.memoryService = memoryService;
    }

    @GetMapping("/{sessionId}")
    public Map<String, Object> get(@PathVariable String sessionId) {
        var memory = memoryService.get(sessionId);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("sessionId", sessionId);
        body.put("facts", memoryService.facts(sessionId));
        body.put("rounds", memory.getTurns().size());
        body.put("notes", memory.getNotes());
        return body;
    }

    @PostMapping("/{sessionId}/fact")
    public Map<String, Object> remember(@PathVariable String sessionId,
                                        @RequestParam String label,
                                        @RequestParam String value) {
        memoryService.remember(sessionId, label, value);
        return Map.of("ok", true, "facts", memoryService.facts(sessionId));
    }

    /** 忘记所有对话共用的长期记忆（称呼 / 喜好这些） */
    @DeleteMapping("/profile")
    public Map<String, Object> forgetProfile() {
        memoryService.clearFacts();
        return Map.of("ok", true, "facts", memoryService.facts(null));
    }

    /** 只清空这个对话的上下文，用户档案保留 */
    @DeleteMapping("/{sessionId}")
    public Map<String, Object> clear(@PathVariable String sessionId) {
        memoryService.clear(sessionId);
        return Map.of("ok", true);
    }
}
