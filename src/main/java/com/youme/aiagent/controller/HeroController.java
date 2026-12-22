package com.youme.aiagent.controller;

import com.youme.aiagent.dto.Hero;
import com.youme.aiagent.service.HeroService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 英雄数据接口。不经过模型也能查，方便前端做列表和筛选，
 * 也方便你对比“模型查”和“直接查”的结果对不对。
 */
@RestController
@RequestMapping("/api/heroes")
public class HeroController {

    private final HeroService heroService;

    public HeroController(HeroService heroService) {
        this.heroService = heroService;
    }

    @GetMapping
    public Map<String, Object> list(@RequestParam(required = false) String keyword,
                                    @RequestParam(required = false) String pos,
                                    @RequestParam(required = false) String tag,
                                    @RequestParam(required = false) String diff) {
        List<Hero> base = keyword == null || keyword.isBlank() ? heroService.all() : heroService.search(keyword);
        List<Hero> result = heroService.filter(base, pos, tag, diff);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("found", result.size());
        body.put("heroes", result);
        if (result.isEmpty() && keyword != null && !keyword.isBlank()) {
            body.put("suggestions", heroService.suggest(keyword));
        }
        return body;
    }

    @GetMapping("/{keyword}")
    public Map<String, Object> detail(@PathVariable String keyword) {
        List<Hero> hits = heroService.search(keyword);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("found", hits.size());
        body.put("heroes", hits);
        if (hits.isEmpty()) {
            body.put("suggestions", heroService.suggest(keyword));
        }
        return body;
    }
}
