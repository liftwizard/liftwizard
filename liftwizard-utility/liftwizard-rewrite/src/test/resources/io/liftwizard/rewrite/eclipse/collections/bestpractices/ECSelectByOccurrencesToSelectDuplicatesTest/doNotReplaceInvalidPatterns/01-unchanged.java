import org.eclipse.collections.api.bag.MutableBag;
import org.eclipse.collections.api.block.predicate.primitive.IntPredicate;

class Test
{
	private int threshold = 1;

	void test(MutableBag<String> bag, IntPredicate predicate)
	{
		MutableBag<String> unique = bag.selectByOccurrences((occurrences) -> occurrences == 1);
		MutableBag<String> greaterThanTwo = bag.selectByOccurrences((occurrences) -> occurrences > 2);
		MutableBag<String> greaterThanOrEqualToOne = bag.selectByOccurrences((occurrences) -> occurrences >= 1);
		MutableBag<String> lessThanOne = bag.selectByOccurrences((occurrences) -> occurrences < 1);
		MutableBag<String> greaterThanField = bag.selectByOccurrences((occurrences) -> occurrences > this.threshold);
		MutableBag<String> fromPredicate = bag.selectByOccurrences(predicate);
	}
}
