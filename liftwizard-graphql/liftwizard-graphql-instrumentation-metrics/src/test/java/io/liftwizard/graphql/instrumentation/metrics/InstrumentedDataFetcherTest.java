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

package io.liftwizard.graphql.instrumentation.metrics;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.codahale.metrics.MetricRegistry;
import com.codahale.metrics.annotation.ExceptionMetered;
import com.codahale.metrics.annotation.Metered;
import com.codahale.metrics.annotation.Timed;
import graphql.schema.DataFetcher;
import graphql.schema.DataFetchingEnvironment;
import graphql.schema.DataFetchingEnvironmentImpl;
import io.liftwizard.graphql.data.fetcher.async.LiftwizardAsyncDataFetcher;
import org.eclipse.collections.api.factory.SortedMaps;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InstrumentedDataFetcherTest
{
	@Test
	void asyncCompletionRecordsAsyncTimersWithFixedClock()
		throws Exception
	{
		var metricRegistry = new MetricRegistry();
		var clock = Clock.fixed(Instant.parse("2000-01-01T00:00:00Z"), ZoneOffset.UTC);
		var asyncDataFetcher = new AsyncDataFetcher();
		var instrumentedDataFetcher = new InstrumentedDataFetcher<>(
			metricRegistry,
			clock,
			asyncDataFetcher,
			"items",
			"Query",
			"items"
		);

		CompletableFuture<String> result = instrumentedDataFetcher.get(null);
		asyncDataFetcher.future.complete("value");

		assertThat(result).isCompletedWithValue("value");
		Map<String, Long> timerCounts = SortedMaps.mutable.empty();
		metricRegistry.getTimers().forEach((name, timer) -> timerCounts.put(name, timer.getCount()));
		assertThat(timerCounts).containsExactlyInAnyOrderEntriesOf(
			Map.of(
				"asyncFetcher.sync",
				1L,
				"asyncFetcher.async",
				1L,
				"liftwizard.graphql.field.Query.items.sync",
				1L,
				"liftwizard.graphql.field.Query.items.async",
				1L,
				"liftwizard.graphql.path.items.sync",
				1L,
				"liftwizard.graphql.path.items.async",
				1L
			)
		);
	}

	@Test
	void syncResultsAndExceptionsMarkFetcherFieldAndPathMeters()
		throws Exception
	{
		var metricRegistry = new MetricRegistry();
		var clock = Clock.fixed(Instant.parse("2000-01-01T00:00:00Z"), ZoneOffset.UTC);
		var syncDataFetcher = new SyncDataFetcher();
		var instrumentedDataFetcher = new InstrumentedDataFetcher<>(
			metricRegistry,
			clock,
			syncDataFetcher,
			"items",
			"Query",
			"items"
		);

		assertThat(instrumentedDataFetcher.get(null)).containsExactlyElementsOf(List.of("first", "second"));
		syncDataFetcher.failure = new IllegalStateException("fetch failed");
		assertThatThrownBy(() -> instrumentedDataFetcher.get(null)).isSameAs(syncDataFetcher.failure);

		String fetcherName = SyncDataFetcher.class.getName() + ".get";
		Map<String, Long> timerCounts = SortedMaps.mutable.empty();
		metricRegistry.getTimers().forEach((name, timer) -> timerCounts.put(name, timer.getCount()));
		assertThat(timerCounts).containsExactlyInAnyOrderEntriesOf(
			Map.of(
				fetcherName + ".sync",
				2L,
				"liftwizard.graphql.field.Query.items.sync",
				2L,
				"liftwizard.graphql.path.items.sync",
				2L
			)
		);
		Map<String, Long> meterCounts = SortedMaps.mutable.empty();
		metricRegistry.getMeters().forEach((name, meter) -> meterCounts.put(name, meter.getCount()));
		assertThat(meterCounts).containsExactlyInAnyOrderEntriesOf(
			Map.of(
				fetcherName,
				2L,
				fetcherName + ".exceptions",
				1L,
				"liftwizard.graphql.field.Query.items",
				2L,
				"liftwizard.graphql.field.Query.items.exceptions",
				1L,
				"liftwizard.graphql.path.items",
				2L,
				"liftwizard.graphql.path.items.exceptions",
				1L
			)
		);
	}

	@Test
	void liftwizardAsyncDataFetcherNamesMetricsAfterWrappedDataFetcher()
		throws Exception
	{
		var metricRegistry = new MetricRegistry();
		var clock = Clock.fixed(Instant.parse("2000-01-01T00:00:00Z"), ZoneOffset.UTC);
		var asyncDataFetcher = LiftwizardAsyncDataFetcher.async(new SyncDataFetcher(), Runnable::run);
		var instrumentedDataFetcher = new InstrumentedDataFetcher<>(
			metricRegistry,
			clock,
			asyncDataFetcher,
			"items",
			"Query",
			"items"
		);

		DataFetchingEnvironment environment = DataFetchingEnvironmentImpl.newDataFetchingEnvironment().build();
		assertThat(instrumentedDataFetcher.get(environment)).isCompletedWithValue(List.of("first", "second"));

		String fetcherName = SyncDataFetcher.class.getName() + ".get";
		Map<String, Long> timerCounts = SortedMaps.mutable.empty();
		metricRegistry.getTimers().forEach((name, timer) -> timerCounts.put(name, timer.getCount()));
		assertThat(timerCounts).containsExactlyInAnyOrderEntriesOf(
			Map.of(
				fetcherName + ".sync",
				1L,
				fetcherName + ".async",
				1L,
				"liftwizard.graphql.field.Query.items.sync",
				1L,
				"liftwizard.graphql.field.Query.items.async",
				1L,
				"liftwizard.graphql.path.items.sync",
				1L,
				"liftwizard.graphql.path.items.async",
				1L
			)
		);
		Map<String, Long> meterCounts = SortedMaps.mutable.empty();
		metricRegistry.getMeters().forEach((name, meter) -> meterCounts.put(name, meter.getCount()));
		assertThat(meterCounts).containsExactlyInAnyOrderEntriesOf(
			Map.of(
				fetcherName,
				2L,
				fetcherName + ".exceptions",
				0L,
				"liftwizard.graphql.field.Query.items",
				2L,
				"liftwizard.graphql.field.Query.items.exceptions",
				0L,
				"liftwizard.graphql.path.items",
				2L,
				"liftwizard.graphql.path.items.exceptions",
				0L
			)
		);
	}

	private static final class SyncDataFetcher
		implements DataFetcher<List<String>>
	{
		private RuntimeException failure;

		@Override
		@Timed
		@Metered
		@ExceptionMetered
		public List<String> get(DataFetchingEnvironment environment)
		{
			if (this.failure != null)
			{
				throw this.failure;
			}
			return List.of("first", "second");
		}
	}

	private static final class AsyncDataFetcher
		implements DataFetcher<CompletableFuture<String>>
	{
		private final CompletableFuture<String> future = new CompletableFuture<>();

		@Override
		@Timed(name = "asyncFetcher", absolute = true)
		public CompletableFuture<String> get(DataFetchingEnvironment environment)
		{
			return this.future;
		}
	}
}
