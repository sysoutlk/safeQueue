package com.example.safequeue;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class SafeQueueApplication {

    public static void main(String[] args) {
        SpringApplication.run(SafeQueueApplication.class, args);
        System.out.println("\n================================");
        System.out.println("  安全队列系统已启动");
        System.out.println("  访问: http://localhost:9004");
        System.out.println("  消费者已自动启动");
        System.out.println("  恢复服务已启动");
        System.out.println("=================================\n");
    }

}
