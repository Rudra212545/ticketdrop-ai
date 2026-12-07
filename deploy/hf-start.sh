#!/bin/sh
set -e

echo "Starting TicketDrop AI Backend Stack (Hugging Face Docker Space)..."

# 1. Start Core Service (:8081)
java -Xms256m -Xmx1024m -XX:+UseG1GC -jar /app/core-service.jar &
CORE_PID=$!

# 2. Start AI Service (:8083)
java -Xms128m -Xmx512m -XX:+UseG1GC -jar /app/ai-service.jar &
AI_PID=$!

# Wait briefly for core-service to bind :8081 before exposing gateway on :7860
echo "Waiting for core-service (:8081) to become healthy..."
for i in $(seq 1 60); do
  if wget -qO- http://127.0.0.1:8081/actuator/health >/dev/null 2>&1; then
    echo "core-service is UP!"
    break
  fi
  sleep 2
done

# 3. Start API Gateway on Hugging Face public port (:7860) in foreground
export PORT="${PORT:-7860}"
echo "Starting api-gateway on port ${PORT}..."
exec java -Xms128m -Xmx512m -XX:+UseG1GC -jar /app/api-gateway.jar
