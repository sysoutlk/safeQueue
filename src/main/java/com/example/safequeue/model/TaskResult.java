package com.example.safequeue.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 任务处理结果
 @author lk
 @create 2026/02/13-20:30
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskResult {

    /**
     * 是否成功
     */
    private Boolean success;

    /**
     * 任务ID
     */
    private String taskId;

    /**
     * 任务类型
     */
    private String taskType;

    /**
     * 消息
     */
    private String message;

    /**
     * 处理时间(毫秒)
     */
    private Long processingTime;

    /**
     * 结果数据
     */
    private Object resultData;

    /**
     * 时间戳
     */
    private Long timestamp;
}
