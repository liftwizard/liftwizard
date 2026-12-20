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

package io.liftwizard.dropwizard.configuration.clock.incrementing;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

import javax.validation.Validator;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dropwizard.configuration.JsonConfigurationFactory;
import io.dropwizard.configuration.ResourceConfigurationSourceProvider;
import io.dropwizard.jackson.DiscoverableSubtypeResolver;
import io.dropwizard.jackson.Jackson;
import io.dropwizard.jersey.validation.Validators;
import io.liftwizard.dropwizard.configuration.clock.ClockFactory;
import io.liftwizard.junit.extension.log.marker.LogMarkerTestExtension;
import io.liftwizard.serialization.jackson.config.ObjectMapperConfig;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.factory.Sets;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.set.MutableSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

class IncrementingClockFactoryTest
{
	@RegisterExtension
	private final LogMarkerTestExtension logMarkerTestExtension = new LogMarkerTestExtension();

	private final ObjectMapper objectMapper = newObjectMapper();
	private final Validator validator = Validators.newValidator();

	private final JsonConfigurationFactory<ClockFactory> factory = new JsonConfigurationFactory<>(
		ClockFactory.class,
		this.validator,
		this.objectMapper,
		"dw"
	);

	@Test
	void isDiscoverable()
	{
		// Make sure the types we specified in META-INF gets picked up
		var discoverableSubtypeResolver = new DiscoverableSubtypeResolver();
		List<Class<?>> discoveredSubtypes = discoverableSubtypeResolver.getDiscoveredSubtypes();
		assertThat(discoveredSubtypes).contains(IncrementingClockFactory.class);
	}

	@Test
	void incrementingClock()
		throws Exception
	{
		ClockFactory clockFactory = this.factory.build(new ResourceConfigurationSourceProvider(), "config-test.json5");
		assertThat(clockFactory).isInstanceOf(IncrementingClockFactory.class);
		Clock clock = clockFactory.createClock();
		assertThat(clock.getZone()).isEqualTo(ZoneId.of("America/New_York"));
		assertThat(clock.instant()).isEqualTo(Instant.parse("2000-12-31T23:59:59Z"));
		assertThat(clock.instant()).isEqualTo(Instant.parse("2001-01-01T00:00:00Z"));
	}

	@Test
	void incrementingClockReadFromManyThreads()
		throws Exception
	{
		ClockFactory clockFactory = this.factory.build(new ResourceConfigurationSourceProvider(), "config-test.json5");
		Clock clock = clockFactory.createClock();

		var threadCount = 8;
		var readsPerThread = 100_000;
		var startLatch = new CountDownLatch(1);
		Callable<List<Instant>> reader = () ->
		{
			MutableList<Instant> instants = Lists.mutable.withInitialCapacity(readsPerThread);
			startLatch.await();
			for (var i = 0; i < readsPerThread; i++)
			{
				instants.add(clock.instant());
			}
			return instants;
		};

		ExecutorService executorService = Executors.newFixedThreadPool(threadCount);
		try
		{
			MutableList<Future<List<Instant>>> futures = Lists.mutable.empty();
			for (var i = 0; i < threadCount; i++)
			{
				futures.add(executorService.submit(reader));
			}
			startLatch.countDown();

			MutableSet<Instant> distinctInstants = Sets.mutable.empty();
			for (Future<List<Instant>> future : futures)
			{
				distinctInstants.addAll(future.get());
			}

			int readCount = threadCount * readsPerThread;
			// Compares sizes so that a failure does not print every instant
			assertThat(distinctInstants).hasSize(readCount);
			assertThat(clock.instant()).isEqualTo(Instant.parse("2000-12-31T23:59:59Z").plusSeconds(readCount));
		}
		finally
		{
			executorService.shutdownNow();
		}
	}

	@Test
	void invalidTimeZoneFailsValidation()
	{
		var incrementingClockFactory = new IncrementingClockFactory();
		incrementingClockFactory.setTimeZoneName("America/NewYork");

		Set<String> violations = this.validator
			.validate(incrementingClockFactory)
			.stream()
			.map((violation) -> violation.getPropertyPath() + " " + violation.getMessage())
			.collect(Collectors.toSet());
		assertThat(violations).hasSameElementsAs(
			Set.of(
				"timeZoneName 'America/NewYork' is not a time zone ID. Did you mean: America/New_York? See java.time.ZoneId.getAvailableZoneIds() for all IDs."
			)
		);
	}

	private static ObjectMapper newObjectMapper()
	{
		ObjectMapper objectMapper = Jackson.newObjectMapper();
		ObjectMapperConfig.configure(objectMapper);
		return objectMapper;
	}
}
