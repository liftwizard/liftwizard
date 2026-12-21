import static java.util.Collections.nCopies;

import org.eclipse.collections.api.list.MutableList;

class TestMethodTakingParameterFirstUnchanged
{
	MutableList<String> strings;
	MutableList<Integer> numbers;
	String tableName;
	Helper helper;

	void all()
	{
		strings.collect((s) -> getSourceCode(tableName, s));
		strings.collect((s) -> getSourceCode(s, s));
		strings.collect((s) -> getSourceCode(s, s.trim()));
		strings.collect((s) -> getSourceCode(s.trim(), tableName));
		strings.collect((s) -> helper.quote(s, tableName));
		strings.collect((s) -> this.helper.quote(s, tableName));
		strings.collect((s) -> new Helper().quote(s, tableName));
		strings.collect((s) -> overloaded(s, tableName));
		strings.collect((s) -> Helper.overloadedStatic(s, tableName));
		strings.collect((s) -> variableArity(s, tableName));
		strings.collect((s) -> String.format(s, tableName));
		strings.collect((s) -> threeArguments(s, tableName, tableName));
		strings.collect((s) -> oneArgument(s));
		strings.collect((s) -> getSourceCode(s, null));
		numbers.collect((n) -> nCopies(n, tableName));
		strings.collect((s) -> TestMethodTakingParameterFirstUnchanged.Helper.single(s, tableName));
		strings.collect((s) -> getSourceCode(s, tableName.trim().concat(s)));
	}

	class Inner
	{
		void all()
		{
			strings.collect((s) -> getSourceCode(s, tableName));
		}
	}

	Object anonymous()
	{
		return new Object()
		{
			@Override
			public String toString()
			{
				return strings.collect((s) -> getSourceCode(s, tableName)).makeString();
			}
		};
	}

	private String getSourceCode(String name, String table)
	{
		return table + "." + name;
	}

	private String overloaded(String name, String table)
	{
		return table + "." + name;
	}

	private String overloaded(String name, Object table)
	{
		return table + "." + name;
	}

	private String variableArity(String name, String... tables)
	{
		return tables.length + name;
	}

	private String threeArguments(String name, String table, String schema)
	{
		return schema + table + name;
	}

	private String oneArgument(String name)
	{
		return name;
	}

	static class Helper
	{
		String quote(String name, String table)
		{
			return table + "." + name;
		}

		static String single(String name, String table)
		{
			return table + "." + name;
		}

		static String overloadedStatic(String name, String table)
		{
			return table + "." + name;
		}

		static String overloadedStatic(String name, int width)
		{
			return name + width;
		}
	}
}
