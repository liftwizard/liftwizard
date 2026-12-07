// Bump every OpenRewrite dependency and plugin pinned in the tracked POMs to its latest release on the Code Genome Project, and print one line per bump.
//
// Dependabot never proposes the source-available recipe modules: before it treats a version as released, its Maven updater sends a HEAD request for the jar and only falls back to the POM on 404, while Code Genome answers 403 for those jars. The latest recipe modules need the latest rewrite core, so this script bumps the core modules and rewrite-maven-plugin together with them, and Dependabot ignores all of them.
//
// Credentials come from the CODEGENOME_USERNAME and CODEGENOME_TOKEN environment variables.

import {execFileSync} from "node:child_process";
import {readFileSync, writeFileSync} from "node:fs";
import {fileURLToPath} from "node:url";

const CODEGENOME_URL = "https://artifacts.codegenomeproject.org/maven";
const pinnedDependency =
	/(<groupId>(org\.openrewrite(?:\.[\w-]+)*)<\/groupId>\s*<artifactId>([\w.-]+)<\/artifactId>\s*<version>)([^<]+)(<\/version>)/g;

// Newer jars of these language modules are only downloadable with a Moderne subscription, so they stay on the last version on Maven Central, like in .github/actions/openrewrite-recipes/pin-official-pom.init.gradle.kts.
const subscriptionOnly = new Set(
	["rewrite-javascript", "rewrite-csharp", "rewrite-scala", "rewrite-python", "rewrite-go", "rewrite-ruby"].map(
		(artifactId) => `org.openrewrite:${artifactId}`,
	),
);

export function pinnedCoordinates(pom)
{
	return [
		...new Set([...pom.matchAll(pinnedDependency)].map(([, , groupId, artifactId]) => `${groupId}:${artifactId}`)),
	].filter((coordinate) => !subscriptionOnly.has(coordinate));
}

export function bumpVersions(pom, releases)
{
	return pom.replace(
		pinnedDependency,
		(match, start, groupId, artifactId, version, end) =>
			`${start}${releases.get(`${groupId}:${artifactId}`) ?? version}${end}`,
	);
}

async function latestRelease(coordinate, authorization)
{
	const [groupId, artifactId] = coordinate.split(":");
	const url = `${CODEGENOME_URL}/${groupId.replaceAll(".", "/")}/${artifactId}/maven-metadata.xml`;
	// fetch drops the Authorization header when Code Genome redirects to its storage host.
	const response = await fetch(
		url,
		{
			headers:
			{
				authorization,
			},
		},
	);
	if (!response.ok)
	{
		throw new Error(`HTTP ${response.status} for ${url}`);
	}
	const release = /<release>([^<]+)<\/release>/.exec(await response.text())?.[1];
	if (release === undefined)
	{
		throw new Error(`No <release> in ${url}`);
	}
	return release;
}

async function main()
{
	const {CODEGENOME_USERNAME, CODEGENOME_TOKEN} = process.env;
	if (!CODEGENOME_USERNAME || !CODEGENOME_TOKEN)
	{
		throw new Error("Set CODEGENOME_USERNAME and CODEGENOME_TOKEN");
	}
	const authorization = `Basic ${Buffer.from(`${CODEGENOME_USERNAME}:${CODEGENOME_TOKEN}`).toString("base64")}`;

	const poms = execFileSync(
		"git",
		["ls-files", "*pom.xml"],
		{
			encoding: "utf8",
		},
	)
		.split("\n")
		.filter((pom) => pom !== "");
	const texts = new Map(poms.map((pom) => [pom, readFileSync(pom, "utf8")]));
	const coordinates = [...new Set([...texts.values()].flatMap(pinnedCoordinates))].sort();
	const releases = new Map(
		await Promise.all(
			coordinates.map(async (coordinate) => [coordinate, await latestRelease(coordinate, authorization)]),
		),
	);

	for (const [pom, text] of texts)
	{
		const bumped = bumpVersions(text, releases);
		if (bumped !== text)
		{
			writeFileSync(pom, bumped);
		}
	}
	for (const coordinate of coordinates)
	{
		const pinned = new Set(
			[...texts.values()].flatMap((text) =>
				[...text.matchAll(pinnedDependency)]
					.filter(([, , groupId, artifactId]) => `${groupId}:${artifactId}` === coordinate)
					.map(([, , , , version]) => version),
			),
		);
		pinned.delete(releases.get(coordinate));
		if (pinned.size > 0)
		{
			console.log(`${coordinate} ${[...pinned].sort().join(", ")} -> ${releases.get(coordinate)}`);
		}
	}
}

if (process.argv[1] === fileURLToPath(import.meta.url))
{
	await main();
}
