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
		MutableBag<String> duplicates = bag.selectDuplicates();
	}

	void greaterThanOrEqualToTwo(MutableBag<String> bag)
	{
		MutableBag<String> duplicates = bag.selectDuplicates();
	}

	void oneLessThan(MutableBag<String> bag)
	{
		MutableBag<String> duplicates = bag.selectDuplicates();
	}

	void twoLessThanOrEqualTo(MutableBag<String> bag)
	{
		MutableBag<String> duplicates = bag.selectDuplicates();
	}

	void bag(Bag<String> bag)
	{
		Bag<String> duplicates = bag.selectDuplicates();
	}

	void immutableBag(ImmutableBag<String> bag)
	{
		ImmutableBag<String> duplicates = bag.selectDuplicates();
	}

	void sortedBag(MutableSortedBag<String> bag)
	{
		MutableSortedBag<String> duplicates = bag.selectDuplicates();
	}

	void keyBag(MutableMap<String, Integer> map)
	{
		MutableBag<String> duplicates = map.keysView().toBag().selectDuplicates();
	}

	void hashBag(HashBag<String> bag)
	{
		MutableBag<String> duplicates = bag.selectDuplicates();
	}

	void hashBagWithHashingStrategy(HashBagWithHashingStrategy<String> bag)
	{
		MutableBag<String> duplicates = bag.selectDuplicates();
	}
}
