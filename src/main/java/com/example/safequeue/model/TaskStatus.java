package com.example.safequeue.model;

/**
 * 任务状态枚举
 @author lk
 @create 2026/02/13-20:30
 */
public enum TaskStatus {

    /**
     * 待处理
     */
    PENDING("待处理"),

    /**
     * 处理中
     */
    PROCESSING("处理中"),

    /**
     * 已完成
     */
    COMPLETED("已完成"),

    /**
     * 失败
     */
    FAILED("失败"),

    /**
     * 已取消
     */
    CANCELLED("已取消");

    private final String description;

    TaskStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
