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

public class ECSelectByOccurrencesToSelectDuplicates
	extends Recipe
{
	private static final MethodMatcher SELECT_BY_OCCURRENCES_MATCHER = new MethodMatcher(
		"org.eclipse.collections.api.bag.Bag selectByOccurrences(org.eclipse.collections.api.block.predicate.primitive.IntPredicate)",
		true
	);

	@Override
	public String getDisplayName()
	{
		return "`selectByOccurrences(occurrences -> occurrences > 1)` to `selectDuplicates()`";
	}

	@Override
	public String getDescription()
	{
		return (
			"Converts `bag.selectByOccurrences(occurrences -> occurrences > 1)` to `bag.selectDuplicates()` for Eclipse Collections bags. " +
			"Also matches `occurrences >= 2`, `1 < occurrences` and `2 <= occurrences`."
		);
	}

	@Override
	public TreeVisitor<?, ExecutionContext> getVisitor()
	{
		return Preconditions.check(
			new UsesMethod<>(SELECT_BY_OCCURRENCES_MATCHER),
			new SelectByOccurrencesToSelectDuplicatesVisitor()
		);
	}

	private static final class SelectByOccurrencesToSelectDuplicatesVisitor
		extends JavaIsoVisitor<ExecutionContext>
	{
		@Override
		public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx)
		{
			J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);

			if (!SELECT_BY_OCCURRENCES_MATCHER.matches(mi) || !isMoreThanOnce(mi.getArguments().getFirst()))
			{
				return mi;
			}

			JavaType.Method selectByOccurrencesType = mi.getMethodType();
			JavaType.Method selectDuplicatesType = TypeUtils.findDeclaredMethod(
				selectByOccurrencesType.getDeclaringType(),
				"selectDuplicates",
				List.of()
			)
				.map((candidate) -> candidate.withReturnType(selectByOccurrencesType.getReturnType()))
				.orElse(null);
			if (selectDuplicatesType == null)
			{
				return mi;
			}

			return mi
				.withName(mi.getName().withSimpleName("selectDuplicates").withType(selectDuplicatesType))
				.withMethodType(selectDuplicatesType)
				.withArguments(List.of(new J.Empty(Tree.randomId(), Space.EMPTY, Markers.EMPTY)));
		}

		private static boolean isMoreThanOnce(Expression argument)
		{
			if (!(argument instanceof J.Lambda lambda) || lambda.getParameters().getParameters().size() != 1)
			{
				return false;
			}
			if (
				!(lambda.getParameters().getParameters().getFirst() instanceof J.VariableDeclarations declarations) ||
				!(lambda.getBody() instanceof J.Binary binary)
			)
			{
				return false;
			}

			String parameterName = declarations.getVariables().getFirst().getSimpleName();
			return switch (binary.getOperator())
			{
				case GreaterThan -> isParameter(binary.getLeft(), parameterName) && isIntLiteral(binary.getRight(), 1);
				case GreaterThanOrEqual -> isParameter(binary.getLeft(), parameterName) &&
					isIntLiteral(binary.getRight(), 2);
				case LessThan -> isIntLiteral(binary.getLeft(), 1) && isParameter(binary.getRight(), parameterName);
				case LessThanOrEqual -> isIntLiteral(binary.getLeft(), 2) &&
					isParameter(binary.getRight(), parameterName);
				default -> false;
			};
		}

		private static boolean isParameter(Expression expression, String parameterName)
		{
			return expression instanceof J.Identifier identifier && parameterName.equals(identifier.getSimpleName());
		}

		private static boolean isIntLiteral(Expression expression, int value)
		{
			return expression instanceof J.Literal literal && Integer.valueOf(value).equals(literal.getValue());
		}
	}
}
