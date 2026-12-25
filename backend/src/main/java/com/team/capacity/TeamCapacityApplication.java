package com.team.capacity;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 团队开发任务与产能管理系统启动类。
 */
@EnableScheduling
@SpringBootApplication
public class TeamCapacityApplication {

    public static void main(String[] args) {
        SpringApplication.run(TeamCapacityApplication.class, args);
    }
}
