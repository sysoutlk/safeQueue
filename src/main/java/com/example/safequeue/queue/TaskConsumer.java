package com.example.safequeue.queue;

import com.example.safequeue.model.Task;
import com.example.safequeue.model.TaskResult;
import com.example.safequeue.service.EmailSendService;
import com.example.safequeue.service.OrderProcessService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 任务消费者
 @author lk
 @create 2026/02/13-21:15
 */
@Slf4j
@Component
public class TaskConsumer {

    @Autowired
    private SafeQueue safeQueue;

    @Autowired
    private OrderProcessService orderProcessService;

    @Autowired
    private EmailSendService emailSendService;

    @Value("${safe-queue.consumer-threads:3}")
    private int consumerThreads;

    @Value("${safe-queue.consumer-enabled:true}")
    private boolean consumerEnabled;

    private ExecutorService executorService;
    private final AtomicBoolean running = new AtomicBoolean(false);

    @PostConstruct
    public void startConsume() {
        if (!consumerEnabled) {
            log.info("任务消费者已禁用");
            return;
        }

        executorService = Executors.newFixedThreadPool(consumerThreads);
        running.set(true);

        //启用订单处理消费者
        for (int i = 0; i < consumerThreads; i++) {
            final int threadId = i + 1;
            executorService.submit(() -> consumerOrderTasks(threadId));
        }

        //启用邮件发送消费者
        for (int i = 0; i < consumerThreads; i++) {
            final int threadId = i + 1;
            executorService.submit(() -> consumerEmailTasks(threadId));
        }

        log.info("任务消费者已启动: 线程数={} (订单) + {} (邮件)", consumerThreads, consumerThreads);
    }

    /**
     * 消费订单任务
     */
    private void consumerOrderTasks(int threadId) {
        log.info("订单任务消费者线程启动: threadId={}", threadId);

        while (running.get()) {
            Task task = null;
            try {
                //使用BRPOPLPUSH安全弹出任务
                task = safeQueue.popTaskSafe("order");

                if (task != null) {
                    log.info("[Order-Thread-{}] 开始处理任务: taskId={}", threadId, task.getTaskId());

                    //处理任务
                    TaskResult result = orderProcessService.processOrder(task);

                    if (result.getSuccess()) {
                        //任务成功,ACK
                        safeQueue.ackTask(task);
                        log.info("[Order-Thread-{}] 任务处理成功并ACK: taskId={}, time={}ms", threadId, task.getTaskId(), result.getProcessingTime());
                    } else {
                        //任务失败,NACK
                        safeQueue.nackTask(task, result.getMessage());
                        log.warn("[Order-Thread-{}] 任务处理失败并NACK: taskId={}, error={}", threadId, task.getTaskId(), result.getMessage());
                    }
                }

            } catch (Exception e) {
                log.error("[Order-Thread-{}] 任务处理异常", threadId, e);

                //异常情况下也要NACK
                if (task != null) {
                    safeQueue.nackTask(task, "处理异常: " + e.getMessage());
                }

                //短暂休眠避免快速重试
                sleep(1000);
            }
        }

        log.info("订单任务消费者线程停止: threadId={}", threadId);
    }

    /**
     * 消费邮件任务
     */
    private void consumerEmailTasks(int threadId) {
        log.info("邮件任务消费者线程启动: threadId={}", threadId);

        while (running.get()) {
            Task task = null;

            try {
                task = safeQueue.popTaskSafe("email");

                if (task != null) {
                    log.info("[Email-Thread-{}] 开始处理任务: taskId={}", threadId, task.getTaskId());

                    TaskResult result = emailSendService.sendEmail(task);

                    if (result.getSuccess()) {
                        safeQueue.ackTask(task);
                        log.info("[Email-Thread-{}] 任务处理成功并ACK: taskId={}, time={}ms", threadId, task.getTaskId(), result.getProcessingTime());
                    } else {
                        safeQueue.nackTask(task, result.getMessage());
                        log.warn("[Email-Thread-{}] 任务处理失败并NACK: taskId={}, error={}", threadId, task.getTaskId(), result.getMessage());
                    }
                }

            } catch (Exception e) {
                log.error("[Email-Thread-{}] 任务处理异常", threadId, e);

                if (task != null) {
                    safeQueue.nackTask(task, "处理异常: " + e.getMessage());
                }

                sleep(1000);
            }
        }

        log.info("邮件任务消费者线程停止: threadId={}", threadId);
    }


    /**
     * 线程休眠
     */
    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @PreDestroy
    public void stopConsume() {
        if (running.compareAndSet(true, false)) {
            log.info("正在停止任务消费者...");

            if (executorService != null) {
                executorService.shutdown();
                try {
                    if (!executorService.awaitTermination(10, TimeUnit.SECONDS)) ;

                } catch (InterruptedException e) {
                    executorService.shutdownNow();
                    Thread.currentThread().interrupt();
                }
            }
        }

        log.info("任务消费者已停止");
    }
}
