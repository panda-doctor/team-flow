package com.teamflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 应用入口；启动时由 Flyway 自动执行 db/migration 下的迁移脚本。 */
@SpringBootApplication
@EnableScheduling
public class TeamFlowApplication {

    public static void main(String[] args) {
        SpringApplication.run(TeamFlowApplication.class, args);
    }
}
