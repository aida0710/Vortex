# ビルド用: JDKとMavenはこの段だけに入れる
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
RUN mvn -B -q package -DskipTests

# 設定画面（React）のビルド用
FROM node:24-slim AS web
WORKDIR /web
COPY web/package.json web/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY web .
RUN npm run build

# 実行用
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/Vortex-2.4-jar-with-dependencies.jar vortex.jar
# AutoModが読むリストと、アバターログの代替画像
COPY lists lists
COPY images images
# Webの設定画面のファイル（web.enabled が true のときに配信される）
COPY --from=web /web/dist web/dist
# データベース（data/）、ログ（logs/）、アバターの控え（avatars/）が作業ディレクトリに作られる
VOLUME ["/app/data", "/app/logs", "/app/avatars"]
ENTRYPOINT ["java", "-jar", "vortex.jar"]
