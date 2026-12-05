FROM maven:3.9.9-eclipse-temurin-17
WORKDIR /seed
COPY demo/smart-postal-demo/pom.xml .
COPY demo/smart-postal-demo/src ./src
RUN mvn -B -ntp -Dmaven.repo.local=/compiler-cache -DskipTests compile && chmod -R a+rX /compiler-cache
ENV MAVEN_CONFIG=/tmp/.m2
ENTRYPOINT ["/bin/sh", "-euc", "cd /tmp; cp -R /input work; cd work; exec mvn -o -B -ntp -Duser.home=/tmp -Dmaven.repo.local=/compiler-cache -DskipTests compile"]
