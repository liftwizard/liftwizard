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

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.codahale.metrics.Meter;
import com.codahale.metrics.MetricRegistry;
import com.codahale.metrics.Timer;
import com.codahale.metrics.Timer.Context;
import com.codahale.metrics.annotation.ExceptionMetered;
import com.codahale.metrics.annotation.Metered;
import com.codahale.metrics.annotation.Timed;

/**
 * The metrics that {@link InstrumentedDataFetcher} records under one name: sync and async timers, a meter of results, and a meter of exceptions. Each one is present only when the data fetcher carries the matching annotation.
 */
final class MetricScope
{
	@Nonnull
	private final MetricRegistry metricRegistry;

	@Nonnull
	private final Optional<String> timerName;

	@Nonnull
	private final Optional<Timer> syncTimer;

	@Nonnull
	private final Optional<Meter> meter;

	@Nonnull
	private final Optional<Meter> exceptionsMeter;

	private MetricScope(
		@Nonnull MetricRegistry metricRegistry,
		@Nonnull Optional<String> timerName,
		@Nonnull Optional<String> meterName,
		@Nonnull Optional<String> exceptionsMeterName
	)
	{
		this.metricRegistry = Objects.requireNonNull(metricRegistry);
		this.timerName = Objects.requireNonNull(timerName);
		this.syncTimer = timerName.map((name) -> metricRegistry.timer(MetricRegistry.name(name, "sync")));
		this.meter = meterName.map(metricRegistry::meter);
		this.exceptionsMeter = exceptionsMeterName.map(metricRegistry::meter);
	}

	/**
	 * Metrics named after the data fetcher class, following the naming rules of the Dropwizard metrics annotations.
	 */
	static MetricScope forDataFetcher(
		@Nonnull MetricRegistry metricRegistry,
		@Nonnull Class<?> dataFetcherClass,
		@Nullable Timed timedAnnotation,
		@Nullable Metered meteredAnnotation,
		@Nullable ExceptionMetered exceptionMeteredAnnotation
	)
	{
		Optional<String> timerName = Optional.ofNullable(timedAnnotation).map((annotation) ->
			MetricScope.getMetricName(annotation.name(), annotation.absolute(), dataFetcherClass)
		);
		Optional<String> meterName = Optional.ofNullable(meteredAnnotation).map((annotation) ->
			MetricScope.getMetricName(annotation.name(), annotation.absolute(), dataFetcherClass)
		);
		Optional<String> exceptionsMeterName = Optional.ofNullable(exceptionMeteredAnnotation).map((annotation) ->
			MetricRegistry.name(
				MetricScope.getMetricName(annotation.name(), annotation.absolute(), dataFetcherClass),
				ExceptionMetered.DEFAULT_NAME_SUFFIX
			)
		);
		return new MetricScope(metricRegistry, timerName, meterName, exceptionsMeterName);
	}

	/**
	 * Metrics that all share {@code name}, such as the metrics for a GraphQL field or path.
	 */
	static MetricScope named(
		@Nonnull MetricRegistry metricRegistry,
		@Nonnull String name,
		boolean timed,
		boolean metered,
		boolean exceptionMetered
	)
	{
		Optional<String> timerName = timed ? Optional.of(name) : Optional.empty();
		Optional<String> meterName = metered ? Optional.of(name) : Optional.empty();
		Optional<String> exceptionsMeterName = exceptionMetered ?
			Optional.of(MetricRegistry.name(name, ExceptionMetered.DEFAULT_NAME_SUFFIX)) :
			Optional.empty();
		return new MetricScope(metricRegistry, timerName, meterName, exceptionsMeterName);
	}

	@Nonnull
	Optional<Context> startSync()
	{
		return this.syncTimer.map(Timer::time);
	}

	/**
	 * Records an async duration. The async timer is registered on first use, so a data fetcher that never returns a CompletionStage never registers one.
	 */
	void recordAsync(@Nonnull Duration duration)
	{
		this.timerName.ifPresent((name) ->
			this.metricRegistry
				.timer(MetricRegistry.name(name, "async"))
				.update(duration.toNanos(), TimeUnit.NANOSECONDS)
		);
	}

	void markResults(int count)
	{
		this.meter.ifPresent((resultsMeter) -> resultsMeter.mark(count));
	}

	void markException()
	{
		this.exceptionsMeter.ifPresent(Meter::mark);
	}

	private static String getMetricName(String explicitName, boolean absolute, Class<?> aClass)
	{
		if (explicitName == null || explicitName.isEmpty())
		{
			return MetricRegistry.name(aClass, "get");
		}

		if (absolute)
		{
			return explicitName;
		}

		return MetricRegistry.name(aClass, explicitName);
	}
}
