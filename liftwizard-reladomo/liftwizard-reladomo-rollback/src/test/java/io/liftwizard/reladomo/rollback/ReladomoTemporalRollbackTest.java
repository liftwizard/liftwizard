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

package io.liftwizard.reladomo.rollback;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import com.example.helloworld.core.generated.Person;
import com.example.helloworld.core.generated.PersonFinder;
import com.gs.fw.common.mithra.MithraList;
import com.gs.fw.common.mithra.MithraManagerProvider;
import io.liftwizard.junit.extension.log.marker.LogMarkerTestExtension;
import io.liftwizard.reladomo.test.extension.ExecuteSqlExtension;
import io.liftwizard.reladomo.test.extension.ReladomoInitializeExtension;
import io.liftwizard.reladomo.test.extension.ReladomoLoadDataExtension;
import io.liftwizard.reladomo.test.extension.ReladomoPurgeAllExtension;
import io.liftwizard.reladomo.test.extension.ReladomoTestFile;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

class ReladomoTemporalRollbackTest
{
	private static final Instant ROLLBACK_DATE = LocalDateTime.of(2024, 6, 1, 0, 0, 0).toInstant(ZoneOffset.UTC);

	@RegisterExtension
	@Order(1)
	final ExecuteSqlExtension executeSqlExtension = new ExecuteSqlExtension();

	@RegisterExtension
	@Order(2)
	final ReladomoInitializeExtension initializeExtension = new ReladomoInitializeExtension(
		"reladomo-runtime-configuration/TestReladomoRuntimeConfiguration.xml"
	);

	@RegisterExtension
	@Order(3)
	final ReladomoPurgeAllExtension purgeAllExtension = new ReladomoPurgeAllExtension();

	@RegisterExtension
	@Order(4)
	final ReladomoLoadDataExtension loadDataExtension = new ReladomoLoadDataExtension();

	@RegisterExtension
	@Order(5)
	final LogMarkerTestExtension logMarkerExtension = new LogMarkerTestExtension();

	@Test
	@ReladomoTestFile("test-data/rollback-test-data.txt")
	void rollbackPurgesFutureVersionsAndRestoresSupersededVersions()
	{
		// Verify initial state using edge point to see all versions
		MithraList<Person> allPersonsBefore = PersonFinder.findMany(PersonFinder.system().equalsEdgePoint());
		assertThat(allPersonsBefore).hasSize(3);

		// Perform rollback to June 1, 2024
		var rollback = new ReladomoTemporalRollback(ROLLBACK_DATE);
		rollback.rollbackAllTables();

		// Clear cache to ensure we read from database
		MithraManagerProvider.getMithraManager().clearAllQueryCaches();

		// Verify state after rollback
		MithraList<Person> allPersonsAfter = PersonFinder.findMany(PersonFinder.system().equalsEdgePoint());

		// Should have 2 persons: Alice and Bob (Charlie was created after rollback date)
		assertThat(allPersonsAfter).hasSize(2);

		// Alice should still be active (unchanged)
		Person alice = PersonFinder.findOne(PersonFinder.id().eq(1L).and(PersonFinder.system().equalsEdgePoint()));
		assertThat(alice).isNotNull();
		assertThat(alice.getFullName()).isEqualTo("Alice");
		assertThat(alice.getSystemFrom().toInstant()).isEqualTo(Instant.parse("2024-01-01T00:00:00Z"));
		assertThat(alice.getSystemTo()).isEqualTo(PersonFinder.systemTo().getAsOfAttributeInfinity());

		// Bob should now be active (system_to restored to infinity)
		Person bob = PersonFinder.findOne(PersonFinder.id().eq(2L).and(PersonFinder.system().equalsEdgePoint()));
		assertThat(bob).isNotNull();
		assertThat(bob.getFullName()).isEqualTo("Bob");
		// Bob's system_to should now be infinity (restored from 2024-06-15)
		assertThat(bob.getSystemTo()).isEqualTo(PersonFinder.systemTo().getAsOfAttributeInfinity());

		// Charlie should not exist (purged because created after rollback date)
		Person charlie = PersonFinder.findOne(PersonFinder.id().eq(3L).and(PersonFinder.system().equalsEdgePoint()));
		assertThat(charlie).isNull();
	}

	@Test
	@ReladomoTestFile("test-data/rollback-test-data.txt")
	void rollbackWithNoChangesNeeded()
	{
		// Rollback to a date in the future - nothing should change
		Instant futureDate = LocalDateTime.of(2025, 1, 1, 0, 0, 0).toInstant(ZoneOffset.UTC);

		MithraList<Person> allPersonsBefore = PersonFinder.findMany(PersonFinder.system().equalsEdgePoint());
		int countBefore = allPersonsBefore.size();

		var rollback = new ReladomoTemporalRollback(futureDate);
		rollback.rollbackAllTables();

		MithraManagerProvider.getMithraManager().clearAllQueryCaches();

		MithraList<Person> allPersonsAfter = PersonFinder.findMany(PersonFinder.system().equalsEdgePoint());
		assertThat(allPersonsAfter).hasSize(countBefore);
	}

