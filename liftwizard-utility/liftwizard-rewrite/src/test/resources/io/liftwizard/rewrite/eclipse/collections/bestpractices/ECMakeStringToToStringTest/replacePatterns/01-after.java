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
		return iterable.toString();
	}

	String mutableCollection(MutableCollection<String> collection)
	{
		return collection.toString();
	}

	String immutableCollection(ImmutableCollection<String> collection)
	{
		return collection.toString();
	}

	String mutableSubtypes(MutableList<String> list, MutableBag<String> bag, MutableSortedSet<String> set)
	{
		return list.toString() + bag.toString() + set.toString();
	}

	String immutableSubtype(ImmutableList<String> list)
	{
		return list.toString();
	}

	String implementation(FastList<String> list)
	{
		return list.toString();
	}

	String field()
	{
		return this.field.toString();
	}

	String chained(ImmutableMap<String, Integer> map)
	{
		return String.format(
			"Expected one of %s.",
			map.keysView()
				.collect((each) -> '"' + each + '"')
				.toString()
		);
	}

	String views(ImmutableMap<String, Integer> map)
	{
		return map.keysView().toString() + map.valuesView().toString() + map.keyValuesView().toString();
	}

	String richIterableResults(RichIterable<String> iterable)
	{
		return iterable.select(String::isEmpty).toString() + iterable.reject(String::isEmpty).toString();
	}
}
