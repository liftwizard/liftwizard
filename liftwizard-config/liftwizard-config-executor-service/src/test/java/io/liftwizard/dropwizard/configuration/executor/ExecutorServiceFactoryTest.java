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

package io.liftwizard.dropwizard.configuration.executor;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import com.codahale.metrics.MetricRegistry;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dropwizard.configuration.ConfigurationException;
import io.dropwizard.configuration.ConfigurationValidationException;
import io.dropwizard.configuration.JsonConfigurationFactory;
import io.dropwizard.configuration.ResourceConfigurationSourceProvider;
import io.dropwizard.jackson.Jackson;
import io.dropwizard.jersey.validation.Validators;
import io.dropwizard.lifecycle.ExecutorServiceManager;
import io.dropwizard.lifecycle.JettyManaged;
import io.dropwizard.lifecycle.setup.LifecycleEnvironment;
import io.dropwizard.util.Duration;
import io.liftwizard.junit.extension.log.marker.LogMarkerTestExtension;
import io.liftwizard.serialization.jackson.config.ObjectMapperConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

class ExecutorServiceFactoryTest
{
	private static final long KEEP_ALIVE_MILLIS = 20;

	@RegisterExtension
	private final LogMarkerTestExtension logMarkerTestExtension = new LogMarkerTestExtension();

	private <T> T getConfiguredType(Class<T> klass, String path)
		throws IOException, ConfigurationException
	{
		var factory = new JsonConfigurationFactory<T>(
			klass,
			Validators.newValidator(),
			ExecutorServiceFactoryTest.newObjectMapper(),
			"dw"
		);
		return factory.build(new ResourceConfigurationSourceProvider(), path);
	}

	@Test
	void executorServiceFactory()
		throws Exception
	{
		ExecutorServiceFactory executorServiceFactory = this.getConfiguredType(
			ExecutorServiceFactory.class,
			"default-executor-service-config-test.json5"
		);
		assertThat(executorServiceFactory).isInstanceOf(ExecutorServiceFactory.class);
	}

	@Test
	void defaultScheduledExecutorServiceFactory()
		throws Exception
	{
		ScheduledExecutorServiceFactory scheduledExecutorServiceFactory = this.getConfiguredType(
			ScheduledExecutorServiceFactory.class,
			"default-executor-service-config-test.json5"
		);
		assertThat(scheduledExecutorServiceFactory).isInstanceOf(DefaultScheduledExecutorServiceFactory.class);
	}

	@Test
	void noopScheduledExecutorServiceFactory()
		throws Exception
	{
		ScheduledExecutorServiceFactory scheduledExecutorServiceFactory = this.getConfiguredType(
			ScheduledExecutorServiceFactory.class,
			"noop-executor-service-config-test.json5"
		);
		assertThat(scheduledExecutorServiceFactory).isInstanceOf(NoopScheduledExecutorServiceFactory.class);
	}

	@Test
	void invalidExecutorServiceFactory()
		throws Exception
	{
		try
		{
			this.getConfiguredType(ExecutorServiceFactory.class, "invalid-executor-service-config-test.json5");
			fail("");
		}
		catch (ConfigurationValidationException e)
		{
			String message = e.getMessage();
			assertThat(message).contains("maxThreads < minThreads");
		}
	}

