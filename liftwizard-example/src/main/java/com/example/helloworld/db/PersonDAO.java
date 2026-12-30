package com.example.helloworld.db;

import java.util.Optional;

import com.example.helloworld.core.generated.Person;
import com.example.helloworld.core.generated.PersonFinder;
import com.example.helloworld.core.generated.PersonList;
import com.gs.fw.common.mithra.MithraManagerProvider;

public class PersonDAO
{
	public Optional<Person> findById(Long id)
	{
		return Optional.ofNullable(PersonFinder.findOne(PersonFinder.id().eq(id)));
	}

	public Person create(Person person)
	{
		MithraManagerProvider.getMithraManager().executeTransactionalCommand((tx) ->
		{
			person.insert();
			return null;
		});
		return person;
	}

	public PersonList findAll()
	{
		return PersonFinder.findMany(PersonFinder.all());
	}
}
