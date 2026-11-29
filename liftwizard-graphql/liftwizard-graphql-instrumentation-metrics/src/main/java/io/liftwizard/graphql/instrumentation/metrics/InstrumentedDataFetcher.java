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

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletionStage;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import com.codahale.metrics.MetricRegistry;
import com.codahale.metrics.Timer.Context;
import com.codahale.metrics.annotation.ExceptionMetered;
import com.codahale.metrics.annotation.Metered;
import com.codahale.metrics.annotation.Timed;
import graphql.schema.DataFetcher;
import graphql.schema.DataFetchingEnvironment;
import io.liftwizard.graphql.data.fetcher.async.LiftwizardAsyncDataFetcher;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.ImmutableList;

public class InstrumentedDataFetcher<T>
	implements DataFetcher<T>
{
	@Nonnull
	private final Clock clock;

	@Nonnull
	private final DataFetcher<T> dataFetcher;

	@Nonnull
	private final ImmutableList<MetricScope> metricScopes;

	public InstrumentedDataFetcher(
		@Nonnull MetricRegistry metricRegistry,
		@Nonnull Clock clock,
		@Nonnull DataFetcher<T> dataFetcher,
		@Nonnull String fieldName,
		@Nonnull String typeName,
		@Nonnull String path
	)
	{
		Objects.requireNonNull(metricRegistry);
		this.clock = Objects.requireNonNull(clock);
		this.dataFetcher = Objects.requireNonNull(dataFetcher);
		Objects.requireNonNull(typeName);
		Objects.requireNonNull(fieldName);
		Objects.requireNonNull(path);

		DataFetcher<?> annotatedDataFetcher = LiftwizardAsyncDataFetcher.unwrap(dataFetcher);
		Timed timedAnnotation = InstrumentedDataFetcher.getAnnotation(annotatedDataFetcher, Timed.class);
		Metered meteredAnnotation = InstrumentedDataFetcher.getAnnotation(annotatedDataFetcher, Metered.class);
		ExceptionMetered exceptionMeteredAnnotation = InstrumentedDataFetcher.getAnnotation(
			annotatedDataFetcher,
			ExceptionMetered.class
		);
		boolean timed = timedAnnotation != null;
		boolean metered = meteredAnnotation != null;
		boolean exceptionMetered = exceptionMeteredAnnotation != null;

		String fieldMetricName = MetricRegistry.name("liftwizard", "graphql", "field", typeName, fieldName);
		String pathMetricName = MetricRegistry.name("liftwizard", "graphql", "path", path);

		this.metricScopes = Lists.immutable.with(
			MetricScope.forDataFetcher(
				metricRegistry,
				annotatedDataFetcher.getClass(),
				timedAnnotation,
				meteredAnnotation,
				exceptionMeteredAnnotation
			),
			MetricScope.named(metricRegistry, fieldMetricName, timed, metered, exceptionMetered),
			MetricScope.named(metricRegistry, pathMetricName, timed, metered, exceptionMetered)
		);
	}

	@Nullable
	private static <A extends Annotation> A getAnnotation(DataFetcher<?> annotatedDataFetcher, Class<A> annotationClass)
	{
		try
		{
			Method getMethod = annotatedDataFetcher.getClass().getMethod("get", DataFetchingEnvironment.class);
			A methodAnnotation = getMethod.getAnnotation(annotationClass);
			if (methodAnnotation != null)
			{
				return methodAnnotation;
			}
		}
		catch (NoSuchMethodException e)
		{
			throw new RuntimeException(e);
		}

		return annotatedDataFetcher.getClass().getAnnotation(annotationClass);
	}

	@Override
	public T get(DataFetchingEnvironment environment)
		throws Exception
	{
		Instant startTime = this.clock.instant();
		ImmutableList<Context> syncClocks = this.metricScopes
			.collect(MetricScope::startSync)
			.select(Optional::isPresent)
			.collect(Optional::orElseThrow);

		try
		{
			T result = this.dataFetcher.get(environment);
			if (result instanceof CompletionStage<?> completionStage)
			{
				// If a fetcher never returns CompletionStage, we'll never record async timings
				completionStage.whenComplete((success, throwable) ->
				{
					Duration duration = Duration.between(startTime, this.clock.instant());
					this.metricScopes.forEachWith(MetricScope::recordAsync, duration);

					if (throwable != null)
					{
						this.markException();
					}

					this.markResults(success);
				});
			}
			else
			{
				this.markResults(result);
			}

			return result;
		}
		catch (Exception e)
		{
			this.markException();
			throw e;
		}
		finally
		{
			syncClocks.forEach(Context::stop);
		}
	}

	private void markResults(Object result)
	{
		int size = result instanceof Collection<?> collection ? collection.size() : 1;
		this.metricScopes.forEachWith(MetricScope::markResults, size);
	}

	private void markException()
	{
		this.metricScopes.forEach(MetricScope::markException);
	}
}
