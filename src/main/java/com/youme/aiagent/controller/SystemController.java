package com.youme.aiagent.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.youme.aiagent.config.ArkProperties;
import com.youme.aiagent.service.ArkClient;
import com.youme.aiagent.service.ArkException;
import com.youme.aiagent.service.HeroService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/** 自检与运行信息：Key 通不通、模型能不能调、载入了多少英雄 */
@RestController
@RequestMapping("/api")
public class SystemController {

    private final ArkClient arkClient;
    private final ArkProperties props;
    private final HeroService heroService;

    public SystemController(ArkClient arkClient, ArkProperties props, HeroService heroService) {
        this.arkClient = arkClient;
        this.props = props;
        this.heroService = heroService;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", props.getModel());
        body.put("heroes", heroService.count());
        body.put("keyConfigured", !props.getApiKey().isBlank());
        body.put("keySuffix", props.getApiKey().length() > 4
                ? "…" + props.getApiKey().substring(props.getApiKey().length() - 4) : "");

        if (props.getApiKey().isBlank()) {
            body.put("ok", false);
            body.put("message", "未配置 ark.api-key：把 application-local.yml.example 复制成 application-local.yml 并填入 Key");
            return body;
        }
        try {
            JsonNode models = arkClient.listModels();
            body.put("ok", true);
            body.put("catalogSize", models.path("data").size());
        } catch (ArkException e) {
            body.put("ok", false);
            body.put("message", e.getMessage());
        }
        return body;
    }
}
