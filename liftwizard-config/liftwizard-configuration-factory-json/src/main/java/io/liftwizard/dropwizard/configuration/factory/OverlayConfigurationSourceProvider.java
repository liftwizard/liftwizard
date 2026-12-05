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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Map.Entry;
import java.util.Objects;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dropwizard.configuration.ConfigurationSourceProvider;
import org.eclipse.collections.api.factory.Lists;
import org.eclipse.collections.api.list.ImmutableList;

/**
 * Layers a configuration file onto the base configuration file it names in a top-level {@code "extends"} field.
 *
 * <p>The overlay is deep-merged onto the base: objects merge key by key, while arrays, scalars, and nulls in the overlay replace the base's value. A relative {@code "extends"} path resolves against the overlay file's directory, and the base may itself extend another file. A file without {@code "extends"} is served unchanged.
 *
 * <pre>{@code
 * bootstrap.setConfigurationSourceProvider(
 *     new OverlayConfigurationSourceProvider(
 *         bootstrap.getConfigurationSourceProvider(),
 *         bootstrap.getObjectMapper()));
 * }</pre>
 */
public class OverlayConfigurationSourceProvider
	implements ConfigurationSourceProvider
{
	public static final String EXTENDS_FIELD = "extends";

	private final ConfigurationSourceProvider delegate;
	private final ObjectMapper objectMapper;

	/**
	 * @param objectMapper the application's {@link ObjectMapper}, usually {@code bootstrap.getObjectMapper()}. The provider reads configuration files with a copy that accepts the same json5 syntax as {@link JsonConfigurationFactoryFactory}.
	 */
	public OverlayConfigurationSourceProvider(ConfigurationSourceProvider delegate, ObjectMapper objectMapper)
	{
		this.delegate = Objects.requireNonNull(delegate);
		this.objectMapper = objectMapper.copy();
		JsonConfigurationFactoryFactory.enableJson5ReadFeatures(this.objectMapper);
	}

	@Override
	public InputStream open(String path)
		throws IOException
	{
		byte[] bytes = this.readBytes(path);
		JsonNode tree = this.objectMapper.readTree(bytes);
		if (!(tree instanceof ObjectNode objectNode) || !objectNode.has(EXTENDS_FIELD))
		{
			return new ByteArrayInputStream(bytes);
		}

		JsonNode merged = this.resolve(path, objectNode, Lists.immutable.with(path));
		return new ByteArrayInputStream(this.objectMapper.writeValueAsBytes(merged));
	}

	private JsonNode resolve(String path, ObjectNode overlay, ImmutableList<String> chain)
		throws IOException
	{
		JsonNode extendsNode = overlay.remove(EXTENDS_FIELD);
		if (extendsNode == null)
		{
			return overlay;
		}
		if (!extendsNode.isTextual())
		{
			throw new IOException(
				"Expected \"%s\" in configuration file %s to be a string path, but found: %s".formatted(
					EXTENDS_FIELD,
					path,
					extendsNode
				)
			);
		}

		String basePath = resolveBasePath(path, extendsNode.textValue());
		ImmutableList<String> baseChain = chain.newWith(basePath);
		if (chain.contains(basePath))
		{
			throw new IOException(
				"Configuration overlays extend each other in a cycle: " + baseChain.makeString(" -> ")
			);
		}

		JsonNode baseTree = this.objectMapper.readTree(this.readBytes(basePath));
		if (!(baseTree instanceof ObjectNode baseObject))
		{
			throw new IOException(
				"Expected configuration file %s, extended by %s, to contain a json object, but found: %s".formatted(
					basePath,
					path,
					baseTree.getNodeType()
				)
			);
		}

		JsonNode base = this.resolve(basePath, baseObject, baseChain);
		return merge(base, overlay);
	}

	private byte[] readBytes(String path)
		throws IOException
	{
		try (InputStream inputStream = this.delegate.open(path))
		{
			return inputStream.readAllBytes();
		}
	}

	private static String resolveBasePath(String overlayPath, String extendsPath)
	{
		// Path would collapse the "//" after a URL's scheme, so resolve URLs as URIs instead.
		if (overlayPath.contains("://"))
		{
			return URI.create(overlayPath).resolve(extendsPath).toString();
		}

		Path parent = Path.of(overlayPath).getParent();
		Path basePath = parent == null ? Path.of(extendsPath) : parent.resolve(extendsPath);
		return basePath.normalize().toString();
	}

	private static JsonNode merge(JsonNode base, JsonNode overlay)
	{
		if (!(base instanceof ObjectNode baseObject) || !(overlay instanceof ObjectNode overlayObject))
		{
			return overlay;
		}

		ObjectNode result = baseObject.deepCopy();
		Iterator<Entry<String, JsonNode>> fields = overlayObject.fields();
		while (fields.hasNext())
		{
			Entry<String, JsonNode> field = fields.next();
			JsonNode baseValue = result.get(field.getKey());
			result.set(field.getKey(), baseValue == null ? field.getValue() : merge(baseValue, field.getValue()));
		}
		return result;
	}
}
