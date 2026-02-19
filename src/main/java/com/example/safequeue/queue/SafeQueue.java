package com.example.safequeue.queue;

import com.example.safequeue.model.Task;
import com.example.safequeue.model.TaskStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 安全队列核心实现
 * 使用BRPOPLPUSH/RPOPLPUSH 保证消息不丢失
 @author lk
 @create 2026/02/13-21:15
 */
@Slf4j
@Component
public class SafeQueue {

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${safe-queue.pending-queue-prefix:queue:pending:}")
    private String pendingQueuePrefix;

    @Value("${safe-queue.processing-queue-prefix:queue:processing:}")
    private String processingQueuePrefix;

    @Value("${safe-queue.failed-queue-prefix:queue:failed:}")
    private String failedQueuePrefix;

    @Value("${safe-queue.block-timeout:5}")
    private Long blockTimeout;

    @Value("${safe-queue.max-retry:3}")
    private int maxRetry;

    /**
     * 获取处理队列名称
     */
    private String getPendingQueueKey(String taskType) {
        return pendingQueuePrefix + taskType;
    }

    /**
     * 获取处理中队列名称
     */
    private String getProcessingQueueKey(String taskType) {
        return processingQueuePrefix + taskType;
    }

    /**
     * 获取失败队列名称
     */
    private String getFailedQueueKey(String taskType) {
        return failedQueuePrefix + taskType;
    }

    /**
     * 推送任务到待处理队列
     * @param task 任务对象
     * @return 是否成功
     */
    public boolean pushTask(Task task) {
        if (task.getTaskId() == null) {
            task.setTaskId(UUID.randomUUID().toString());
        }
        if (task.getCreateTime() == null) {
            task.setCreateTime(LocalDateTime.now());
        }
        if (task.getStatus() == null) {
            task.setStatus(TaskStatus.PENDING);
        }
        if (task.getRetryCount() == null) {
            task.setRetryCount(0);
        }
        if (task.getMaxRetry() == null) {
            task.setMaxRetry(maxRetry);
        }

        String queueKey = getPendingQueueKey(task.getTaskType());

        try {
            String taskJson = objectMapper.writeValueAsString(task);

            //LPUSH: 从左侧推入待处理队列
            Long result = redisTemplate.opsForList().leftPush(queueKey, taskJson);

            log.info("任务已推送到待处理队列: taskId={}, taskType={}, queue={}", task.getTaskId(), task.getTaskType(), queueKey);

            return result != null && result > 0;

        } catch (Exception e) {
            log.error("推送任务失败: taskId={}, taskType={}", task.getTaskId(), task.getTaskType(), e);
            return false;
        }
    }

    /**
     * 安全弹出任务(使用BRPOPLPUSH)
     * 关键：将任务从待处理队列原子性地移动到处理中队列
     *
     * @param taskType 任务类型
     * @return 任务对象，超时返回null
     */
    public Task popTaskSafe(String taskType) {
        String pendingQueue = getPendingQueueKey(taskType);
        String processingQueue = getProcessingQueueKey(taskType);

        try {
            //BRPOPLPUSH：阻塞式右弹出并左推入
            //从pendingQueue 右侧弹出，推入processingQueue左侧
            //这是一个原子操作，保证任务不会丢失
            Object result = redisTemplate.opsForList().rightPopAndLeftPush(pendingQueue, processingQueue, blockTimeout, TimeUnit.SECONDS);

            if (result == null) {
                log.debug("BRPOPLPUSH超时，无任务可处理: taskType={}, timeout={}s", taskType, blockTimeout);
                return null;
            }

            //反序列化任务
            Task task = objectMapper.readValue(result.toString(), Task.class);

            //更新任务状态
            task.setStatus(TaskStatus.PROCESSING);
            task.setStartTime(LocalDateTime.now());

            //更新处理中队列的任务状态
            String updateTaskJson = objectMapper.writeValueAsString(task);
            redisTemplate.opsForList().set(processingQueue, 0, updateTaskJson);

            log.info("安全弹出任务(BRPOPLPUSH) : taskId={}, taskType={}, from={}, to={}", task.getTaskId(), task.getTaskType(), pendingQueue, processingQueue);

            return task;

        } catch (Exception e) {
            log.error("BRPOPLPUSH弹出任务失败: taskType={}", taskType, e);
            return null;
        }
    }

    /**
     * 确认任务完成(ACK)
     * 从处理中队列移除任务
     *
     * @param task 任务对象
     * @return 是否成功
     */
    public boolean ackTask(Task task) {
        String processingQueue = getProcessingQueueKey(task.getTaskType());

        try {
            String taskJson = objectMapper.writeValueAsString(task);

            //从处理中队列移除任务
            Long removed = redisTemplate.opsForList().remove(processingQueue, 1, taskJson);

            if (removed != null && removed > 0) {
                log.info("任务已确认完成(ACK): taskId={}, taskType={}", task.getTaskId(), task.getTaskType());
                return true;
            } else {
                log.warn("任务ACK失败(任务不在处理中队列): taskId={}", task.getTaskId());
                return false;
            }

        } catch (Exception e) {
            log.error("任务ACK失败: taskId={}, taskType={}", task.getTaskId(), task.getTaskType(), e);
            return false;
        }
    }

