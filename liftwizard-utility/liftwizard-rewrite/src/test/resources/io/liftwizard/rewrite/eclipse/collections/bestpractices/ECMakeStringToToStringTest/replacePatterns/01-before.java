import org.eclipse.collections.api.LazyIterable;
import org.eclipse.collections.api.RichIterable;
import org.eclipse.collections.api.bag.MutableBag;
import org.eclipse.collections.api.collection.ImmutableCollection;
import org.eclipse.collections.api.collection.MutableCollection;
import org.eclipse.collections.api.list.ImmutableList;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.map.ImmutableMap;
import org.eclipse.collections.api.set.sorted.MutableSortedSet;
import org.eclipse.collections.impl.list.mutable.FastList;

class Test
{
	private MutableList<String> field;

	String lazyIterable(LazyIterable<String> iterable)
	{
		return iterable.makeString("[", ", ", "]");
	}

	String mutableCollection(MutableCollection<String> collection)
	{
		return collection.makeString("[", ", ", "]");
	}

	String immutableCollection(ImmutableCollection<String> collection)
	{
		return collection.makeString("[", ", ", "]");
	}

	String mutableSubtypes(MutableList<String> list, MutableBag<String> bag, MutableSortedSet<String> set)
	{
		return list.makeString("[", ", ", "]") + bag.makeString("[", ", ", "]") + set.makeString("[", ", ", "]");
	}

	String immutableSubtype(ImmutableList<String> list)
	{
		return list.makeString("[", ", ", "]");
	}

	String implementation(FastList<String> list)
	{
		return list.makeString("[", ", ", "]");
	}

	String field()
	{
		return this.field.makeString("[", ", ", "]");
	}

	String chained(ImmutableMap<String, Integer> map)
	{
		return String.format(
			"Expected one of %s.",
			map.keysView()
				.collect((each) -> '"' + each + '"')
				.makeString("[", ", ", "]")
		);
	}

	String views(ImmutableMap<String, Integer> map)
	{
		return map.keysView().makeString("[", ", ", "]") + map.valuesView().makeString("[", ", ", "]") + map.keyValuesView().makeString("[", ", ", "]");
	}

	String richIterableResults(RichIterable<String> iterable)
	{
		return iterable.select(String::isEmpty).makeString("[", ", ", "]") + iterable.reject(String::isEmpty).makeString("[", ", ", "]");
	}
}
