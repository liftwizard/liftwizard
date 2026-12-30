package com.example.helloworld;

import com.example.helloworld.core.generated.Person;
import com.gs.fw.common.mithra.MithraManagerProvider;
import io.dropwizard.testing.ResourceHelpers;
import io.liftwizard.junit.extension.app.LiftwizardAppExtension;
import io.liftwizard.reladomo.test.extension.ReladomoPurgeAllExtension;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Each repetition starts a new app in the same JVM. Only {@code ManagedReladomoCleanup} drops the previous app's cached primary key batch, so without it the second app's first insert would not get id 1.
 */
class ReladomoBundleRestartTest
{
	private static final String CONFIG_PATH = ResourceHelpers.resourceFilePath("test-example.json5");

	@RegisterExtension
	@Order(1)
	final LiftwizardAppExtension<HelloWorldConfiguration> dropwizardAppExtension = new LiftwizardAppExtension<>(
		HelloWorldApplication.class,
		CONFIG_PATH
	);

	@RegisterExtension
	@Order(2)
	final BeforeEachCallback dbMigrateRule = (context) ->
		this.dropwizardAppExtension.getApplication().run("db", "migrate", CONFIG_PATH);

	@RegisterExtension
	@Order(3)
	final ReladomoPurgeAllExtension purgeAllExtension = new ReladomoPurgeAllExtension();

	@RepeatedTest(2)
	void firstInsertAfterRestartGetsIdOne()
	{
		long personId = MithraManagerProvider.getMithraManager().executeTransactionalCommand((tx) ->
		{
			var person = new Person();
			person.setFullName("Inserted after restart");
			person.setJobTitle("Job Title");
			person.insert();
			return person.getId();
		});

		assertThat(personId).isEqualTo(1L);
	}
}
