package com.youme.aiagent.dto;

import java.util.List;

/** 一条英雄记录，字段和 resources/heroes.json 一一对应。 */
public class Hero {

    private String id;
    private String name;
    private String en;
    private String title;
    private List<String> aliases;
    private List<String> positions;
    private List<String> tags;
    private String difficulty;
    private String blurb;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEn() {
        return en;
    }

    public void setEn(String en) {
        this.en = en;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public List<String> getAliases() {
        return aliases == null ? List.of() : aliases;
    }

    public void setAliases(List<String> aliases) {
        this.aliases = aliases;
    }

    public List<String> getPositions() {
        return positions == null ? List.of() : positions;
    }

    public void setPositions(List<String> positions) {
        this.positions = positions;
    }

    public List<String> getTags() {
        return tags == null ? List.of() : tags;
    }

    public void setTags(List<String> tags) {
        this.tags = tags;
    }

    public String getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(String difficulty) {
        this.difficulty = difficulty;
    }

    public String getBlurb() {
        return blurb == null ? "" : blurb;
    }

    public void setBlurb(String blurb) {
        this.blurb = blurb;
    }
}
