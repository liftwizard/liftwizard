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

package io.liftwizard.dropwizard.bundle.reladomo;

import com.gs.fw.common.mithra.MithraManagerProvider;
import io.dropwizard.lifecycle.Managed;

public class ManagedReladomoCleanup
	implements Managed
{
	@Override
	public void start()
	{
	}

	@Override
	public void stop()
	{
		// Drops cached simulated sequence and max-from-table batches, so the next app takes primary keys from its own database.
		MithraManagerProvider.getMithraManager().cleanUpPrimaryKeyGenerators();
		// Resets every initialized Finder's portal, with its caches and connection manager, and forgets the cache controllers, so the next app's runtime configuration initializes every class again.
		MithraManagerProvider.getMithraManager().cleanUpRuntimeCacheControllers();
	}

	@Override
	public String toString()
	{
		return ManagedReladomoCleanup.class.getSimpleName();
	}
}
