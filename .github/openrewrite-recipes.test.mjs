import assert from "node:assert/strict";
import {readFileSync} from "node:fs";
import {test} from "node:test";

const action = readFileSync(new URL("./actions/openrewrite-recipes/action.yml", import.meta.url), "utf8");
const script = readFileSync(
	new URL("./actions/openrewrite-recipes/build-openrewrite-recipes.sh", import.meta.url),
	"utf8",
);
const resolver = readFileSync(
	new URL("./actions/openrewrite-recipes/resolve-openrewrite-recipes.py", import.meta.url),
	"utf8",
);

// Every job that misses the cached resolution asks about every recipe module, and Central answers HTTP 429.
test("resolve-openrewrite-recipes.py asks only Code Genome which recipe modules to build", () =>
{
	assert.doesNotMatch(resolver, /repo\.maven\.apache\.org/);
});

// Every job of every build computes the key. When that asked Maven Central about each recipe module, Central answered HTTP 429.
test("the openrewrite-recipes action computes its cache key from the plugin's own dependencies, without resolving them", () =>
{
	assert.match(action, /build-openrewrite-recipes\.sh" --plugin-recipes\)"$/m);
	assert.doesNotMatch(action, /build-openrewrite-recipes\.sh" --list/);
});

// A command that fails inside a brace group in a command substitution does not fail the step, and the key would then hash partial output and miss the cache.
test("the openrewrite-recipes action fails the key step when listing the plugin's dependencies fails", () =>
{
	assert.match(
		action,
		/^\s+plugin_recipes="\$\("\$GITHUB_ACTION_PATH\/build-openrewrite-recipes\.sh" --plugin-recipes\)"$/m,
	);
	assert.doesNotMatch(action, /\{ "\$GITHUB_ACTION_PATH\/build-openrewrite-recipes\.sh"/);
});

// `just rewrite-dry-run` runs build-openrewrite-recipes.sh again in a later step. Without the cached resolution file in the job's environment, that run asks Code Genome about every recipe module again.
test("the openrewrite-recipes action shares its cached resolution file with every later step of the job", () =>
{
	assert.match(
		action,
		/echo "OPENREWRITE_RECIPE_RESOLUTION_FILE=\$RUNNER_TEMP\/openrewrite-recipe-resolution\/recipe-resolution\.txt"/,
	);
	assert.doesNotMatch(action, /^\s+OPENREWRITE_RECIPE_RESOLUTION_FILE:/m);
});

// A change to this action's files changes the recipes cache key, and every job that misses that cache resolves the recipe modules at once. The resolution gets its own cache, keyed by the POMs alone, so that those jobs restore it instead of asking Code Genome.
test("the openrewrite-recipes action caches its resolution file apart from the recipes", () =>
{
	assert.match(
		action,
		/key: openrewrite-recipe-resolution-\$\{\{ hashFiles\('\*\*\/pom\.xml'\) \}\}\n\s+path: \$\{\{ runner\.temp \}\}\/openrewrite-recipe-resolution\n\s+restore-keys: \|\n\s+openrewrite-recipe-resolution-$/m,
	);
	assert.match(
		script,
		/^RESOLUTION_FILE="\$\{OPENREWRITE_RECIPE_RESOLUTION_FILE:-\$WORK_DIR\/recipe-resolution\.txt\}"$/m,
	);
});

// Installing the toolchain JDK and fetching the language modules both use the network, and a job that restored every recipe needs neither.
test("build-openrewrite-recipes.sh stops before any download when every recipe is already installed", () =>
{
	assert.ok(script.indexOf("is already installed") !== -1);
	assert.ok(script.indexOf("Every recipe module is already installed") < script.indexOf("mise install"));
	assert.ok(script.indexOf("Every recipe module is already installed") !== -1);
});
