# The image of a deployable, core-app or bff-app (TECHNOLOGY-013). It holds no configuration and no secret: both come
# from the environment at the start (TECHNOLOGY-021). For the core, from the repository root:
#   ./backend/gradlew -p backend :apps:core-app:bootJar
#   docker build -f backend/apps/Dockerfile -t core backend/apps/core-app/build/libs
FROM eclipse-temurin@sha256:daac5882d913911e9e6a8636545b89fa774963a97a2f18f57825d288246ff15a
# 25-jre
COPY *-SNAPSHOT.jar /app/app.jar
# Any user without rights; a number, so that Kubernetes can check it is not root.
USER 10001
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
