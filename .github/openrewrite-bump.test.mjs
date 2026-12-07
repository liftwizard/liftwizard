import assert from "node:assert/strict";
import {test} from "node:test";

import {bumpVersions, pinnedCoordinates} from "./openrewrite-bump.mjs";

const pom = `<project>
    <dependencyManagement>
        <dependencies>
            <dependency>
                <groupId>org.openrewrite</groupId>
                <artifactId>rewrite-bom</artifactId>
                <version>8.122.0</version>
            </dependency>
        </dependencies>
    </dependencyManagement>
    <build>
        <plugins>
            <plugin>
                <groupId>org.openrewrite.maven</groupId>
                <artifactId>rewrite-maven-plugin</artifactId>
                <version>6.80.0</version>
                <dependencies>
                    <dependency>
                        <groupId>org.openrewrite.recipe</groupId>
                        <artifactId>rewrite-static-analysis</artifactId>
                        <version>2.45.0</version>
                    </dependency>
                    <dependency>
                        <groupId>org.openrewrite</groupId>
                        <artifactId>rewrite-javascript</artifactId>
                        <version>8.90.4</version>
                    </dependency>
                    <dependency>
                        <groupId>io.liftwizard</groupId>
                        <artifactId>liftwizard-rewrite</artifactId>
                        <version>2.1.55-SNAPSHOT</version>
                    </dependency>
                </dependencies>
            </plugin>
        </plugins>
    </build>
</project>
`;

test("pinnedCoordinates lists each OpenRewrite groupId:artifactId once, and leaves out the subscription-only language modules and everything else", () =>
{
	assert.deepEqual(pinnedCoordinates(pom + pom), [
		"org.openrewrite:rewrite-bom",
		"org.openrewrite.maven:rewrite-maven-plugin",
		"org.openrewrite.recipe:rewrite-static-analysis",
	]);
});

test("bumpVersions replaces the versions it has a release for and leaves the rest of the POM alone", () =>
{
	assert.equal(
		bumpVersions(
			pom,
			new Map([
				["org.openrewrite:rewrite-bom", "8.128.0"],
				["org.openrewrite.recipe:rewrite-static-analysis", "2.81.0"],
			]),
		),
		pom
			.replace("<version>8.122.0</version>", "<version>8.128.0</version>")
			.replace("<version>2.45.0</version>", "<version>2.81.0</version>"),
	);
});
