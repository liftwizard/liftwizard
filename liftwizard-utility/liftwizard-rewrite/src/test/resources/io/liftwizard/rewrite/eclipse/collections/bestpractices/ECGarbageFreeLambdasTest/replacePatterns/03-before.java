import java.util.Objects;

import org.eclipse.collections.api.list.MutableList;

class TestMethodTakingParameterFirst
{
	MutableList<String> strings;
	String tableName;
	int width;

	void all()
	{
		strings.collect((s) -> getSourceCode(s, tableName));
		strings.collect((s) -> this.getSourceCode(s, tableName));
		strings.collect((s) ->
		{
			return getSourceCode(s, tableName);
		});
		strings.collect((s) -> pad(s, width));
		strings.collect((s) -> TestMethodTakingParameterFirst.pad(s, width));
		strings.collect((s) -> Helper.quote(s, tableName));
		strings.collect((s) -> getSourceCode(s, this.getTableName()));
		strings.select((s) -> Objects.equals(s, tableName));
		strings.reject((s) -> isIn(s, tableName));
		strings.detect((s) -> isIn(s, tableName));
		strings.detectOptional((s) -> isIn(s, tableName));
		strings.detectIfNone((s) -> isIn(s, tableName), () -> "fallback");
		strings.anySatisfy((s) -> isIn(s, tableName));
		strings.count((s) -> isIn(s, tableName));
		strings.partition((s) -> isIn(s, tableName));
		strings.countBy((s) -> getSourceCode(s, tableName));
		strings.forEach((s) -> print(s, tableName));
		strings.removeIf((s) -> isIn(s, tableName));
		strings
			.asLazy()
			.select((s) -> isIn(s, tableName))
			.collect((s) -> pad(s, width))
			.toList();
	}

	String getTableName()
	{
		return this.tableName;
	}

	private String getSourceCode(String name, String table)
	{
		return table + "." + name;
	}

	private boolean isIn(String name, String table)
	{
		return table.contains(name);
	}

	private void print(String name, String table)
	{
		System.out.println(table + name);
	}

	private static String pad(String name, int width)
	{
		return name + " ".repeat(width);
	}

	static class Helper
	{
		static String quote(String name, String table)
		{
			return table + "." + name;
		}
	}
}