	@Test
	@ReladomoTestFile("test-data/rollback-superseded-with-successor-test-data.txt")
	void rollbackRestoresSupersededVersionAfterPurgingItsSuccessor()
	{
		new ReladomoTemporalRollback(ROLLBACK_DATE).rollbackAllTables();

		MithraManagerProvider.getMithraManager().clearAllQueryCaches();

		MithraList<Person> allPersonsAfter = PersonFinder.findMany(PersonFinder.system().equalsEdgePoint());
		allPersonsAfter.setOrderBy(
			PersonFinder.id().ascendingOrderBy().and(PersonFinder.systemFrom().ascendingOrderBy())
		);
		assertThat(allPersonsAfter)
			.extracting(Person::getId, Person::getJobTitle, Person::getSystemFrom, Person::getSystemTo)
			.containsExactly(
				tuple(
					1L,
					"Engineer",
					timestamp("2024-01-01T00:00:00Z"),
					PersonFinder.systemTo().getAsOfAttributeInfinity()
				),
				tuple(2L, "Engineer", timestamp("2023-01-01T00:00:00Z"), timestamp("2024-01-01T00:00:00Z")),
				tuple(
					2L,
					"Manager",
					timestamp("2024-01-01T00:00:00Z"),
					PersonFinder.systemTo().getAsOfAttributeInfinity()
				)
			);
	}

	@Test
	@ReladomoTestFile("test-data/rollback-test-data.txt")
	void rollbackUpdatesCachedObjects()
	{
		Person bobBefore = PersonFinder.findOne(PersonFinder.id().eq(2L).and(PersonFinder.system().equalsEdgePoint()));
		assertThat(bobBefore.getSystemTo()).isEqualTo(timestamp("2024-06-15T12:00:00Z"));

		new ReladomoTemporalRollback(ROLLBACK_DATE).rollbackAllTables();

		MithraList<Person> allPersonsAfter = PersonFinder.findMany(PersonFinder.system().equalsEdgePoint());
		allPersonsAfter.setOrderBy(PersonFinder.id().ascendingOrderBy());
		assertThat(allPersonsAfter)
			.extracting(Person::getId, Person::getSystemFrom, Person::getSystemTo)
			.containsExactly(
				tuple(1L, timestamp("2024-01-01T00:00:00Z"), PersonFinder.systemTo().getAsOfAttributeInfinity()),
				tuple(2L, timestamp("2024-01-01T00:00:00Z"), PersonFinder.systemTo().getAsOfAttributeInfinity())
			);

		Person currentBob = PersonFinder.findOne(PersonFinder.id().eq(2L));
		assertThat(currentBob).isNotNull();
		assertThat(currentBob.getFullName()).isEqualTo("Bob");
	}

	@Test
	@ReladomoTestFile("test-data/rollback-test-data.txt")
	void rollbackIsUndoneWhenOuterTransactionRollsBack()
	{
		assertThatThrownBy(() ->
			MithraManagerProvider.getMithraManager().executeTransactionalCommand((tx) ->
			{
				new ReladomoTemporalRollback(ROLLBACK_DATE).rollbackAllTables();
				// A query flushes the buffered rollback writes to the database before the outer transaction ends.
				PersonFinder.findMany(PersonFinder.system().equalsEdgePoint()).forceResolve();
				throw new IllegalStateException("Roll back the outer transaction");
			})
		)
			.isInstanceOf(IllegalStateException.class)
			.hasMessage("Roll back the outer transaction");

		MithraManagerProvider.getMithraManager().clearAllQueryCaches();

		MithraList<Person> allPersonsAfter = PersonFinder.findMany(PersonFinder.system().equalsEdgePoint());
		allPersonsAfter.setOrderBy(PersonFinder.id().ascendingOrderBy());
		assertThat(allPersonsAfter)
			.extracting(Person::getId, Person::getFullName, Person::getSystemFrom, Person::getSystemTo)
			.containsExactly(
				tuple(
					1L,
					"Alice",
					timestamp("2024-01-01T00:00:00Z"),
					PersonFinder.systemTo().getAsOfAttributeInfinity()
				),
				tuple(2L, "Bob", timestamp("2024-01-01T00:00:00Z"), timestamp("2024-06-15T12:00:00Z")),
				tuple(
					3L,
					"Charlie",
					timestamp("2024-07-01T00:00:00Z"),
					PersonFinder.systemTo().getAsOfAttributeInfinity()
				)
			);
	}

	private static Timestamp timestamp(String instant)
	{
		return Timestamp.from(Instant.parse(instant));
	}
}
