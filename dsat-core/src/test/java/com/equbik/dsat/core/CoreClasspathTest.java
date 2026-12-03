package com.equbik.dsat.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The runtime side of the build rule in the pom (maven-enforcer bannedDependencies): the core classpath has no
 * executor technology.
 **/
class CoreClasspathTest {

    @Test
    void seleniumIsNotOnTheClasspath() {
        assertThrows(ClassNotFoundException.class, () -> Class.forName("org.openqa.selenium.WebDriver"));
    }

    @Test
    void restAssuredIsNotOnTheClasspath() {
        assertThrows(ClassNotFoundException.class, () -> Class.forName("io.restassured.RestAssured"));
    }

    @Test
    void sqliteJdbcIsNotOnTheClasspath() {
        assertThrows(ClassNotFoundException.class, () -> Class.forName("org.sqlite.JDBC"));
    }

}
