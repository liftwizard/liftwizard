import assert from "node:assert/strict";
import {execFileSync} from "node:child_process";
import {readFileSync} from "node:fs";
import {test} from "node:test";

// OpenRewrite recipe releases newer than the last ones on Maven Central have no downloadable jar, so the openrewrite-recipes action builds them from source. It builds the versions that rewrite-maven-plugin depends on, so a module that pins any other version, or a recipe module the plugin never depends on, fails to resolve wherever the action ran.

const repositoryRoot = new URL("../", import.meta.url);
const recipeDependency =
	/<groupId>org\.openrewrite\.recipe<\/groupId>\s*<artifactId>([\w.-]+)<\/artifactId>\s*<version>([^<]+)<\/version>/g;

const poms = execFileSync(
	"git",
	["ls-files", "*pom.xml"],
	{
		cwd: repositoryRoot,
		encoding: "utf8",
	},
)
	.split("\n")
	.filter((pom) => pom !== "")
	.map((pom) => readFileSync(new URL(pom, repositoryRoot), "utf8"));

const allRecipes = poms.flatMap((pom) =>
	[...pom.matchAll(recipeDependency)].map(([, artifactId, version]) => (
	{
		artifactId,
		version,
	})),
);
const pluginRecipes = poms
	.flatMap((pom) => pom.match(/<plugin>[\s\S]*?<\/plugin>/g) ?? [])
	.filter((plugin) => plugin.includes("<artifactId>rewrite-maven-plugin</artifactId>"))
	.flatMap((plugin) => [...plugin.matchAll(recipeDependency)].map(([, artifactId]) => artifactId));

test("every OpenRewrite recipe module has one version across all POMs", () =>
{
	const versionsByArtifact = Map.groupBy(allRecipes, ({artifactId}) => artifactId);
	assert.deepEqual(
		[...versionsByArtifact]
			.map(([artifactId, recipes]) => [artifactId, [...new Set(recipes.map(({version}) => version))].sort()])
			.filter(([, versions]) => versions.length > 1),
		[],
	);
});

test("every OpenRewrite recipe module is a rewrite-maven-plugin dependency, so the openrewrite-recipes action builds it", () =>
{
	assert.deepEqual(
		[...new Set(allRecipes.map(({artifactId}) => artifactId))].filter(
			(artifactId) => !pluginRecipes.includes(artifactId),
		),
		[],
	);
});
