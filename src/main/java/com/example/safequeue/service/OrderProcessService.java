package com.example.safequeue.service;

import com.example.safequeue.model.Task;
import com.example.safequeue.model.TaskResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Random;

/**
 * 订单处理服务
 @author lk
 @create 2026/02/13-20:31
 */
@Slf4j
@Service
public class OrderProcessService {

    private final Random random = new Random();

    /**
     * 处理订单任务
     */
    public TaskResult processOrder(Task task) {
        long startTime = System.currentTimeMillis();

        try {
            log.info("处理订单任务: taskId={}, data={}", task.getTaskId(), task.getData());

            //模拟订单处理逻辑
            String orderId = (String) task.getData().get("orderId");
            Double amount = (Double) task.getData().get("amount");

            log.info("订单处理中: orderId={}, amount={}", orderId, amount);

            //模拟处理耗时
            Thread.sleep(random.nextInt(2000) + 500);

            //模拟10%的失败率
            if (random.nextInt(10) == 0) {
                throw new RuntimeException("订单处理失败: 支付网关超时");
            }

            log.info("订单处理完成: orderId={}", orderId);

            long processingTime = System.currentTimeMillis() - startTime;

            return TaskResult.builder()
                    .success(true)
                    .taskId(task.getTaskId())
                    .taskType(task.getTaskType())
                    .message("订单处理成功")
                    .processingTime(processingTime)
                    .resultData("订单号: " + orderId)
                    .timestamp(System.currentTimeMillis())
                    .build();

        } catch (Exception e) {
            log.error("订单处理异常: taskId={}", task.getTaskId(), e);

            return TaskResult.builder()
                    .success(false)
                    .taskId(task.getTaskId())
                    .taskType(task.getTaskType())
                    .message(e.getMessage())
                    .processingTime(System.currentTimeMillis() - startTime)
                    .timestamp(System.currentTimeMillis())
                    .build();
        }
    }
}
