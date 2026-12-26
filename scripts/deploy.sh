#!/usr/bin/env bash
set -euo pipefail

IMAGE_NAME="${1:?Usage: deploy.sh <image-name>}"
ENV_FILE="/home/ubuntu/app/.env"
NGINX_INC="/etc/nginx/conf.d/service-url.inc"

if [ ! -f "${ENV_FILE}" ]; then
  echo "[ERROR] 환경변수 파일이 없습니다: ${ENV_FILE}"
  exit 1
fi

# 1. 현재 실행 중인 컨테이너(Blue/Green) 판별
if docker ps --format '{{.Names}}' | grep -qx "blog-blue"; then
  ACTIVE_COLOR="blue"
  IDLE_COLOR="green"
  IDLE_PORT=8082
else
  ACTIVE_COLOR="green"
  IDLE_COLOR="blue"
  IDLE_PORT=8081
fi

IDLE_CONTAINER="blog-${IDLE_COLOR}"
ACTIVE_CONTAINER="blog-${ACTIVE_COLOR}"

echo "=========================================="
echo "[DEPLOY] Active: ${ACTIVE_CONTAINER} -> Target: ${IDLE_CONTAINER} (port ${IDLE_PORT})"
echo "[DEPLOY] Image : ${IMAGE_NAME}"
echo "=========================================="

# 2. 최신 Docker 이미지 Pull 및 대기 컨테이너 기동
# 127.0.0.1 바인딩으로 외부 직접 접근을 막고 호스트 Nginx 리버스 프록시 경유만 허용
docker pull "${IMAGE_NAME}"
docker rm -f "${IDLE_CONTAINER}" >/dev/null 2>&1 || true

docker run -d \
  --name "${IDLE_CONTAINER}" \
  --restart unless-stopped \
  -p "127.0.0.1:${IDLE_PORT}:8000" \
  --env-file "${ENV_FILE}" \
  "${IMAGE_NAME}"

# 3. Actuator 헬스체크 (최대 60초 대기, 실패 시 기존 컨테이너 유지 및 롤백)
echo "[HEALTH] http://127.0.0.1:${IDLE_PORT}/actuator/health 확인 중..."
HEALTH_OK=false
for i in $(seq 1 20); do
  if curl -sf "http://127.0.0.1:${IDLE_PORT}/actuator/health" | grep -q '"status":"UP"'; then
    HEALTH_OK=true
    echo "[HEALTH] ${IDLE_CONTAINER} 정상 기동 확인 (${i}회차)"
    break
  fi
  echo "[HEALTH] 대기 중... (${i}/20)"
  sleep 3
done

if [ "${HEALTH_OK}" != "true" ]; then
  echo "[ERROR] ${IDLE_CONTAINER} 헬스체크 실패! 핵심 에러 요약 (ERROR / Caused by):"
  docker logs "${IDLE_CONTAINER}" 2>&1 | grep -E "ERROR|Caused by:|Exception" | tail -n 30 || true
  echo "[ERROR] 최근 컨테이너 로그 120줄:"
  docker logs --tail 120 "${IDLE_CONTAINER}" || true
  docker rm -f "${IDLE_CONTAINER}" >/dev/null 2>&1 || true
  echo "[ROLLBACK] 기존 ${ACTIVE_CONTAINER} 유지 상태로 배포를 중단합니다."
  exit 1
fi

# 4. Nginx 트래픽 무중단 스위칭 (0초 리로드)
echo "[NGINX] 트래픽을 127.0.0.1:${IDLE_PORT}로 전환합니다."
echo "set \$service_url http://127.0.0.1:${IDLE_PORT};" | sudo tee "${NGINX_INC}" >/dev/null
sudo nginx -t
sudo nginx -s reload

# 5. 기존 컨테이너 Graceful Shutdown 및 미사용 구 이미지 정리
if docker ps -a --format '{{.Names}}' | grep -qx "${ACTIVE_CONTAINER}"; then
  echo "[STOP] 기존 ${ACTIVE_CONTAINER} 정상 종료 중 (Graceful Shutdown)..."
  docker stop -t 30 "${ACTIVE_CONTAINER}" >/dev/null
  docker rm "${ACTIVE_CONTAINER}" >/dev/null
fi

docker image prune -f >/dev/null 2>&1 || true
echo "[SUCCESS] 무중단 배포 완료! 현재 활성 서비스: ${IDLE_CONTAINER} (127.0.0.1:${IDLE_PORT})"
