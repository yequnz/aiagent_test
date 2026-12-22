package com.youme.aiagent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youme.aiagent.dto.Hero;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 英雄数据的内存索引：启动时一次性载入 heroes.json，查询全在内存里做。
 *
 * 数据坏了不抛异常打断启动，只记日志并降级成空列表——学习项目里能起来比严谨更重要。
 */
@Service
public class HeroService {

    private static final Logger log = LoggerFactory.getLogger(HeroService.class);
    private final List<Hero> heroes;

    public HeroService(ObjectMapper mapper) {
        this.heroes = load(mapper);
        log.info("英雄数据载入完成，共 {} 位", heroes.size());
    }

    private List<Hero> load(ObjectMapper mapper) {
        try (InputStream in = new ClassPathResource("heroes.json").getInputStream()) {
            JsonNode root = mapper.readTree(in);
            JsonNode list = root.path("heroes");
            if (!list.isArray() || list.isEmpty()) {
                log.warn("heroes.json 结构不对：需要 heroes 数组");
                return List.of();
            }
            List<Hero> result = new ArrayList<>();
            for (JsonNode node : list) {
                result.add(mapper.treeToValue(node, Hero.class));
            }
            return List.copyOf(result);
        } catch (IOException e) {
            log.error("载入 heroes.json 失败：{}", e.getMessage());
            return List.of();
        }
    }

    public List<Hero> all() {
        return heroes;
    }

    public int count() {
        return heroes.size();
    }

    /** 匹配打分：完全一致 100 > 前缀 80 > 包含 60；位置 40、类型 30，避免筛选词抢走结果。 */
    public int score(Hero hero, String keyword) {
        String kw = keyword.trim().toLowerCase(Locale.ROOT);
        if (kw.isEmpty()) {
            return 0;
        }
        int best = 0;
        List<String> candidates = new ArrayList<>();
        candidates.add(hero.getName());
        candidates.add(hero.getTitle());
        if (hero.getEn() != null) {
            candidates.add(hero.getEn());
        }
        candidates.addAll(hero.getAliases());
        for (String item : candidates) {
            String value = item.toLowerCase(Locale.ROOT);
            if (value.equals(kw)) {
                best = Math.max(best, 100);
            } else if (value.startsWith(kw)) {
                best = Math.max(best, 80);
            } else if (value.contains(kw)) {
                best = Math.max(best, 60);
            }
        }
        for (String pos : hero.getPositions()) {
            if (pos.toLowerCase(Locale.ROOT).contains(kw)) {
                best = Math.max(best, 40);
            }
        }
        for (String tag : hero.getTags()) {
            if (tag.toLowerCase(Locale.ROOT).contains(kw)) {
                best = Math.max(best, 30);
            }
        }
        return best;
    }

    public List<Hero> search(String keyword) {
        List<Hero> hits = new ArrayList<>();
        for (Hero hero : heroes) {
            if (score(hero, keyword) > 0) {
                hits.add(hero);
            }
        }
        hits.sort(Comparator.comparingInt((Hero h) -> -score(h, keyword)).thenComparing(Hero::getName));
        return hits;
    }

    /** 按位置/类型/难度筛选，参数为空表示不限制 */
    public List<Hero> filter(List<Hero> source, String pos, String tag, String diff) {
        List<Hero> result = new ArrayList<>();
        for (Hero hero : source) {
            if (pos != null && !pos.isBlank() && hero.getPositions().stream().noneMatch(p -> p.contains(pos))) {
                continue;
            }
            if (tag != null && !tag.isBlank() && hero.getTags().stream().noneMatch(t -> t.contains(tag))) {
                continue;
            }
            if (diff != null && !diff.isBlank() && !hero.getDifficulty().contains(diff)) {
                continue;
            }
            result.add(hero);
        }
        return result;
    }

    /** 查不到时给近似名：先看包含关系，再看编辑距离，最多 3 个 */
    public List<String> suggest(String keyword) {
        String kw = keyword.trim().toLowerCase(Locale.ROOT);
        if (kw.isEmpty()) {
            return List.of();
        }
        List<String> scored = new ArrayList<>();
        for (Hero hero : heroes) {
            List<String> candidates = new ArrayList<>();
            candidates.add(hero.getName());
            candidates.add(hero.getTitle());
            if (hero.getEn() != null) {
                candidates.add(hero.getEn());
            }
            candidates.addAll(hero.getAliases());
            for (String item : candidates) {
                String value = item.toLowerCase(Locale.ROOT);
                if (value.contains(kw) || kw.contains(value) || distance(value, kw) <= 2) {
                    scored.add(item);
                }
            }
        }
        return scored.stream().distinct().limit(3).toList();
    }

    /** 标准编辑距离，用来做“你是不是想找” */
    private int distance(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] temp = prev;
            prev = cur;
            cur = temp;
        }
        return prev[b.length()];
    }
}
