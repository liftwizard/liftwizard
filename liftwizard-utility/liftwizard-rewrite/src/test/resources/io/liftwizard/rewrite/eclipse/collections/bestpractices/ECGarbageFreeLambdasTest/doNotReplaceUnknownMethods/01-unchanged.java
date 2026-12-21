import org.eclipse.collections.api.list.MutableList;

class TestUnknownMethod
{
	MutableList<String> strings;
	String tableName;

	void all()
	{
		strings.collect((s) -> missingMethod(s, tableName));
		strings.collect((s) -> MissingType.missingMethod(s, tableName));
	}
}
