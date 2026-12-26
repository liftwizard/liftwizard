/*
 * Copyright 2026 Craig Motlin
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.liftwizard.rewrite.eclipse.collections.bestpractices;

import java.util.List;
import java.util.Set;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.Markers;

/**
 * Transforms {@code collection.makeString("[", ", ", "]")} to {@code collection.toString()}.
 *
 * <p>Applies to {@code LazyIterable}, {@code MutableCollection} and {@code ImmutableCollection}, and to the
 * {@code RichIterable}s returned by the views of a map and by methods like {@code collect} and {@code select}, which are
 * never maps.
 *
 * <p>Other {@code RichIterable}s are left alone. The {@code toString()} of a map includes its keys, and the
 * {@code toString()} of an {@code Interval} describes its range. Calls on {@code this} and {@code super} are left alone
 * because {@code toString()} may be implemented with them.
 */
public class ECMakeStringToToString
	extends Recipe
{
	private static final MethodMatcher MAKE_STRING_MATCHER = new MethodMatcher(
		"org.eclipse.collections.api.RichIterable makeString(String, String, String)",
		true
	);

	private static final List<String> TYPES_WITH_MATCHING_TO_STRING = List.of(
		"org.eclipse.collections.api.LazyIterable",
		"org.eclipse.collections.api.collection.MutableCollection",
		"org.eclipse.collections.api.collection.ImmutableCollection"
	);

	private static final String RICH_ITERABLE = "org.eclipse.collections.api.RichIterable";

	private static final MethodMatcher RICH_ITERABLE_METHOD_MATCHER = new MethodMatcher(RICH_ITERABLE + " *(..)", true);

	private static final Set<String> METHODS_WITH_MATCHING_TO_STRING = Set.of(
		"keysView",
		"valuesView",
		"keyValuesView",
		"collect",
		"collectIf",
		"collectWith",
		"flatCollect",
		"flatCollectWith",
		"select",
		"selectWith",
		"reject",
		"rejectWith"
	);

	private static final String INTERVAL = "org.eclipse.collections.impl.list.Interval";

	@Override
	public String getDisplayName()
	{
		return "`makeString(\"[\", \", \", \"]\")` to `toString()`";
	}

	@Override
	public String getDescription()
	{
		return (
			"Converts `collection.makeString(\"[\", \", \", \"]\")` to `collection.toString()` for Eclipse Collections types " +
			"`LazyIterable`, `MutableCollection` and `ImmutableCollection`, whose `toString()` returns the same string. " +
			"Also converts the results of methods like `keysView()`, `collect()` and `select()`, but not maps."
		);
	}

	@Override
	public TreeVisitor<?, ExecutionContext> getVisitor()
	{
		return Preconditions.check(new UsesMethod<>(MAKE_STRING_MATCHER), new MakeStringToToStringVisitor());
	}

	private static final class MakeStringToToStringVisitor
		extends JavaIsoVisitor<ExecutionContext>
	{
		@Override
		public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx)
		{
			J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);

			if (
				!MAKE_STRING_MATCHER.matches(mi) ||
				!hasToStringArguments(mi.getArguments()) ||
				!hasMatchingToString(mi.getSelect())
			)
			{
				return mi;
			}

			JavaType.Method toStringType = mi
				.getMethodType()
				.withName("toString")
				.withParameterNames(List.of())
				.withParameterTypes(List.of());

			return mi
				.withName(mi.getName().withSimpleName("toString").withType(toStringType))
				.withMethodType(toStringType)
				.withArguments(List.of(new J.Empty(Tree.randomId(), Space.EMPTY, Markers.EMPTY)));
		}

		private static boolean hasToStringArguments(List<Expression> arguments)
		{
			return (
				J.Literal.isLiteralValue(arguments.get(0), "[") &&
				J.Literal.isLiteralValue(arguments.get(1), ", ") &&
				J.Literal.isLiteralValue(arguments.get(2), "]")
			);
		}

		private static boolean hasMatchingToString(Expression select)
		{
			if (select == null || isThisOrSuper(select))
			{
				return false;
			}

			JavaType type = select.getType();
			return (
				!TypeUtils.isAssignableTo(INTERVAL, type) &&
				(TYPES_WITH_MATCHING_TO_STRING.stream().anyMatch((name) -> TypeUtils.isAssignableTo(name, type)) ||
					isResultWithMatchingToString(select))
			);
		}

		private static boolean isResultWithMatchingToString(Expression select)
		{
			return (
				select instanceof J.MethodInvocation invocation &&
				TypeUtils.isOfClassType(invocation.getType(), RICH_ITERABLE) &&
				RICH_ITERABLE_METHOD_MATCHER.matches(invocation) &&
				METHODS_WITH_MATCHING_TO_STRING.contains(invocation.getSimpleName())
			);
		}

		private static boolean isThisOrSuper(Expression select)
		{
			String name = switch (select)
			{
				case J.Identifier identifier -> identifier.getSimpleName();
				case J.FieldAccess fieldAccess -> fieldAccess.getSimpleName();
				default -> "";
			};
			return "this".equals(name) || "super".equals(name);
		}
	}
}
