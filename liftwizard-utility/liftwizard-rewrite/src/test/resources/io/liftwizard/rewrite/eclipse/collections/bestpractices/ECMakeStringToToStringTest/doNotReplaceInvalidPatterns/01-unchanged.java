import org.eclipse.collections.api.RichIterable;
import org.eclipse.collections.api.list.MutableList;
import org.eclipse.collections.api.map.ImmutableMap;
import org.eclipse.collections.api.map.MutableMap;
import org.eclipse.collections.impl.list.Interval;
import org.eclipse.collections.impl.list.mutable.FastList;

class Test
{
	void otherArguments(MutableList<String> list, String separator)
	{
		String noArguments = list.makeString();
		String separatorOnly = list.makeString(", ");
		String otherStart = list.makeString("(", ", ", "]");
		String otherSeparator = list.makeString("[", ",", "]");
		String otherEnd = list.makeString("[", ", ", ")");
		String variable = list.makeString("[", separator, "]");
	}

	void otherToString(
		RichIterable<String> iterable,
		MutableMap<String, String> mutableMap,
		ImmutableMap<String, String> immutableMap,
		Interval interval
	)
	{
		String fromIterable = iterable.makeString("[", ", ", "]");
		String fromMutableMap = mutableMap.makeString("[", ", ", "]");
		String fromImmutableMap = immutableMap.makeString("[", ", ", "]");
		String fromMapSelect = mutableMap.select((key, value) -> key.equals(value)).makeString("[", ", ", "]");
		String fromTap = iterable.tap(String::length).makeString("[", ", ", "]");
		String fromInterval = interval.makeString("[", ", ", "]");
	}

	static class CustomList
		extends FastList<String>
	{
		@Override
		public String toString()
		{
			return this.makeString("[", ", ", "]");
		}

		String unqualified()
		{
			return makeString("[", ", ", "]");
		}

		String qualifiedThis()
		{
			return CustomList.this.makeString("[", ", ", "]");
		}

		String fromSuper()
		{
			return super.makeString("[", ", ", "]");
		}
	}
}
