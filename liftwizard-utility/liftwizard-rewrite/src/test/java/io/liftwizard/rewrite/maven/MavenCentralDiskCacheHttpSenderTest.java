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

package io.liftwizard.rewrite.maven;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.io.TempDir;
import org.openrewrite.ExecutionContext;
import org.openrewrite.HttpSenderExecutionContextView;
import org.openrewrite.ipc.http.HttpSender;
import org.openrewrite.maven.tree.MavenRepository;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;

class MavenCentralDiskCacheHttpSenderTest
{
	private static final String CENTRAL = "https://repo.maven.apache.org/maven2/";
	private static final String POM = CENTRAL + "io/dropwizard/dropwizard-core/3.0.17/dropwizard-core-3.0.17.pom";

	@TempDir
	Path cacheDirectory;

	private final List<String> sent = new ArrayList<>();

	@Test
	void servesReleasePomsFromDiskAfterTheFirstDownload()
		throws IOException
	{
		HttpSender sender = new MavenCentralDiskCacheHttpSender(this.respondingWith(200), this.cacheDirectory);

		assertThat(this.body(sender.get(POM))).isEqualTo("200 " + POM);
		assertThat(this.body(sender.get(POM))).isEqualTo("200 " + POM);

		assertThat(this.sent).containsExactly(POM);
		assertThat(
			Files.readString(
				this.cacheDirectory.resolve("io/dropwizard/dropwizard-core/3.0.17/dropwizard-core-3.0.17.pom")
			)
		).isEqualTo("200 " + POM);
	}

	@Test
	void sendsEverythingElseEveryTime()
	{
		HttpSender found = new MavenCentralDiskCacheHttpSender(this.respondingWith(200), this.cacheDirectory);
		HttpSender missing = new MavenCentralDiskCacheHttpSender(this.respondingWith(404), this.cacheDirectory);
		String metadata = CENTRAL + "io/dropwizard/dropwizard-core/maven-metadata.xml";
		String snapshot = CENTRAL + "io/liftwizard/liftwizard-bom/3.0.0-SNAPSHOT/liftwizard-bom-3.0.0-SNAPSHOT.pom";
		String otherRepository =
			"https://repo.example.com/maven2/io/dropwizard/dropwizard-core/3.0.17/dropwizard-core-3.0.17.pom";

		List<String> received = new ArrayList<>();
		for (int i = 0; i < 2; i++)
		{
			received.add(this.body(found.get(metadata)));
			received.add(this.body(found.get(snapshot)));
			received.add(this.body(found.get(otherRepository)));
			received.add(this.body(missing.get(POM)));
			received.add(this.body(found.head(POM)));
		}

		assertThat(received).containsExactly(
			"200 " + metadata,
			"200 " + snapshot,
			"200 " + otherRepository,
			"404 " + POM,
			"200 " + POM,
			"200 " + metadata,
			"200 " + snapshot,
			"200 " + otherRepository,
			"404 " + POM,
			"200 " + POM
		);
		assertThat(this.sent).containsExactly(
			metadata,
			snapshot,
			otherRepository,
			POM,
			POM,
			metadata,
			snapshot,
			otherRepository,
			POM,
			POM
		);
		assertThat(this.cacheDirectory).isEmptyDirectory();
	}

	private HttpSender respondingWith(int code)
	{
		return (request) ->
		{
			String url = request.getUrl().toString();
			this.sent.add(url);
			byte[] body = (code + " " + url).getBytes(StandardCharsets.UTF_8);
			return new HttpSender.Response(code, new ByteArrayInputStream(body), () ->
			{
			});
		};
	}

	private String body(HttpSender.Request.Builder request)
	{
		try (HttpSender.Response response = request.send())
		{
			return new String(response.getBodyAsBytes(), StandardCharsets.UTF_8);
		}
	}