    /**
     * 任务处理失败(NACK)
     * 根据重试次数决定重新入队或进入失败队列
     *
     * @param task 任务对象
     * @param errorMessage 错误信息
     * @return 是否处理成功
     */
    public boolean nackTask(Task task, String errorMessage) {
        String processingQueue = getProcessingQueueKey(task.getTaskType());

        try {
            //更新任务信息
            task.setRetryCount(task.getRetryCount() + 1);
            task.setErrorMessage(errorMessage);

            String taskJson = objectMapper.writeValueAsString(task);

            //从处理中队列移除
            redisTemplate.opsForList().remove(processingQueue, 1, taskJson);

            //判断是否需要重试
            if (task.getRetryCount() < task.getMaxRetry()) {
                //重新推入待处理队列
                task.setStatus(TaskStatus.PENDING);
                String retryTaskJson = objectMapper.writeValueAsString(task);

                String pendingQueue = getPendingQueueKey(task.getTaskType());
                redisTemplate.opsForList().leftPush(pendingQueue, retryTaskJson);

                log.warn("任务处理失败，重新入队: taskId={}, retryCount={}/{}, error={}", task.getTaskId(), task.getRetryCount(), task.getMaxRetry());

            } else {
                //超过重试次数，进入失败队列
                task.setStatus(TaskStatus.FAILED);
                task.setCompleteTime(LocalDateTime.now());
                String failedTaskJson = objectMapper.writeValueAsString(task);

                String failedQueue = getFailedQueueKey(task.getTaskType());
                redisTemplate.opsForList().leftPush(failedQueue, failedTaskJson);

                log.error("任务失败，已达最大重试次数: taskId={}, retryCount={}, error={}", task.getTaskId(), task.getRetryCount(), errorMessage);
            }

            return true;

        } catch (Exception e) {
            log.error("任务NACK失败: taskId={}, taskType={}", task.getTaskId(), task.getTaskType(), e);
            return false;
        }
    }

    /**
     * 获取待处理队列长度
     * @param taskType 任务类型
     * @return 队列长度
     */
    public Long getPendingQueueSize(String taskType) {
        String queueKey = getPendingQueueKey(taskType);
        Long size = redisTemplate.opsForList().size(queueKey);
        return size != null ? size : 0L;
    }

    /**
     * 获取处理中队列长度
     * @param taskType 任务类型
     * @return 队列长度
     */
    public Long getProcessingQueueSize(String taskType) {
        String queueKey = getProcessingQueueKey(taskType);
        Long size = redisTemplate.opsForList().size(queueKey);
        return size != null ? size : 0L;
    }

    /**
     * 获取失败队列长度
     * @param taskType 任务类型
     * @return 队列长度
     */
    public Long getFailedQueueSize(String taskType) {
        String queueKey = getFailedQueueKey(taskType);
        Long size = redisTemplate.opsForList().size(queueKey);
        return size != null ? size : 0L;
    }

    /**
     * 获取处理中队列的所有任务(用于恢复)
     * @param taskType 任务类型
     * @return 任务列表
     */
    public List<Task> getProcessingTasks(String taskType) {
        String queueKey = getProcessingQueueKey(taskType);
        List<Task> tasks = new ArrayList<>();

        try {
            List<Object> taskJsonList = redisTemplate.opsForList().range(queueKey, 0, -1);

            if (taskJsonList != null) {
                for (Object taskJosn : taskJsonList) {
                    Task task = objectMapper.readValue(taskJosn.toString(), Task.class);
                    tasks.add(task);
                }
            }
        } catch (Exception e) {
            log.error("获取处理中任务失败: taskType={}", taskType, e);
        }

        return tasks;
    }

    /**
     * 恢复超时任务
     * 将超时的任务从处理中队列移回待处理队列
     *
     * @param task 超时任务
     * @return 是否成功
     */
    public boolean recoverTimeoutTask(Task task) {
        String processingQueue = getProcessingQueueKey(task.getTaskType());
        String pendingQueue = getPendingQueueKey(task.getTaskType());

        try {
            String taskJson = objectMapper.writeValueAsString(task);

            //从处理中队列移除
            Long removed = redisTemplate.opsForList().remove(processingQueue, 1, taskJson);

            if (removed != null && removed > 0) {
                //更新任务状态
                task.setStatus(TaskStatus.PENDING);
                task.setRetryCount(task.getRetryCount() + 1);
                task.setErrorMessage("任务超时，已恢复");

                String recoverdTaskJson = objectMapper.writeValueAsString(task);

                //推回待处理队列
                redisTemplate.opsForList().leftPush(pendingQueue, recoverdTaskJson);

                log.info("超时任务已恢复: taskId={}, taskType={}", task.getTaskId(), task.getTaskType());

                return true;
            }

        } catch (Exception e) {
            log.error("恢复超时任务失败: taskId={}", task.getTaskId(), e);
        }

        return false;
    }

    /**
     * 清空队列
     * @param taskType 任务类型
     * @param queueType 队列类型
     */
    public void clearQueue(String taskType, String queueType) {
        String queueKey;
        switch (queueType) {
            case "pending":
                queueKey = getPendingQueueKey(taskType);
                break;
            case "processing":
                queueKey = getProcessingQueueKey(taskType);
                break;
            case "faied":
                queueKey = getFailedQueueKey(taskType);
                break;
            default:
                queueKey = null;
        }

        if (queueKey != null) {
            redisTemplate.delete(queueKey);
            log.info("队列已清空: taskType={}, queueType={}", taskType, queueType);
        }
    }
}
