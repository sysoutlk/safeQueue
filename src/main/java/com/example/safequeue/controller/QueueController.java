package com.example.safequeue.controller;

import com.example.safequeue.model.Task;
import com.example.safequeue.model.TaskStatus;
import com.example.safequeue.queue.SafeQueue;
import com.example.safequeue.queue.TaskProducer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 安全队列 Controller
 *
 @author lk
 @create 2026/02/13-20:44
 */
@Slf4j
@RestController
@RequestMapping("/api/queue")
public class QueueController {

    @Autowired
    private TaskProducer taskProducer;

    @Autowired
    private SafeQueue safeQueue;

    /**
     * 提交订单任务处理
     */
    @PostMapping("/order/submit")
    public ResponseEntity<Map<String, Object>> submitOrder(@RequestParam String orderId, @RequestParam Double amount) {
        Map<String, Object> data = new HashMap<>();
        data.put("orderId", orderId);
        data.put("amount", amount);

        Task task = Task.builder()
                .taskType("order")
                .data(data)
                .status(TaskStatus.PENDING)
                .priority(5)
                .createTime(LocalDateTime.now())
                .build();

        boolean success = taskProducer.submitTask(task);

        Map<String, Object> result = new HashMap<>();
        result.put("success", "success");
        result.put("taskId", task.getTaskId());
        result.put("message", "订单任务已提交");
        return ResponseEntity.ok(result);
    }

    /**
     * 提交邮件发送任务
     */
    @PostMapping("/email/submit")
    public ResponseEntity<Map<String, Object>> submitEmail(@RequestParam String to, @RequestParam String subject, @RequestParam String content) {
        Map<String, Object> data = new HashMap<>();
        data.put("to", to);
        data.put("subject", subject);
        data.put("content", content);

        Task task = Task.builder()
                .taskType("email")
                .data(data)
                .status(TaskStatus.PENDING)
                .priority(3)
                .createTime(LocalDateTime.now())
                .build();

        boolean success = taskProducer.submitTask(task);

        Map<String, Object> result = new HashMap<>();
        result.put("success", "success");
        result.put("taskId", task.getTaskId());
        result.put("message", "邮件任务已提交");
        return ResponseEntity.ok(result);
    }

    /**
     * 批量提交订单任务
     */
    @PostMapping("/order/batch")
    public ResponseEntity<Map<String, Object>> batchSubmitOrders(@RequestParam(defaultValue = "10") int count) {
        Task[] tasks = new Task[count];
        Map<String, Object> data = new HashMap<>();
        for (int i = 0; i < count; i++) {
            data.clear();
            data.put("orderId", "ORD" + (i + 1));
            data.put("amount", (i + 1) * 10.0);
            tasks[i] = Task.builder()
                    .taskType("order")
                    .data(data)
                    .status(TaskStatus.PENDING)
                    .priority(5)
                    .createTime(LocalDateTime.now())
                    .build();
        }

        int successCount = taskProducer.submitTasks(tasks);

        Map<String, Object> result = new HashMap<>();
        result.put("success", successCount > 0);
        result.put("total", count);
        result.put("successCount", successCount);
        result.put("message", "批量提交完成");
        return ResponseEntity.ok(result);
    }

    /**
     * 查询队列状态
     */
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getQueueStatus(@RequestParam String taskType) {
        Long pendingSize = safeQueue.getPendingQueueSize(taskType);
        Long processingSize = safeQueue.getProcessingQueueSize(taskType);
        Long failedSize = safeQueue.getFailedQueueSize(taskType);

        Map<String, Object> status = new HashMap<>();
        status.put("taskType", taskType);
        status.put("pendingCount", pendingSize);
        status.put("processingCount", processingSize);
        status.put("failedCount", failedSize);
        status.put("totalCount", pendingSize + processingSize + failedSize);

        return ResponseEntity.ok(status);
    }

    /**
     * 清空队列
     */
    @DeleteMapping("/clear")
    public ResponseEntity<Map<String, Object>> clearQueue(@RequestParam String taskType, @RequestParam String queueType) {
        safeQueue.clearQueue(taskType, queueType);

        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("taskType", taskType);
        result.put("queueType", queueType);
        result.put("message", "队列已清空");
        return ResponseEntity.ok(result);
    }

    /**
     * 提交任务(通用)
     */
    @PostMapping("/submit")
    public ResponseEntity<Map<String, Object>> submitTask(@RequestBody Task task) {
        boolean success = taskProducer.submitTask(task);

        Map<String, Object> result = new HashMap<>();
        result.put("success", success);
        result.put("taskId", task.getTaskId());
        result.put("taskType", task.getTaskType());
        result.put("message", success ? "任务已提交" : "提交失败");
        return ResponseEntity.ok(result);
    }
}
