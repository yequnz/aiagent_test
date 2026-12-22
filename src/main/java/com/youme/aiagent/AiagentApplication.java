package com.youme.aiagent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 入口：会查资料的对话助手（火山方舟 + 工具调用 + 简单记忆）。
 *
 * 所有配置都在 src/main/resources/application.yml 的 ark.* 下，
 * 由 @ConfigurationProperties 自动绑定，不需要额外的配置文件加载器。
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class AiagentApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiagentApplication.class, args);
    }
}
