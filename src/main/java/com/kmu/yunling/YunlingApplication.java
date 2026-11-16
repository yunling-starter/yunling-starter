package com.kmu.yunling;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 云岭智游启动类。
 *
 * 启动后访问：
 *   http://localhost:8080/api/health   健康检查
 *   http://localhost:8080/h2-console   H2 数据库控制台
 */
@SpringBootApplication
public class YunlingApplication {

    public static void main(String[] args) {
        SpringApplication.run(YunlingApplication.class, args);
        System.out.println();
        System.out.println("  云岭智游已启动 → http://localhost:8080/api/health");
        System.out.println("  H2 控制台     → http://localhost:8080/h2-console");
        System.out.println();
    }
}
