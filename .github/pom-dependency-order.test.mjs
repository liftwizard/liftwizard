import assert from "node:assert/strict";
import {test} from "node:test";

import {dependencyOrderViolations} from "./pom-dependency-order.mjs";

function dependency(groupId, artifactId, scope)
{
	return `        <dependency>
            <groupId>${groupId}</groupId>
            <artifactId>${artifactId}</artifactId>${scope === undefined ? "" : `\n            <scope>${scope}</scope>`}
        </dependency>`;
}

test("dependencyOrderViolations accepts dependencies ordered by scope, then by Liftwizard, Eclipse Collections, Dropwizard, other, Jakarta, and ignores managed, plugin, and excluded dependencies and comments", () =>
{
	const pom = `<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0">
    <dependencyManagement>
        <dependencies>
${dependency("org.junit.jupiter", "junit-jupiter", "test")}
${dependency("io.liftwizard", "liftwizard-bom")}
        </dependencies>
    </dependencyManagement>
    <dependencies>
        <!--region Liftwizard compile dependencies -->
${dependency("${project.groupId}", "liftwizard-clock")}
${dependency("io.liftwizard", "liftwizard-config")}
        <!--endregion-->
${dependency("org.eclipse.collections", "eclipse-collections-api")}
${dependency("io.dropwizard", "dropwizard-core", "provided")}
        <dependency>
            <groupId>com.fasterxml.jackson.core</groupId>
            <artifactId>jackson-databind</artifactId>
            <exclusions>
                <exclusion>
                    <groupId>io.liftwizard</groupId>
                    <artifactId>liftwizard-excluded</artifactId>
                </exclusion>
            </exclusions>
        </dependency>
        <!-- <dependency><groupId>io.liftwizard</groupId><artifactId>commented-out</artifactId></dependency> -->
${dependency("io.dropwizard.metrics", "metrics-core")}
${dependency("jakarta.inject", "jakarta.inject-api")}
${dependency("io.liftwizard", "liftwizard-config-logging", "runtime")}
${dependency("ch.qos.logback", "logback-classic", "runtime")}
${dependency("io.liftwizard", "liftwizard-junit-extension-log-marker", "test")}
${dependency("org.junit.jupiter", "junit-jupiter", "test")}
    </dependencies>
    <build>
        <plugins>
            <plugin>
                <artifactId>maven-surefire-plugin</artifactId>
                <dependencies>
${dependency("org.junit.jupiter", "junit-jupiter", "test")}
${dependency("io.liftwizard", "liftwizard-plugin-dependency")}
                </dependencies>
            </plugin>
        </plugins>
    </build>
    <profiles>
        <profile>
            <id>example</id>
            <dependencies>
${dependency("io.liftwizard", "liftwizard-profile-dependency")}
${dependency("org.slf4j", "slf4j-api")}
            </dependencies>
        </profile>
    </profiles>
</project>
`;

	assert.deepEqual(dependencyOrderViolations(pom), []);
});

test("dependencyOrderViolations reports each dependency that sorts before an earlier one, in the project and in each profile", () =>
{
	const pom = `<project>
    <dependencies>
${dependency("io.dropwizard", "dropwizard-core")}
${dependency("org.slf4j", "slf4j-api")}
${dependency("org.junit.jupiter", "junit-jupiter", "test")}
${dependency("io.liftwizard", "liftwizard-config")}
${dependency("jakarta.inject", "jakarta.inject-api")}
    </dependencies>
    <profiles>
        <profile>
            <dependencies>
${dependency("jakarta.inject", "jakarta.inject-api")}
${dependency("org.eclipse.collections", "eclipse-collections")}
            </dependencies>
        </profile>
    </profiles>
</project>
`;

	assert.deepEqual(dependencyOrderViolations(pom), [
		{
			line: 16,
			message:
				"io.liftwizard:liftwizard-config (compile, Liftwizard) must come before org.junit.jupiter:junit-jupiter (test, other) on line 11",
		},
		{
			line: 20,
			message:
				"jakarta.inject:jakarta.inject-api (compile, Jakarta) must come before org.junit.jupiter:junit-jupiter (test, other) on line 11",
		},
		{
			line: 32,
			message:
				"org.eclipse.collections:eclipse-collections (compile, Eclipse Collections) must come before jakarta.inject:jakarta.inject-api (compile, Jakarta) on line 28",
		},
	]);
});
