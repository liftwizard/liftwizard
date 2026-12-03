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

import java.util.concurrent.LinkedTransferQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * An unbounded work queue that makes {@link ThreadPoolExecutor} add threads up to its maximum pool size before it queues anything.
 *
 * <p>
 * ThreadPoolExecutor only starts a thread beyond its core size when {@link #offer(Runnable)} returns false. This queue accepts an offered task only when an idle worker is already waiting to take it, so the executor grows instead of queueing. Once the pool is at its maximum size, the executor rejects the task and {@link #rejectedExecution(Runnable, ThreadPoolExecutor)} queues it for the next free worker.
 */
final class GrowBeforeQueueingWorkQueue
	extends LinkedTransferQueue<Runnable>
	implements RejectedExecutionHandler
{
	@Override
	public boolean offer(Runnable task)
	{
		return this.tryTransfer(task);
	}

	/**
	 * Like {@link java.util.concurrent.SynchronousQueue}, {@link #offer(Runnable)} never holds a task, so report no capacity. This also keeps Dropwizard's {@code ExecutorServiceBuilder} from warning that maxThreads conflicts with an unbounded queue.
	 */
	@Override
	public int remainingCapacity()
	{
		return 0;
	}

	@Override
	public void rejectedExecution(Runnable task, ThreadPoolExecutor executor)
	{
		if (executor.isShutdown())
		{
			throw new RejectedExecutionException("Task " + task + " rejected from shut down " + executor);
		}
		super.offer(task);
		// The executor may have shut down and run out of workers between the check above and the offer.
		if (executor.isShutdown() && this.remove(task))
		{
			throw new RejectedExecutionException("Task " + task + " rejected from shut down " + executor);
		}
	}
}
