package com.smartmigrate.generation;

import java.io.IOException;
import java.nio.file.*;

public final class Scaffold {
    private Scaffold() {}

    public static final String POM = """
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              <modelVersion>4.0.0</modelVersion>
              <parent>
                <groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-parent</artifactId><version>3.5.0</version>
              </parent>
              <groupId>migrated</groupId><artifactId>%s</artifactId><version>1.0.0</version>
              <properties><java.version>17</java.version><maven.compiler.proc>none</maven.compiler.proc></properties>
              <dependencies>
                <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-web</artifactId></dependency>
                <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-data-jpa</artifactId></dependency>
                <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-validation</artifactId></dependency>
                <dependency><groupId>com.h2database</groupId><artifactId>h2</artifactId><scope>runtime</scope></dependency>
              </dependencies>
              <build><plugins><plugin><groupId>org.springframework.boot</groupId><artifactId>spring-boot-maven-plugin</artifactId></plugin></plugins></build>
            </project>
            """;

    public static void create(Path project, String name, String namespace, int port) throws IOException {
        write(project.resolve("pom.xml"), POM.formatted(name));
        write(project.resolve("src/main/resources/application.yml"), """
                server:
                  port: %d
                spring:
                  application:
                    name: %s
                  datasource:
                    url: jdbc:h2:mem:%s
                  jpa:
                    open-in-view: false
                    hibernate:
                      ddl-auto: create-drop
                """.formatted(port, name, name));
        java(project, namespace, "MigratedApplication", """
                package %s;
                @org.springframework.boot.autoconfigure.SpringBootApplication
                public class MigratedApplication {
                    public static void main(String[] args) {
                        org.springframework.boot.SpringApplication.run(MigratedApplication.class, args);
                    }
                }
                """.formatted(namespace));
    }

    public static void java(Path project, String pkg, String name, String code) throws IOException {
        write(project.resolve("src/main/java").resolve(pkg.replace('.', '/')).resolve(name + ".java"), code);
    }

    private static void write(Path file, String contents) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, contents, StandardOpenOption.CREATE_NEW);
    }
}
