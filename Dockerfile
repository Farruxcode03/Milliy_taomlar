FROM eclipse-temurin:21-jdk-jammy

WORKDIR /app

COPY Main.java index.html postgresql-42.7.4.jar ./

RUN mkdir -p out && javac -encoding UTF-8 -cp postgresql-42.7.4.jar -d out Main.java

EXPOSE 8080

CMD ["java", "-cp", "out:postgresql-42.7.4.jar", "Main"]
