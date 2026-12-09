# ビルド用: JDKとMavenはこの段だけに入れる
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src src
RUN mvn -B -q package -DskipTests

# 実行用
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/Vortex-2.4-jar-with-dependencies.jar vortex.jar
# AutoModが読むリストと、アバターログの代替画像
COPY lists lists
COPY images images
# データベース（data/）、ログ（logs/）、アバターの控え（avatars/）が作業ディレクトリに作られる
VOLUME ["/app/data", "/app/logs", "/app/avatars"]
ENTRYPOINT ["java", "-jar", "vortex.jar"]
