import java.util.Objects;

import org.eclipse.collections.api.list.MutableList;

class TestMethodTakingParameterFirst
{
	MutableList<String> strings;
	String tableName;
	int width;

	void all()
	{
		strings.collectWith(this::getSourceCode, tableName);
		strings.collectWith(this::getSourceCode, tableName);
		strings.collectWith(this::getSourceCode, tableName);
		strings.collectWith(TestMethodTakingParameterFirst::pad, width);
		strings.collectWith(TestMethodTakingParameterFirst::pad, width);
		strings.collectWith(Helper::quote, tableName);
		strings.collectWith(this::getSourceCode, this.getTableName());
		strings.selectWith(Objects::equals, tableName);
		strings.rejectWith(this::isIn, tableName);
		strings.detectWith(this::isIn, tableName);
		strings.detectWithOptional(this::isIn, tableName);
		strings.detectWithIfNone(this::isIn, tableName, () -> "fallback");
		strings.anySatisfyWith(this::isIn, tableName);
		strings.countWith(this::isIn, tableName);
		strings.partitionWith(this::isIn, tableName);
		strings.countByWith(this::getSourceCode, tableName);
		strings.forEachWith(this::print, tableName);
		strings.removeIfWith(this::isIn, tableName);
		strings
			.asLazy()
			.selectWith(this::isIn, tableName)
			.collectWith(TestMethodTakingParameterFirst::pad, width)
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
