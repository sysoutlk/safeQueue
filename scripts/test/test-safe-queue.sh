#!/bin/bash

echo "=========================================="
echo "安全队列测试（BRPOPLPUSH/RPOPLPUSH）"
echo "=========================================="

BASE_URL="http://localhost:9004/api/queue"

echo -e "\n【场景1: 基本任务提交】"
echo "----------------------------------------"

echo -e "\n1. 提交订单任务..."
curl -s -X POST "$BASE_URL/order/submit?orderId=ORD001&amount=99.9" | jq '.'

sleep 2

echo -e "\n2. 提交邮件任务..."
curl -s -X POST "$BASE_URL/email/submit?to=user@example.com&subject=测试邮件&content=这是一封测试邮件" | jq '.'

sleep 2

echo -e "\n3. 查询队列状态..."
echo "订单队列:"
curl -s -X GET "$BASE_URL/status?taskType=order" | jq '.'
echo "邮件队列:"
curl -s -X GET "$BASE_URL/status?taskType=email" | jq '.'

echo -e "\n【场景2: 批量任务提交】"
echo "----------------------------------------"

echo -e "\n4. 批量提交20个订单任务..."
curl -s -X POST "$BASE_URL/order/batch?count=20" | jq '.'

echo -e "\n5. 等待5秒后查询队列状态..."
sleep 5
curl -s -X GET "$BASE_URL/status?taskType=order" | jq '.'

echo -e "\n【场景3: 压力测试】"
echo "----------------------------------------"

echo -e "\n6. 并发提交100个任务..."
START_TIME=$(date +%s)

for i in {1..100}; do
    (curl -s -X POST "$BASE_URL/order/submit?orderId=ORD$i&amount=$i.99" > /dev/null) &
done
wait

END_TIME=$(date +%s)
DURATION=$((END_TIME - START_TIME))
echo "  提交完成，耗时: ${DURATION}秒"

echo -e "\n7. 查询队列状态..."
curl -s -X GET "$BASE_URL/status?taskType=order" | jq '.'

echo -e "\n8. 等待10秒观察消费情况..."
sleep 10

echo -e "\n9. 再次查询队列状态..."
curl -s -X GET "$BASE_URL/status?taskType=order" | jq '.'

echo -e "\n【场景4: 失败任务观察】"
echo "----------------------------------------"

echo -e "\n10. 由于有10%失败率，查看失败队列..."
sleep 5
curl -s -X GET "$BASE_URL/status?taskType=order" | jq '.failedCount'

echo -e "\n11. 查看处理中队列（观察BRPOPLPUSH的效果）..."
curl -s -X GET "$BASE_URL/status?taskType=order" | jq '.processingCount'

echo -e "\n【场景5: 队列管理】"
echo "----------------------------------------"

echo -e "\n12. 清空失败队列..."
curl -s -X DELETE "$BASE_URL/clear?taskType=order&queueType=failed" | jq '.'

echo -e "\n13. 验证清空结果..."
curl -s -X GET "$BASE_URL/status?taskType=order" | jq '.'

echo -e "\n=========================================="
echo "测试完成!"
echo "提示: 观察应用日志可以看到:"
echo "  - BRPOPLPUSH 安全弹出任务"
echo "  - ACK 确认完成"
echo "  - NACK 失败重试"
echo "  - 恢复服务定期检查超时任务"
echo "=========================================="