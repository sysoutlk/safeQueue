package com.example.safequeue.queue;

import com.example.safequeue.model.Task;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 任务生产者
 @author lk
 @create 2026/02/13-21:15
 */
@Slf4j
@Service
public class TaskProducer {

    @Autowired
    private SafeQueue safeQueue;

    /**
     * 提交任务
     */
    public boolean submitTask(Task task) {
        log.info("提交任务: taskId={}, taskType={}", task.getTaskId(), task.getTaskType());
        return safeQueue.pushTask(task);
    }

    /**
     * 批量提交任务
     */
    public int submitTasks(Task... tasks) {
        int successCount = 0;
        for (Task task : tasks) {
            if (submitTask(task)) {
                successCount++;
            }
        }
        log.info("批量提交任务完成: 总数={}, 成功={}", tasks.length, successCount);
        return successCount;
    }
}
