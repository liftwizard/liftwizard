import assert from "node:assert/strict";
import {readFileSync} from "node:fs";
import {test} from "node:test";

const action = readFileSync(new URL("./actions/openrewrite-recipes/action.yml", import.meta.url), "utf8");

// `just rewrite-dry-run` runs build-openrewrite-recipes.sh again in a later step. Without the cached resolution file in the job's environment, that run asks Maven Central about every recipe module, and Central answers HTTP 429.
test("the openrewrite-recipes action shares its cached resolution file with every later step of the job", () =>
{
	assert.match(
		action,
		/echo "OPENREWRITE_RECIPE_RESOLUTION_FILE=\$RUNNER_TEMP\/openrewrite-recipe-resolution\/recipe-resolution\.txt"/,
	);
	assert.doesNotMatch(action, /^\s+OPENREWRITE_RECIPE_RESOLUTION_FILE:/m);
});
