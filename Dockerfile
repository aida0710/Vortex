# ビルド用: JDKとMavenはこの段だけに入れる
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
# 依存の取得を、ソースの変更と別の層にする（ソースだけ変えたときに取得し直さない）。
# プラグインは、短い名前（dependency:）でなく完全な名前で指定する。短い名前は、全部の取得先に名前の一覧を
# 問い合わせて解決するので、取得先の1つの応答が遅いと時間切れで失敗する
RUN mvn -B -q -Dmaven.wagon.http.retryHandler.count=3 org.apache.maven.plugins:maven-dependency-plugin:3.8.1:go-offline
COPY src src
RUN mvn -B -q -Dmaven.wagon.http.retryHandler.count=3 package -DskipTests

# 設定画面（React）のビルド用
FROM node:24-slim AS web
WORKDIR /web
COPY web/package.json web/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY web .
RUN npm run build

# ドキュメントのサイト（VitePress）のビルド用
FROM node:24-slim AS docs
WORKDIR /docs
COPY docs/package.json docs/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY docs .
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
# ドキュメントのサイト。設定画面と同じHTTPサーバーが /docs/ で配る
COPY --from=docs /docs/.vitepress/dist web/dist/docs
# データベース（data/）、ログ（logs/）、アバターの控え（avatars/）が作業ディレクトリに作られる
VOLUME ["/app/data", "/app/logs", "/app/avatars"]
ENTRYPOINT ["java", "-jar", "vortex.jar"]
