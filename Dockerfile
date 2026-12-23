FROM eclipse-temurin:17-jre-alpine

# 로그 및 JPA Timestamp를 한국 시간(KST)으로 통일
RUN apk add --no-cache tzdata \
    && cp /usr/share/zoneinfo/Asia/Seoul /etc/localtime \
    && echo "Asia/Seoul" > /etc/timezone

# 최소 권한 실행을 위한 비루트 사용자 생성
RUN addgroup -S app && adduser -S app -G app

WORKDIR /app

ARG JAR_FILE=build/libs/my-blog-0.0.1-SNAPSHOT.jar
COPY ${JAR_FILE} /app/app.jar

RUN chown -R app:app /app
USER app

# 컨테이너 내부는 8000 고정, 호스트(EC2)에서 Blue(8081)/Green(8082) 포트로 매핑
EXPOSE 8000

# exec로 java를 PID 1로 올려야 docker stop(SIGTERM) 시 Graceful Shutdown이 동작함
ENTRYPOINT ["sh", "-c", "exec java ${JAVA_OPTS:--Xms256m -Xmx384m} -Dspring.profiles.active=prod -jar /app/app.jar"]