	@Test
	void poolGrowsToMaxThreadsThenShrinksToMinThreads()
		throws Exception
	{
		var executorServiceFactory = ExecutorServiceFactoryTest.newExecutorServiceFactory("grow-test-%d", 2, 4);
		var lifecycleEnvironment = new LifecycleEnvironment(new MetricRegistry());
		ExecutorService executorService = executorServiceFactory.build(
			lifecycleEnvironment,
			lifecycleEnvironment.getMetricRegistry()
		);
		ThreadPoolExecutor threadPoolExecutor = ExecutorServiceFactoryTest.getThreadPoolExecutor(lifecycleEnvironment);
		try
		{
			var allRunning = new CountDownLatch(4);
			var release = new CountDownLatch(1);
			for (var i = 0; i < 4; i++)
			{
				executorService.execute(() -> ExecutorServiceFactoryTest.block(allRunning, release));
			}

			boolean allTasksRanConcurrently = allRunning.await(5, TimeUnit.SECONDS);
			release.countDown();
			assertThat(allTasksRanConcurrently).isTrue();

			long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
			while (threadPoolExecutor.getPoolSize() > 2 && System.nanoTime() < deadline)
			{
				Thread.onSpinWait();
			}
			// Wait several keepAliveTimes so that any idle thread allowed to time out has done so.
			Thread.sleep(KEEP_ALIVE_MILLIS * 10);
			assertThat(threadPoolExecutor.getPoolSize()).isEqualTo(2);
		}
		finally
		{
			executorService.shutdownNow();
		}
	}

	@Test
	void tasksBeyondMaxThreadsQueueForPoolThreads()
		throws Exception
	{
		var executorServiceFactory = ExecutorServiceFactoryTest.newExecutorServiceFactory("overflow-test-%d", 1, 2);
		var lifecycleEnvironment = new LifecycleEnvironment(new MetricRegistry());
		ExecutorService executorService = executorServiceFactory.build(
			lifecycleEnvironment,
			lifecycleEnvironment.getMetricRegistry()
		);
		ThreadPoolExecutor threadPoolExecutor = ExecutorServiceFactoryTest.getThreadPoolExecutor(lifecycleEnvironment);
		try
		{
			var allRunning = new CountDownLatch(2);
			var release = new CountDownLatch(1);
			for (var i = 0; i < 2; i++)
			{
				executorService.execute(() -> ExecutorServiceFactoryTest.block(allRunning, release));
			}
			assertThat(allRunning.await(5, TimeUnit.SECONDS)).isTrue();

			var overflowThreadName = new CompletableFuture<String>();
			executorService.execute(() -> overflowThreadName.complete(Thread.currentThread().getName()));
			int queuedWhileSaturated = threadPoolExecutor.getQueue().size();
			int poolSizeWhileSaturated = threadPoolExecutor.getPoolSize();
			release.countDown();

			assertThat(queuedWhileSaturated).isEqualTo(1);
			assertThat(poolSizeWhileSaturated).isEqualTo(2);
			assertThat(overflowThreadName.get(5, TimeUnit.SECONDS)).startsWith("overflow-test-");
		}
		finally
		{
			executorService.shutdownNow();
		}
	}

	private static ExecutorServiceFactory newExecutorServiceFactory(String nameFormat, int minThreads, int maxThreads)
	{
		var executorServiceFactory = new ExecutorServiceFactory();
		executorServiceFactory.setNameFormat(nameFormat);
		executorServiceFactory.setMinThreads(minThreads);
		executorServiceFactory.setMaxThreads(maxThreads);
		executorServiceFactory.setKeepAliveTime(Duration.milliseconds(KEEP_ALIVE_MILLIS));
		return executorServiceFactory;
	}

	private static ThreadPoolExecutor getThreadPoolExecutor(LifecycleEnvironment lifecycleEnvironment)
	{
		var jettyManaged = (JettyManaged) lifecycleEnvironment.getManagedObjects().getFirst();
		var executorServiceManager = (ExecutorServiceManager) jettyManaged.getManaged();
		return (ThreadPoolExecutor) executorServiceManager.getExecutor();
	}

	private static void block(CountDownLatch running, CountDownLatch release)
	{
		running.countDown();
		try
		{
			release.await();
		}
		catch (InterruptedException e)
		{
			Thread.currentThread().interrupt();
		}
	}

	private static ObjectMapper newObjectMapper()
	{
		ObjectMapper objectMapper = Jackson.newObjectMapper();
		ObjectMapperConfig.configure(objectMapper);
		return objectMapper;
	}
}
