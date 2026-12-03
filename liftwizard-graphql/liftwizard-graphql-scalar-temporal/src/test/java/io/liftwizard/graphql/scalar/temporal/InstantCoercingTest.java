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

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Date;

import graphql.schema.CoercingParseValueException;
import graphql.schema.CoercingSerializeException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InstantCoercingTest
{
	private static final Instant INSTANT = Instant.parse("2024-02-29T12:34:56Z");

	private final InstantCoercing coercing = InstantCoercing.INSTANCE;

	@Test
	void serialize()
	{
		assertThat(this.coercing.serialize(INSTANT)).isEqualTo("2024-02-29T12:34:56Z");
		assertThat(this.coercing.serialize(INSTANT.atOffset(ZoneOffset.ofHours(5)))).isEqualTo("2024-02-29T12:34:56Z");
		assertThat(this.coercing.serialize(INSTANT.atZone(ZoneId.of("America/New_York")))).isEqualTo(
			"2024-02-29T12:34:56Z"
		);
		assertThat(this.coercing.serialize(Date.from(INSTANT))).isEqualTo("2024-02-29T12:34:56Z");
		assertThat(this.coercing.serialize("2024-02-29T07:34:56-05:00")).isEqualTo("2024-02-29T12:34:56Z");

		assertThatThrownBy(() -> this.coercing.serialize(42))
			.isExactlyInstanceOf(CoercingSerializeException.class)
			.hasMessage("Expected something we can convert to 'java.time.OffsetDateTime' but was 'Integer'.");
		assertThatThrownBy(() -> this.coercing.serialize("not a date"))
			.isExactlyInstanceOf(CoercingSerializeException.class)
			.hasMessage(
				"Invalid RFC3339 value: 'not a date'. because of: 'Text 'not a date' could not be parsed at index 0'"
			);
	}

	@Test
	void parseValue()
	{
		assertThat(this.coercing.parseValue(INSTANT)).isEqualTo(INSTANT);
		assertThat(this.coercing.parseValue(INSTANT.atOffset(ZoneOffset.ofHours(5)))).isEqualTo(INSTANT);
		assertThat(this.coercing.parseValue(INSTANT.atZone(ZoneId.of("America/New_York")))).isEqualTo(INSTANT);
		assertThat(this.coercing.parseValue("2024-02-29T07:34:56-05:00")).isEqualTo(INSTANT);

		assertThatThrownBy(() -> this.coercing.parseValue(42))
			.isExactlyInstanceOf(CoercingParseValueException.class)
			.hasMessage("Expected a 'String' but was 'Integer'.");
		assertThatThrownBy(() -> this.coercing.parseValue(Date.from(INSTANT)))
			.isExactlyInstanceOf(CoercingParseValueException.class)
			.hasMessage("Expected a 'String' but was 'Date'.");
		assertThatThrownBy(() -> this.coercing.parseValue("not a date"))
			.isExactlyInstanceOf(CoercingParseValueException.class)
			.hasMessage(
				"Invalid RFC3339 value: 'not a date'. because of: 'Text 'not a date' could not be parsed at index 0'"
			);
	}
}
