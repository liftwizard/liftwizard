import org.eclipse.collections.api.bag.Bag;
import org.eclipse.collections.api.bag.ImmutableBag;
import org.eclipse.collections.api.bag.MutableBag;
import org.eclipse.collections.api.bag.sorted.MutableSortedBag;
import org.eclipse.collections.api.map.MutableMap;
import org.eclipse.collections.impl.bag.mutable.HashBag;
import org.eclipse.collections.impl.bag.strategy.mutable.HashBagWithHashingStrategy;

class Test
{
	void greaterThanOne(MutableBag<String> bag)
	{
		MutableBag<String> duplicates = bag.selectByOccurrences((occurrences) -> occurrences > 1);
	}

	void greaterThanOrEqualToTwo(MutableBag<String> bag)
	{
		MutableBag<String> duplicates = bag.selectByOccurrences((occurrences) -> occurrences >= 2);
	}

	void oneLessThan(MutableBag<String> bag)
	{
		MutableBag<String> duplicates = bag.selectByOccurrences((occurrences) -> 1 < occurrences);
	}

	void twoLessThanOrEqualTo(MutableBag<String> bag)
	{
		MutableBag<String> duplicates = bag.selectByOccurrences((occurrences) -> 2 <= occurrences);
	}

	void bag(Bag<String> bag)
	{
		Bag<String> duplicates = bag.selectByOccurrences((occurrences) -> occurrences > 1);
	}

	void immutableBag(ImmutableBag<String> bag)
	{
		ImmutableBag<String> duplicates = bag.selectByOccurrences((occurrences) -> occurrences > 1);
	}

	void sortedBag(MutableSortedBag<String> bag)
	{
		MutableSortedBag<String> duplicates = bag.selectByOccurrences((occurrences) -> occurrences > 1);
	}

	void keyBag(MutableMap<String, Integer> map)
	{
		MutableBag<String> duplicates = map.keysView().toBag().selectByOccurrences((occurrences) -> occurrences > 1);
	}

	void hashBag(HashBag<String> bag)
	{
		MutableBag<String> duplicates = bag.selectByOccurrences((occurrences) -> occurrences > 1);
	}

	void hashBagWithHashingStrategy(HashBagWithHashingStrategy<String> bag)
	{
		MutableBag<String> duplicates = bag.selectByOccurrences((occurrences) -> occurrences > 1);
	}
}
