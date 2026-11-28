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

package io.liftwizard.dropwizard.configuration.factory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dropwizard.configuration.ConfigurationSourceProvider;
import io.dropwizard.configuration.ResourceConfigurationSourceProvider;
import io.liftwizard.junit.extension.match.json.JsonMatchExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OverlayConfigurationSourceProviderTest
{
	@RegisterExtension
	final JsonMatchExtension jsonMatchExtension = new JsonMatchExtension(this.getClass());

	private final ConfigurationSourceProvider resources = new ResourceConfigurationSourceProvider();
	private final ConfigurationSourceProvider provider = new OverlayConfigurationSourceProvider(
		this.resources,
		new ObjectMapper()
	);

	@Test
	void overlaysMergeOntoTheirBases()
		throws IOException
	{
		this.jsonMatchExtension.assertFileContents(
			this.getClass().getSimpleName() + ".overlay.json",
			this.read(this.provider, "overlay/overlay.json5")
		);
		this.jsonMatchExtension.assertFileContents(
			this.getClass().getSimpleName() + ".chain.json",
			this.read(this.provider, "overlay/chain/child.json5")
		);
		assertThat(this.read(this.provider, "overlay/base.json5")).isEqualTo(
			this.read(this.resources, "overlay/base.json5")
		);
	}

	@Test
	void cyclicExtendsFails()
	{
		assertThatThrownBy(() -> this.provider.open("overlay/cycle-a.json5"))
			.isInstanceOf(IOException.class)
			.hasMessage(
				"Configuration overlays extend each other in a cycle: overlay/cycle-a.json5 -> overlay/cycle-b.json5 -> overlay/cycle-a.json5"
			);
	}

	private String read(ConfigurationSourceProvider configurationSourceProvider, String path)
		throws IOException
	{
		try (InputStream inputStream = configurationSourceProvider.open(path))
		{
			return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
