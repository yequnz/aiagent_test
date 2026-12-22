package com.youme.aiagent.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youme.aiagent.dto.Hero;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具注册表：声明给模型看的 schema，并负责执行。
 *
 * 现在只有一个工具，但按“注册表 + 分发”写，后面加英雄详情、皮肤、对线克制
 * 这些工具时只在这里加一段，不用动对话主流程。
 */
@Service
public class ToolRegistry {

    private static final Logger log = LoggerFactory.getLogger(ToolRegistry.class);
    public static final String HERO_TOOL = "query_lol_hero";

    private final HeroService heroService;
    private final ObjectMapper mapper;

    public ToolRegistry(HeroService heroService, ObjectMapper mapper) {
        this.heroService = heroService;
        this.mapper = mapper;
    }

    /** 工具定义，直接塞进请求体的 tools 字段 */
    public List<Map<String, Object>> definitions() {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("keyword", Map.of(
                "type", "string",
                "description", "英雄名/称号/别名/英文名，如 盖伦、盲僧、yasuo"));
        properties.put("pos", Map.of(
                "type", "string",
                "description", "位置：上单 / 打野 / 中单 / ADC / 辅助"));
        properties.put("tag", Map.of(
                "type", "string",
                "description", "类型：战士 / 坦克 / 法师 / 刺客 / 射手 / 辅助"));
        properties.put("diff", Map.of(
                "type", "string",
                "description", "上手难度：简单 / 中等 / 困难"));
        properties.put("list_all", Map.of(
                "type", "boolean",
                "description", "为 true 时返回全部英雄，一般配合筛选条件使用"));

        Map<String, Object> function = new LinkedHashMap<>();
        function.put("name", HERO_TOOL);
        function.put("description", "查询英雄联盟英雄资料库。可按中文名/称号/别名/英文名模糊查单个英雄，"
                + "也可按位置、类型、难度筛选列表。用户问到任何具体英雄或其定位、难度、玩法时都应调用。");
        function.put("parameters", Map.of("type", "object", "properties", properties, "required", List.of()));

        return List.of(Map.of("type", "function", "function", function));
    }

    /** 工具执行结果：json 回填给模型，args/count 用来给前端做轨迹展示 */
    public record ToolResult(String json, Map<String, Object> args, int count) {
    }

    public ToolResult execute(String name, String argumentsJson) {
        Map<String, Object> args = parseArgs(argumentsJson);
        if (!HERO_TOOL.equals(name)) {
            return new ToolResult(error("未知工具 " + name), args, 0);
        }
        String keyword = str(args.get("keyword"));
        String pos = str(args.get("pos"));
        String tag = str(args.get("tag"));
        String diff = str(args.get("diff"));
        boolean listAll = Boolean.TRUE.equals(args.get("list_all"));

        if (heroService.count() == 0) {
            return new ToolResult(error("英雄数据未载入，请检查 heroes.json"), args, 0);
        }

        List<Hero> candidates = keyword.isEmpty() ? heroService.all() : heroService.search(keyword);
        if (!keyword.isEmpty() && candidates.isEmpty()) {
            String json = toJson(Map.of(
                    "found", 0,
                    "keyword", keyword,
                    "suggestions", heroService.suggest(keyword),
                    "message", "没有匹配的英雄，可参考 suggestions 里的近似名再查一次"));
            return new ToolResult(json, args, 0);
        }

        List<Hero> result = heroService.filter(candidates, pos, tag, diff);
        if (result.isEmpty()) {
            String json = toJson(Map.of(
                    "found", 0,
                    "message", "该条件下没有英雄，建议放宽筛选条件"));
            return new ToolResult(json, args, 0);
        }

        boolean detail = !keyword.isEmpty() && !(listAll || !pos.isEmpty() || !tag.isEmpty() || !diff.isEmpty());
        List<Object> items = new ArrayList<>();
        int limit = detail ? 5 : 15;
        for (Hero hero : result.subList(0, Math.min(limit, result.size()))) {
            items.add(detail ? hero : brief(hero));
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("found", result.size());
        payload.put("returned", items.size());
        payload.put("heroes", items);
        log.info("工具 {} 执行完成：keyword={} pos={} tag={} diff={} → {} 条",
                name, keyword, pos, tag, diff, result.size());
        return new ToolResult(toJson(payload), args, result.size());
    }

    private Map<String, Object> brief(Hero hero) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", hero.getName());
        map.put("title", hero.getTitle());
        map.put("positions", hero.getPositions());
        map.put("tags", hero.getTags());
        map.put("difficulty", hero.getDifficulty());
        map.put("blurb", hero.getBlurb());
        return map;
    }

    private Map<String, Object> parseArgs(String json) {
        Map<String, Object> args = new LinkedHashMap<>();
        if (json == null || json.isBlank()) {
            return args;
        }
        try {
            JsonNode node = mapper.readTree(json);
            node.fields().forEachRemaining(entry -> args.put(entry.getKey(), mapper.convertValue(entry.getValue(), Object.class)));
        } catch (JsonProcessingException e) {
            log.warn("工具参数不是合法 JSON：{}", json);
        }
        return args;
    }

    private String str(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private String error(String message) {
        return toJson(Map.of("error", message));
    }

    private String toJson(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return "{\"error\":\"结果序列化失败\"}";
        }
    }
}
