package com.example.safequeue.service;

import com.example.safequeue.model.Task;
import com.example.safequeue.model.TaskResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Random;

/**
 * 邮件发送服务
 @author lk
 @create 2026/02/13-20:44
 */
@Slf4j
@Service
public class EmailSendService {

    private final Random random = new Random();

    /**
     * 发送邮件任务
     */
    public TaskResult sendEmail(Task task) {
        long startTime = System.currentTimeMillis();

        try {
            log.info("发送邮件任务: taskId={}, data={}", task.getTaskId(), task.getData());

            String to = (String) task.getData().get("to");
            String subject = (String) task.getData().get("subject");
            String content = (String) task.getData().get("content");

            log.info("发送邮件: to={}, subject={}", to, subject);

            //模拟发送耗时
            Thread.sleep(random.nextInt(1000) + 300);

            //模拟5%的失败率
            if (random.nextInt(20) == 0) {
                throw new RuntimeException("邮件发送失败: SMTP服务器连接超时");
            }

            log.info("邮件发送成功: to={}", to);

            long processingTime = System.currentTimeMillis() - startTime;

            return TaskResult.builder()
                    .success(true)
                    .taskId(task.getTaskId())
                    .taskType(task.getTaskType())
                    .message("邮件发送成功")
                    .processingTime(processingTime)
                    .resultData("收件人: " + to)
                    .timestamp(System.currentTimeMillis())
                    .build();
        } catch (Exception e) {
            log.error("邮件发送异常: taskId={}", task.getTaskId(), e);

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
