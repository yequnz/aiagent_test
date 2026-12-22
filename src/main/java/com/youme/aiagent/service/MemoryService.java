package com.youme.aiagent.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.youme.aiagent.config.ArkProperties;
import com.youme.aiagent.dto.ChatMessage;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 记忆分两层，落盘都在 data/memory：
 *
 *  1) 用户档案（跨对话）—— data/memory/_profile.json，只有一份。
 *     称呼 / 所在地 / 喜好 / 职业 / 身份这类「关于这个人」的事实放这里，
 *     所以新建对话也认得出你。
 *  2) 会话上下文（单对话）—— data/memory/{sessionId}.json。
 *     最近几轮 turns + 超出窗口压成的 notes，只在这个对话里有效。
 *
 * 事实抽取用规则，不再多调一次模型——省 token，也方便你直接改正则。
 */
@Service
public class MemoryService {

    private static final Logger log = LoggerFactory.getLogger(MemoryService.class);
    private static final int MAX_NOTES = 10;

    /** 用户档案文件名，跟会话文件放同一个目录 */
    private static final String PROFILE_FILE = "_profile.json";

    /** 句子里出现这些词就当成提问，不做事实抽取 */
    private static final List<String> QUESTION_HINTS = List.of("？", "?", "什么", "谁", "哪", "吗", "多少", "怎么");

    /** 抽出来是这些词的属于问句残留 */
    private static final List<String> NOT_A_FACT = List.of("什么", "谁", "哪里", "哪儿", "啥", "哪个", "怎么");

    private static final List<Rule> RULES = List.of(
            new Rule("称呼", "我(?:的名字)?叫\\s*(?![你他她它您])\\s*([^\\s，,。！!？?]{1,12})"),
            new Rule("所在地", "我(?:住在|家在|来自|在)\\s*([^\\s，,。！!？?]{1,12}?)(?:工作|上班|读书|上学|住|$|[，,。])"),
            new Rule("喜好", "我(?:很|最|特别)?喜欢\\s*([^\\s，,。！!？?]{1,20})"),
            // 「我爱吃火锅」「我爱喝拿铁」这类不带「喜欢」的说法
            new Rule("喜好", "我(?:爱|最爱)(吃|喝|看|玩|听)\\s*([^\\s，,。！!？?]{1,16})"),
            new Rule("职业", "我(?:的)?(?:工作|职业)是\\s*([^\\s，,。！!？?]{1,20})"),
            new Rule("身份", "我是\\s*(?:一名|一个|个)?\\s*([^\\s，,。！!？?]{0,18}?(?:工程师|老师|学生|经理|设计师|程序员|医生|律师))")
    );

    private final ArkProperties props;
    private final ObjectMapper mapper;

    /** 会话上下文：只放 turns / notes，按需加载 */
    private final Map<String, Memory> sessions = new ConcurrentHashMap<>();

    /** 跨对话的用户档案：整个进程就这一份 */
    private final Map<String, String> profileFacts = new LinkedHashMap<>();

    public MemoryService(ArkProperties props, ObjectMapper mapper) {
        this.props = props;
        this.mapper = mapper;
    }

    private record Rule(String label, Pattern pattern) {
        Rule(String label, String regex) {
            this(label, Pattern.compile(regex));
        }
    }

    // ---------------------------------------------------------------- 启动装载

    @PostConstruct
    public void init() {
        loadProfile();
        migrateSessionFacts();
        log.info("用户档案载入完成，跨对话事实 {} 条", profileFacts.size());
    }

