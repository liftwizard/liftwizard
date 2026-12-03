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

import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import javax.validation.Valid;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;

import com.codahale.metrics.InstrumentedExecutorService;
import com.codahale.metrics.MetricRegistry;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.dropwizard.lifecycle.setup.LifecycleEnvironment;
import io.dropwizard.setup.Environment;
import io.dropwizard.util.Duration;
import io.dropwizard.validation.MinDuration;
import io.dropwizard.validation.ValidationMethod;

/**
 * Configures a Dropwizard-managed, instrumented {@link ExecutorService}.
 *
 * <p>
 * The pool keeps {@code minThreads} threads alive when idle (unless {@code allowCoreThreadTimeOut} is set), starts new threads up to {@code maxThreads} while all existing threads are busy, and queues tasks without bound once all {@code maxThreads} threads are busy. Threads above {@code minThreads} stop after {@code keepAliveTime} idle.
 */
public class ExecutorServiceFactory
{
	@Valid
	@NotNull
	private String nameFormat;

	@Min(0)
	private int minThreads;

	@Min(1)
	private int maxThreads = 1;

	private boolean allowCoreThreadTimeOut;

	@NotNull
	@MinDuration(value = 0, unit = TimeUnit.MILLISECONDS, inclusive = false)
	private Duration keepAliveTime = Duration.seconds(60);

	@NotNull
	@MinDuration(value = 0, unit = TimeUnit.MILLISECONDS, inclusive = false)
	private Duration shutdownTime = Duration.seconds(5);

	@ValidationMethod(message = "maxThreads < minThreads")
	@JsonIgnore
	public boolean isValidPoolSize()
	{
		return this.minThreads <= this.maxThreads;
	}

	@JsonIgnore
	public ExecutorService build(Environment environment)
	{
		return this.build(environment.lifecycle(), environment.metrics());
	}

	@JsonIgnore
	public ExecutorService build(LifecycleEnvironment environment, MetricRegistry metricRegistry)
	{
		// Dropwizard's default unbounded LinkedBlockingQueue never lets ThreadPoolExecutor grow past minThreads.
		// This queue grows the pool to maxThreads first and queues only the tasks that arrive while it is full.
		var workQueue = new GrowBeforeQueueingWorkQueue();
		ExecutorService executorService = environment
			.executorService(this.nameFormat)
			.minThreads(this.minThreads)
			.maxThreads(this.maxThreads)
			.allowCoreThreadTimeOut(this.allowCoreThreadTimeOut)
			.workQueue(workQueue)
			.rejectedExecutionHandler(workQueue)
			.keepAliveTime(this.keepAliveTime)
			.shutdownTime(this.shutdownTime)
			.build();
		return new InstrumentedExecutorService(executorService, metricRegistry, this.nameFormat);
	}

	@JsonProperty
	public String getNameFormat()
	{
		return this.nameFormat;
	}

	@JsonProperty
	public void setNameFormat(String nameFormat)
	{
		this.nameFormat = nameFormat;
	}

	@JsonProperty
	public int getMinThreads()
	{
		return this.minThreads;
	}

	@JsonProperty
	public void setMinThreads(int minThreads)
	{
		this.minThreads = minThreads;
	}

	@JsonProperty
	public int getMaxThreads()
	{
		return this.maxThreads;
	}

	@JsonProperty
	public void setMaxThreads(int maxThreads)
	{
		this.maxThreads = maxThreads;
	}

	@JsonProperty
	public boolean isAllowCoreThreadTimeOut()
	{
		return this.allowCoreThreadTimeOut;
	}

	@JsonProperty
	public void setAllowCoreThreadTimeOut(boolean allowCoreThreadTimeOut)
	{
		this.allowCoreThreadTimeOut = allowCoreThreadTimeOut;
	}

	@JsonProperty
	public Duration getKeepAliveTime()
	{
		return this.keepAliveTime;
	}

	@JsonProperty
	public void setKeepAliveTime(Duration keepAliveTime)
	{
		this.keepAliveTime = keepAliveTime;
	}

	@JsonProperty
	public Duration getShutdownTime()
	{
		return this.shutdownTime;
	}

	@JsonProperty
	public void setShutdownTime(Duration shutdownTime)
	{
		this.shutdownTime = shutdownTime;
	}
}
