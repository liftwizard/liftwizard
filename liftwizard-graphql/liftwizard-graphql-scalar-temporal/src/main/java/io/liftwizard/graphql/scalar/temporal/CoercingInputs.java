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

package io.liftwizard.graphql.scalar.temporal;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Describes the inputs that a {@link graphql.schema.Coercing} rejects, for use in error messages.
 */
final class CoercingInputs
{
	private CoercingInputs()
	{
		throw new AssertionError("Suppress default constructor for noninstantiability");
	}

	@Nonnull
	static String typeName(@Nullable Object input)
	{
		if (input == null)
		{
			return "null";
		}
		return input.getClass().getSimpleName();
	}
}