    private synchronized void loadProfile() {
        Path file = profileFile();
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            Map<String, String> saved = mapper.readValue(
                    file.toFile(), new TypeReference<LinkedHashMap<String, String>>() {
                    });
            profileFacts.clear();
            profileFacts.putAll(saved);
        } catch (IOException e) {
            log.warn("读取用户档案失败（{}），本次从空档案开始", e.getMessage());
        }
    }

    /**
     * 老版本把事实存在各个会话文件里，这里一次性搬到用户档案，
     * 搬完把会话文件里的事实清掉，避免同一件事存两份。
     */
    private synchronized void migrateSessionFacts() {
        Path dir = Path.of(props.getMemoryDir());
        if (!Files.isDirectory(dir)) {
            return;
        }
        int moved = 0;
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.toList()) {
                String name = file.getFileName().toString();
                if (!name.endsWith(".json") || name.equals(PROFILE_FILE)) {
                    continue;
                }
                Memory memory;
                try {
                    memory = mapper.readValue(file.toFile(), Memory.class);
                } catch (IOException e) {
                    continue;
                }
                if (memory.getFacts() == null || memory.getFacts().isEmpty()) {
                    continue;
                }
                memory.getFacts().forEach(profileFacts::putIfAbsent);
                memory.getFacts().clear();
                moved++;
                write(memory, file);
            }
        } catch (IOException e) {
            log.warn("迁移旧会话事实失败：{}", e.getMessage());
        }
        if (moved > 0) {
            saveProfile();
            log.info("已把 {} 个旧会话里的事实迁到用户档案", moved);
        }
    }

    // ---------------------------------------------------------------- 读写

    public Memory get(String sessionId) {
        String key = normalize(sessionId);
        return sessions.computeIfAbsent(key, this::load);
    }

    /** 跨对话的长期事实（sessionId 只为兼容调用方，事实本身是全局一份） */
    public Map<String, String> facts(String sessionId) {
        return new LinkedHashMap<>(profileFacts);
    }

    public void remember(String sessionId, String label, String value) {
        profileFacts.put(label.trim(), value.trim());
        saveProfile();
    }

    /** 忘掉跨对话的长期记忆 */
    public void clearFacts() {
        profileFacts.clear();
        try {
            Files.deleteIfExists(profileFile());
        } catch (IOException e) {
            log.warn("删除用户档案失败：{}", e.getMessage());
        }
    }

    /** 清空某个对话的上下文（turns / notes），不动用户档案 */
    public void clear(String sessionId) {
        String key = normalize(sessionId);
        sessions.remove(key);
        try {
            Files.deleteIfExists(fileOf(key));
        } catch (IOException e) {
            log.warn("删除会话文件失败：{}", e.getMessage());
        }
    }

    private Memory load(String key) {
        Path file = fileOf(key);
        if (!Files.isRegularFile(file)) {
            return new Memory(key);
        }
        try {
            Memory memory = mapper.readValue(file.toFile(), Memory.class);
            memory.setSessionId(key);
            return memory;
        } catch (IOException e) {
            log.warn("读取会话 {} 失败（{}），本次从空上下文开始", file, e.getMessage());
            return new Memory(key);
        }
    }

    private void save(Memory memory) {
        write(memory, fileOf(memory.getSessionId()));
    }

    private void write(Memory memory, Path file) {
        try {
            Files.createDirectories(file.getParent());
            // 先写临时文件再替换，避免写一半把历史记忆弄坏
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            mapper.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(), memory);
            Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.warn("保存会话 {} 失败：{}", file.getFileName(), e.getMessage());
        }
    }

    private synchronized void saveProfile() {
        Path file = profileFile();
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            mapper.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(), profileFacts);
            Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            log.warn("保存用户档案失败：{}", e.getMessage());
        }
    }

    private Path profileFile() {
        return Path.of(props.getMemoryDir(), PROFILE_FILE);
    }

    private Path fileOf(String key) {
        return Path.of(props.getMemoryDir(), key + ".json");
    }

    /** 会话 id 只留安全字符，避免 ../ 之类的路径穿越 */
    private String normalize(String sessionId) {
        String raw = sessionId == null || sessionId.isBlank() ? "default" : sessionId;
        String safe = raw.replaceAll("[^a-zA-Z0-9_-]", "_");
        return safe.length() > 40 ? safe.substring(0, 40) : safe;
    }

    // ---------------------------------------------------------------- 上下文

    /** 拼出一次请求要发的 messages：system 里注入用户档案 + 本对话压缩记录，后面跟最近几轮对话 */
    public List<ChatMessage> context(Memory memory, String systemPrompt) {
        List<ChatMessage> messages = new ArrayList<>();
        messages.add(ChatMessage.system(systemPrompt(memory, systemPrompt)));
        for (Memory.Turn turn : memory.getTurns()) {
            messages.add(ChatMessage.user(turn.getUser()));
            if (turn.getAssistant() != null && !turn.getAssistant().isBlank()) {
                messages.add(ChatMessage.assistant(turn.getAssistant()));
            }
        }
        return messages;
    }

    private String systemPrompt(Memory memory, String base) {
        StringBuilder sb = new StringBuilder(base);
        if (!profileFacts.isEmpty()) {
            sb.append("\n\n关于用户的已知信息（跨对话长期记忆）：")
                    .append("只在和当前问题相关时才引用，比如问「我喜欢吃什么」就答喜好；")
                    .append("如果无关就不要提，不要为了显得记得而硬塞一句，也不要每段都提一次。");
            profileFacts.forEach((k, v) -> sb.append("\n- ").append(k).append("：").append(v));
        }
        if (!memory.getNotes().isEmpty()) {
            sb.append("\n\n本对话更早内容的压缩记录：");
            memory.getNotes().forEach(note -> sb.append("\n- ").append(note));
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- 写入一轮

    /** 记录一轮问答，顺带抽事实、滚动窗口，返回本次更新的记忆项 */
    public List<String> appendTurn(String sessionId, String userText, String assistantText) {
        Memory memory = get(sessionId);
        List<String> changed = extractFacts(userText);
        memory.getTurns().add(new Memory.Turn(userText, assistantText));

        while (memory.getTurns().size() > props.getMemoryRounds()) {
            Memory.Turn old = memory.getTurns().remove(0);
            memory.getNotes().add("问：" + clip(old.getUser()) + " → 答：" + clip(old.getAssistant()));
            while (memory.getNotes().size() > MAX_NOTES) {
                memory.getNotes().remove(0);
            }
        }
        save(memory);
        if (!changed.isEmpty()) {
            saveProfile();
        }
        return changed;
    }

    private List<String> extractFacts(String text) {
        List<String> changed = new ArrayList<>();
        if (text == null || QUESTION_HINTS.stream().anyMatch(text::contains)) {
            return changed;
        }
        for (Rule rule : RULES) {
            Matcher matcher = rule.pattern().matcher(text);
            if (!matcher.find()) {
                continue;
            }
            // 「喜好」的第二条规则有两个捕获组（吃/喝 + 东西），拼起来才是完整喜好
            String value = matcher.groupCount() >= 2
                    ? (matcher.group(1) + matcher.group(2)).trim()
                    : matcher.group(1).trim();
            if (value.isEmpty() || NOT_A_FACT.contains(value) || value.equals(profileFacts.get(rule.label()))) {
                continue;
            }
            profileFacts.put(rule.label(), value);
            changed.add(rule.label());
        }
        return changed;
    }

    private String clip(String text) {
        String value = text == null ? "" : text.replaceAll("\\s+", " ").trim();
        return value.length() <= 30 ? value : value.substring(0, 30) + "…";
    }
}
