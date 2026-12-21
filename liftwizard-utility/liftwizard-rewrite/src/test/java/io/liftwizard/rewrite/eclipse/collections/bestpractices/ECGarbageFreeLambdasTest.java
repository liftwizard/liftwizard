/*
 * Copyright 2026 Craig Motlin
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.liftwizard.rewrite.eclipse.collections.bestpractices;

import io.liftwizard.rewrite.eclipse.collections.AbstractEclipseCollectionsTest;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.TypeValidation;

class ECGarbageFreeLambdasTest
	extends AbstractEclipseCollectionsTest
{
	@Override
	public void defaults(RecipeSpec spec)
	{
		super.defaults(spec);
		spec.recipeFromResources("io.liftwizard.rewrite.eclipse.collections.bestpractices.ECGarbageFreeLambdas");
	}

	@Test
	@DocumentExample
	void replacePatterns()
	{
		this.rewriteRun(
			this.javaFixture("replacePatterns/01"),
			this.javaFixture("replacePatterns/02"),
			this.javaFixture("replacePatterns/03")
		);
	}

	@Test
	void doNotReplaceInvalidPatterns()
	{
		this.rewriteRun(
			this.javaFixtureUnchanged("doNotReplaceInvalidPatterns/01"),
			this.javaFixtureUnchanged("doNotReplaceInvalidPatterns/02")
		);
	}

	@Test
	void doNotReplaceUnknownMethods()
	{
		this.rewriteRun(
			(spec) -> spec.typeValidationOptions(TypeValidation.none()),
			this.javaFixtureUnchanged("doNotReplaceUnknownMethods/01")
		);
	}
}
