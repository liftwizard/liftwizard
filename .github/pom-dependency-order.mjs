// Check that every tracked pom.xml lists its dependencies by scope (compile, runtime, test), then by group: Liftwizard, Eclipse Collections, Dropwizard, other, Jakarta. Prints one line per dependency that sorts before an earlier one, and exits 1 if there are any.
//
// sortPom cannot enforce this: its sortDependencies only sorts alphabetically, which would break the group order and the hand-chosen order within each group. This check only compares groups, so the order within a group stays up to the author.
//
// Only the dependencies of the project and of its profiles are checked. Managed dependencies and plugin dependencies are not.

import {execFileSync} from "node:child_process";
import {readFileSync} from "node:fs";
import {fileURLToPath} from "node:url";

const SCOPE_RANKS = new Map([
	["compile", 0],
	["provided", 0],
	["system", 0],
	["runtime", 1],
	["test", 2],
]);
const GROUPS = ["Liftwizard", "Eclipse Collections", "Dropwizard", "other", "Jakarta"];
const DEPENDENCY_LISTS = new Set(["project/dependencies", "project/profiles/profile/dependencies"]);
const DEPENDENCY_FIELDS = new Set(["groupId", "artifactId", "scope"]);
// Comments, processing instructions, and CDATA are matched so that tags inside them are skipped.
const TOKEN = /<!--[\s\S]*?-->|<\?[\s\S]*?\?>|<!\[CDATA\[[\s\S]*?\]\]>|<(\/?)([\w.:-]+)[^>]*?(\/?)>/g;

function groupRank(groupId)
{
	if (groupId === "io.liftwizard" || groupId === "${project.groupId}")
	{
		return 0;
	}
	if (groupId === "org.eclipse.collections")
	{
		return 1;
	}
	if (groupId === "io.dropwizard")
	{
		return 2;
	}
	if (groupId.startsWith("jakarta."))
	{
		return 4;
	}
	return 3;
}

function lineOf(text, index)
{
	return text.slice(0, index).split("\n").length;
}

function dependencyLists(pom)
{
	const path = [];
	const lists = [];
	let dependency;
	let textStart = 0;
	for (const match of pom.matchAll(TOKEN))
	{
		const [token, closing, name, selfClosing] = match;
		if (name === undefined || selfClosing === "/")
		{
			continue;
		}
		if (closing === "")
		{
			path.push(name);
			textStart = match.index + token.length;
			const parent = path.slice(0, -1).join("/");
			if (DEPENDENCY_LISTS.has(path.join("/")))
			{
				lists.push([]);
			}
			else if (name === "dependency" && DEPENDENCY_LISTS.has(parent))
			{
				dependency =
				{
					line: lineOf(pom, match.index),
					depth: path.length,
					scope: "compile",
				};
			}
			continue;
		}
		if (path.at(-1) !== name)
		{
			throw new Error(`</${name}> on line ${lineOf(pom, match.index)} closes <${path.at(-1)}>`);
		}
		if (dependency !== undefined && path.length === dependency.depth + 1 && DEPENDENCY_FIELDS.has(name))
		{
			dependency[name] = pom.slice(textStart, match.index).trim();
		}
		if (dependency !== undefined && path.length === dependency.depth)
		{
			lists.at(-1).push(dependency);
			dependency = undefined;
		}
		path.pop();
	}
	return lists;
}

function describe({groupId, artifactId, scope})
{
	return `${groupId}:${artifactId} (${scope}, ${GROUPS[groupRank(groupId)]})`;
}

function sortKey({groupId, scope, line})
{
	const scopeRank = SCOPE_RANKS.get(scope);
	if (scopeRank === undefined)
	{
		throw new Error(`Unknown scope '${scope}' for ${groupId} on line ${line}`);
	}
	return [scopeRank, groupRank(groupId)];
}

function sortsBefore([scope, group], [latestScope, latestGroup])
{
	return scope < latestScope || (scope === latestScope && group < latestGroup);
}

export function dependencyOrderViolations(pom)
{
	const violations = [];
	for (const dependencies of dependencyLists(pom))
	{
		let latest;
		for (const dependency of dependencies)
		{
			if (latest !== undefined && sortsBefore(sortKey(dependency), sortKey(latest)))
			{
				violations.push(
					{
						line: dependency.line,
						message: `${describe(dependency)} must come before ${describe(latest)} on line ${latest.line}`,
					},
				);
			}
			else
			{
				latest = dependency;
			}
		}
	}
	return violations;
}

function main()
{
	const poms = execFileSync(
		"git",
		["ls-files", "--cached", "--others", "--exclude-standard", "*pom.xml"],
		{
			encoding: "utf8",
		},
	)
		.split("\n")
		.filter((pom) => pom !== "");
	const violations = poms.flatMap((pom) =>
		dependencyOrderViolations(readFileSync(pom, "utf8")).map(({line, message}) => `${pom}:${line}: ${message}`),
	);
	for (const violation of violations)
	{
		console.log(violation);
	}
	if (violations.length > 0)
	{
		console.log(
			`${violations.length} POM dependencies are out of order. Order them by scope (compile, runtime, test), then by group: ${GROUPS.join(", ")}.`,
		);
		process.exitCode = 1;
	}
}

if (process.argv[1] === fileURLToPath(import.meta.url))
{
	main();
}
