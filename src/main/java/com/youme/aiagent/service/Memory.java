package com.youme.aiagent.service;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 一个会话的记忆容器，直接对应磁盘上的 JSON 结构。
 * 三层：facts（长期）、turns（短期）、notes（超窗口的压缩记录）。
 */
public class Memory {

    private String sessionId;
    private Map<String, String> facts = new LinkedHashMap<>();
    private List<Turn> turns = new ArrayList<>();
    private List<String> notes = new ArrayList<>();

    public Memory() {
    }

    public Memory(String sessionId) {
        this.sessionId = sessionId;
    }

    /** 一轮问答 */
    public static class Turn {
        private String user;
        private String assistant;

        public Turn() {
        }

        public Turn(String user, String assistant) {
            this.user = user;
            this.assistant = assistant;
        }

        public String getUser() {
            return user;
        }

        public void setUser(String user) {
            this.user = user;
        }

        public String getAssistant() {
            return assistant;
        }

        public void setAssistant(String assistant) {
            this.assistant = assistant;
        }
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public Map<String, String> getFacts() {
        return facts;
    }

    public void setFacts(Map<String, String> facts) {
        this.facts = facts == null ? new LinkedHashMap<>() : facts;
    }

    public List<Turn> getTurns() {
        return turns;
    }

    public void setTurns(List<Turn> turns) {
        this.turns = turns == null ? new ArrayList<>() : turns;
    }

    public List<String> getNotes() {
        return notes;
    }

    public void setNotes(List<String> notes) {
        this.notes = notes == null ? new ArrayList<>() : notes;
    }

    @JsonIgnore
    public boolean isEmpty() {
        return facts.isEmpty() && turns.isEmpty() && notes.isEmpty();
    }
}