	/**
	 * Keeps the release POMs and Gradle module files that tests download from Maven Central in a directory, and serves later requests for them from there, since a release's files on Central never change.
	 *
	 * <p>OpenRewrite's own local repository lookup cannot stand in for this: it skips a POM whose jar is missing, and tests only download POMs. Everything other than a successful GET of a release {@code .pom} or {@code .module} file on Central goes to the delegate every time.
	 */
	public static class MavenCentralDiskCacheHttpSender
		implements HttpSender
	{
		private static final String CENTRAL = MavenRepository.MAVEN_CENTRAL.getUri() + "/";
		private static final Runnable NOTHING_TO_CLOSE = () ->
		{
		};

		private final HttpSender delegate;
		private final Path cacheDirectory;

		MavenCentralDiskCacheHttpSender(HttpSender delegate, Path cacheDirectory)
		{
			this.delegate = Objects.requireNonNull(delegate);
			this.cacheDirectory = Objects.requireNonNull(cacheDirectory);
		}

		@Override
		public Response send(Request request)
		{
			Path cachedFile = this.getCachedFile(request);
			if (cachedFile == null)
			{
				return this.delegate.send(request);
			}

			try
			{
				if (Files.isRegularFile(cachedFile))
				{
					return new Response(
						200,
						new ByteArrayInputStream(Files.readAllBytes(cachedFile)),
						NOTHING_TO_CLOSE
					);
				}

				Response response = this.delegate.send(request);
				if (!response.isSuccessful())
				{
					return response;
				}

				byte[] body;
				try (response)
				{
					body = response.getBodyAsBytes();
				}
				this.write(cachedFile, body);
				return new Response(
					response.getCode(),
					new ByteArrayInputStream(body),
					response.getHeaders(),
					NOTHING_TO_CLOSE
				);
			}
			catch (IOException e)
			{
				throw new UncheckedIOException("Could not cache " + request.getUrl() + " in " + cachedFile, e);
			}
		}

		private @Nullable Path getCachedFile(Request request)
		{
			String url = request.getUrl().toString();
			boolean releaseFileOnCentral =
				request.getMethod() == Method.GET &&
				url.startsWith(CENTRAL) &&
				!url.contains("-SNAPSHOT/") &&
				(url.endsWith(".pom") || url.endsWith(".module"));
			return releaseFileOnCentral ? this.cacheDirectory.resolve(url.substring(CENTRAL.length())) : null;
		}

		/**
		 * Writes through a temporary file, so tests running in parallel never read a partly written file.
		 */
		private void write(Path cachedFile, byte[] body)
			throws IOException
		{
			Path directory = cachedFile.getParent();
			Files.createDirectories(directory);
			Path temporaryFile = Files.createTempFile(directory, cachedFile.getFileName().toString(), ".tmp");
			Files.write(temporaryFile, body);
			Files.move(temporaryFile, cachedFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	/**
	 * Sends what recipes download through {@link RewriteTest}'s default {@link ExecutionContext} through a {@link MavenCentralDiskCacheHttpSender}, so the POMs that {@code pomXml} sources resolve come from Maven Central once per machine instead of once per test JVM. The cache lives under {@code ~/.m2/repository}, which CI already caches. Registered through {@code META-INF/services}.
	 */
	public static class MavenCentralDiskCacheExtension
		implements BeforeAllCallback
	{
		private static final Path CACHE_DIRECTORY = Path.of(
			System.getProperty("user.home"),
			".m2",
			"repository",
			".openrewrite-test-downloads"
		);

		@Override
		public void beforeAll(ExtensionContext context)
		{
			RewriteTest.defaultExecutionContextCustomizers.putIfAbsent(
				MavenCentralDiskCacheExtension.class,
				MavenCentralDiskCacheExtension::cacheDownloads
			);
		}

		private static void cacheDownloads(ExecutionContext executionContext)
		{
			HttpSenderExecutionContextView view = HttpSenderExecutionContextView.view(executionContext);
			view.setHttpSender(new MavenCentralDiskCacheHttpSender(view.getHttpSender(), CACHE_DIRECTORY));
		}
	}
}
