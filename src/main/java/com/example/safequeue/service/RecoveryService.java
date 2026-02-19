package com.example.safequeue.service;

import com.example.safequeue.model.Task;
import com.example.safequeue.queue.SafeQueue;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 任务恢复服务
 * 定期检查处理中队列，恢复超时任务
 @author lk
 @create 2026/02/13-20:44
 */
@Slf4j
@Service
public class RecoveryService {

    @Autowired
    private SafeQueue safeQueue;

    @Value("${safe-queue.recovery-enabled:true}")
    private boolean recoveryEnabled;

    @Value("${safe-queue.recovery-interval:60}")
    private long recoveryInterval;

    @Value("${safe-queue.task-timeout:300}")
    private long taskTimeout;

    private ScheduledExecutorService scheduler;
    private final AtomicBoolean running = new AtomicBoolean(false);

    @PostConstruct
    public void startRecovery() {
        if (!recoveryEnabled) {
            log.info("任务恢复服务已禁用");
            return;
        }

        scheduler = Executors.newSingleThreadScheduledExecutor();
        running.set(true);

        //定期执行恢复任务
        scheduler.scheduleWithFixedDelay(
                this::recoverTimeoutTasks,
                10, //初始延迟10秒
                recoveryInterval, //间隔时间
                TimeUnit.SECONDS
        );

        log.info("任务恢复服务已启动: 检查间隔={}秒， 超时时间={}秒", recoveryInterval, taskTimeout);

    }

    /**
     * 恢复超时任务
     */
    private void recoverTimeoutTasks() {
        if (!running.get()) {
            return;
        }

        log.info("开始检查超时任务...");

        try {
            //检查订单任务
            recoverTasksByType("order");

            //检查邮件任务
            recoverTasksByType("email");
        } catch (Exception e) {
            log.error("恢复超时任务异常", e);
        }
    }

    /**
     * 恢复指定类型的超时任务
     */
    private void recoverTasksByType(String taskType) {
        List<Task> processingTasks = safeQueue.getProcessingTasks(taskType);

        if (processingTasks.isEmpty()) {
            log.debug("没有需要恢复的任务: taskType={}", taskType);
            return;
        }

        log.info("检查处理中任务: taskType={}, count={}", taskType, processingTasks.size());

        int recoveredCount = 0;
        int failedCount = 0;

        for (Task task : processingTasks) {
            if (isTaskTimeout(task)) {
                //检查是否超过最大重试次数
                if (task.getRetryCount() >= task.getMaxRetry()) {
                    //移到失败队列
                    safeQueue.nackTask(task, "任务超时且已达最大重试次数");
                    failedCount++;
                    log.warn("超时任务已标记为失败: taskId={}, retryCount={}", task.getTaskId(), task.getRetryCount());
                } else {
                    //恢复任务
                    if (safeQueue.recoverTimeoutTask(task)) {
                        recoveredCount++;
                    }
                }
            }

            if (recoveredCount > 0 || failedCount > 0) {
                log.info("任务恢复完成: taskType={}, 恢复={}, 失败={}", taskType, recoveredCount, failedCount);
            }
        }
    }

    /**
     * 判断任务是否超时
     */
    private boolean isTaskTimeout(Task task) {
        if (task.getStartTime() == null) {
            return false;
        }

        Duration duration = Duration.between(task.getStartTime(), LocalDateTime.now());
        long seconds = duration.getSeconds();

        return seconds > taskTimeout;
    }

    @PreDestroy
    public void stopRecovery() {
        if (running.compareAndSet(true, false)) {
            log.info("正在停止任务恢复服务...");

            if (scheduler != null) {
                scheduler.shutdown();
                try {
                    if (!scheduler.awaitTermination(10, TimeUnit.SECONDS)) {
                        scheduler.shutdown();
                    }
                } catch (InterruptedException e) {
                    scheduler.shutdownNow();
                    Thread.currentThread().interrupt();
                }
            }
        }

        log.info("任务恢复服务已停止");
    }
}
