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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.liftwizard.rewrite.eclipse.collections.EclipseCollectionsTemplateStubs;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.java.AddImport;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.Flag;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.JavaType.FullyQualified;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;

/**
 * Rewrites a matched single-arg Eclipse Collections call like {@code select(x -> x.foo(captured))} to its
 * {@code *With} method-reference variant {@code selectWith(Type::foo, captured)}.
 *
 * <p>Three lambda shapes are accepted:
 * <ul>
 *   <li>Shape A — instance method on the lambda parameter: {@code x -> x.foo(captured)} becomes
 *       {@code Type::foo, captured}.</li>
 *   <li>Shape B — equality on the lambda parameter: {@code x -> x.equals(captured)} becomes
 *       {@code Object::equals, captured}.</li>
 *   <li>Shape C — method that takes the lambda parameter first: {@code x -> foo(x, captured)} becomes
 *       {@code this::foo, captured} for an instance method of the enclosing class, and {@code Owner::foo, captured}
 *       for a static method. The call is left alone when the method reference could resolve to a different method
 *       than the call did, because the method has variable arity or shares its name with another applicable
 *       method.</li>
 * </ul>
 *
 * <p>The static {@link #detect} method is reused by {@link ECDetectIfNoneToDetectWithIfNone} for the
 * structurally different 3-arg {@code detectIfNone} overload.
 */
final class GarbageFreeLambdaVisitor
	extends JavaIsoVisitor<ExecutionContext>
{
	private static final List<String> STUBS = EclipseCollectionsTemplateStubs.richIterable();

	private final MethodMatcher matcher;
	private final String targetMethodName;

	GarbageFreeLambdaVisitor(MethodMatcher matcher, String targetMethodName)
	{
		this.matcher = matcher;
		this.targetMethodName = targetMethodName;
	}

	@Override
	public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx)
	{
		J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);

		if (!this.matcher.matches(mi))
		{
			return mi;
		}
		if (mi.getArguments().size() != 1)
		{
			return mi;
		}
		if (mi.getSelect() == null)
		{
			return mi;
		}

		Result result = detect(mi.getArguments().getFirst(), this.getCursor());
		if (result == null)
		{
			return mi;
		}

		String templateSource =
			result.selectPlaceholder() +
			"." +
			this.targetMethodName +
			"(" +
			result.qualifier() +
			"::" +
			result.methodName() +
			", #{any()})";

		if (result.needsImport())
		{
			this.doAfterVisit(new AddImport<>(result.importFqn(), null, false));
		}

		J.MethodInvocation replacement = result
			.template(templateSource)
			.apply(
				this.getCursor(),
				mi.getCoordinates().replace(),
				mi.getSelect(),
				spaceBefore(result.capturedExpression())
			);
		return rename(mi, result.withTypedMemberReferences(replacement), this.targetMethodName);
	}

	/**
	 * Copies the name and arguments of {@code replacement} onto {@code original}, keeping the original select subtree
	 * and its padding so a multi-line chain keeps its line breaks and indentation. {@link JavaTemplate} replaces the
	 * whole invocation and reformats the select, which joins {@code .foo()\n.select(...)} onto one line.
	 */
	static J.MethodInvocation rename(
		J.MethodInvocation original,
		J.MethodInvocation replacement,
		String targetMethodName
	)
	{
		J.MethodInvocation renamed = original
			.withName(original.getName().withSimpleName(targetMethodName))
			.withArguments(replacement.getArguments());
		if (original.getMethodType() == null)
		{
			return renamed.withMethodType(replacement.getMethodType());
		}
		JavaType.Method methodType = original.getMethodType().withName(targetMethodName);
		return renamed.withMethodType(methodType).withName(renamed.getName().withType(methodType));
	}

	static Expression spaceBefore(Expression expression)
	{
		return expression.withPrefix(expression.getPrefix().withWhitespace(" "));
	}

	static Result detect(Expression argument, Cursor cursor)
	{
		if (!(argument instanceof J.Lambda lambda))
		{
			return null;
		}

		if (lambda.getParameters().getParameters().size() != 1)
		{
			return null;
		}

		J firstParameter = lambda.getParameters().getParameters().getFirst();
		if (!(firstParameter instanceof J.VariableDeclarations varDecls))
		{
			return null;
		}
		if (varDecls.getVariables().size() != 1)
		{
			return null;
		}
		J.VariableDeclarations.NamedVariable namedVariable = varDecls.getVariables().getFirst();
		JavaType paramType = namedVariable.getType();
		if (paramType == null)
		{
			return null;
		}

		J body = lambda.getBody();
		if (body instanceof J.Block block)
		{
			if (block.getStatements().size() != 1)
			{
				return null;
			}
			Statement onlyStatement = block.getStatements().getFirst();
			if (!(onlyStatement instanceof J.Return returnStatement))
			{
				return null;
			}
			Expression returned = returnStatement.getExpression();
			if (returned == null)
			{
				return null;
			}
			body = returned;
		}

		if (!(body instanceof J.MethodInvocation innerCall))
		{
			return null;
		}

		String paramName = namedVariable.getSimpleName();
		FullyQualified paramFqn = TypeUtils.asFullyQualified(paramType);
		if (paramFqn == null)
		{
			return null;
		}

		Result parameterFirst = detectParameterFirst(innerCall, paramName, paramFqn, cursor);
		if (parameterFirst != null)
		{
			return parameterFirst;
		}

		Expression select = innerCall.getSelect();
		if (!(select instanceof J.Identifier selectIdentifier))
		{
			return null;
		}
		if (!selectIdentifier.getSimpleName().equals(paramName))
		{
			return null;
		}

		if (innerCall.getArguments().size() != 1)
		{
			return null;
		}
		Expression capturedExpression = innerCall.getArguments().getFirst();
		if (capturedExpression instanceof J.Empty)
		{
			return null;
		}

		if (referencesParameter(capturedExpression, paramName))
		{
			return null;
		}

		String methodName = innerCall.getSimpleName();
		JavaType.Method methodType = innerCall.getMethodType();

		if (methodName.equals("equals"))
		{
			return new Result(
				"java.lang.Object",
				"java.lang.Object",
				"Object",
				"equals",
				capturedExpression,
				methodType
			);
		}

		String className = paramFqn.getClassName();
		String leafName = className.substring(className.lastIndexOf('.') + 1);
		return new Result(
			paramFqn.getFullyQualifiedName(),
			paramFqn.getFullyQualifiedName(),
			leafName,
			methodName,
			capturedExpression,
			methodType
		);
	}

	private static Result detectParameterFirst(
		J.MethodInvocation innerCall,
		String paramName,
		FullyQualified paramFqn,
		Cursor cursor
	)
	{
		List<Expression> arguments = innerCall.getArguments();
		if (arguments.size() != 2)
		{
			return null;
		}
		if (!(arguments.getFirst() instanceof J.Identifier first) || !first.getSimpleName().equals(paramName))
		{
			return null;
		}
		Expression capturedExpression = arguments.get(1);
		if (referencesParameter(capturedExpression, paramName))
		{
			return null;
		}
		// The type of the second argument of the *With method is inferred from the captured value alone
		if (capturedExpression instanceof J.Literal literal && literal.getValue() == null)
		{
			return null;
		}

		JavaType.Method methodType = innerCall.getMethodType();
		if (methodType == null || methodType.hasFlags(Flag.Varargs))
		{
			return null;
		}

		Expression select = innerCall.getSelect();
		boolean implicitOrThis =
			select == null || (select instanceof J.Identifier identifier && "this".equals(identifier.getSimpleName()));
		if (!implicitOrThis && !isTypeName(select))
		{
			// Any other receiver would be evaluated once, where the lambda evaluated it for every element
			return null;
		}

		String elementTypeFqn = paramFqn.getFullyQualifiedName();
		String methodName = innerCall.getSimpleName();
		List<FullyQualified> enclosingClasses = enclosingClasses(cursor);
		if (enclosingClasses.isEmpty())
		{
			return null;
		}

		if (!methodType.hasFlags(Flag.Static))
		{
			// Inside an inner class, a call without a receiver may reach a method of the outer instance
			FullyQualified enclosingClass = enclosingClasses.getFirst();
			if (
				!implicitOrThis ||
				!TypeUtils.isAssignableTo(methodType.getDeclaringType(), enclosingClass) ||
				countCandidates(enclosingClass, methodName, false) != 1
			)
			{
				return null;
			}
			return new Result(elementTypeFqn, null, "this", methodName, capturedExpression, methodType);
		}

		if (implicitOrThis)
		{
			// A method that is called through a static import is left alone, because its import would become unused
			for (FullyQualified owner : enclosingClasses)
			{
				if (TypeUtils.isAssignableTo(methodType.getDeclaringType(), owner))
				{
					if (countCandidates(owner, methodName, TypeUtils.isAssignableTo(owner, paramFqn)) != 1)
					{
						return null;
					}
					String className = owner.getClassName();
					String leafName = className.substring(className.lastIndexOf('.') + 1);
					return new Result(elementTypeFqn, null, leafName, methodName, capturedExpression, methodType);
				}
			}
			return null;
		}

		FullyQualified owner = TypeUtils.asFullyQualified(select.getType());
		if (countCandidates(owner, methodName, TypeUtils.isAssignableTo(owner, paramFqn)) != 1)
		{
			return null;
		}
		String outermostFqn = enclosingClasses.getLast().getFullyQualifiedName();
		boolean isDeclaredHere =
			owner.getFullyQualifiedName().equals(outermostFqn) ||
			owner.getFullyQualifiedName().startsWith(outermostFqn + "$");
		String importFqn = isDeclaredHere ? null : owner.getPackageName() + "." + owner.getClassName();
		String qualifier = ((J.Identifier) select).getSimpleName();
		return new Result(elementTypeFqn, importFqn, qualifier, methodName, capturedExpression, methodType);
	}

	private static boolean isTypeName(Expression select)
	{
		return (
			select instanceof J.Identifier identifier &&
			identifier.getFieldType() == null &&
			TypeUtils.asFullyQualified(identifier.getType()) != null
		);
	}

	/**
	 * The named classes around the cursor, innermost first, or an empty list inside an anonymous class.
	 */
	private static List<FullyQualified> enclosingClasses(Cursor cursor)
	{
		List<FullyQualified> result = new ArrayList<>();
		for (Cursor each = cursor; each != null; each = each.getParent())
		{
			Object value = each.getValue();
			if (value instanceof J.NewClass newClass && newClass.getBody() != null)
			{
				return List.of();
			}
			if (value instanceof J.ClassDeclaration classDeclaration)
			{
				FullyQualified type = TypeUtils.asFullyQualified(classDeclaration.getType());
				if (type == null)
				{
					return List.of();
				}
				result.add(type);
			}
		}
		return result;
	}

	/**
	 * The number of methods that {@code type::methodName} could resolve to where two arguments are passed: the methods
	 * that take two parameters or have variable arity, and when {@code unbound} is set, the instance methods that take
	 * one parameter, which a type-qualified reference can call on the element.
	 */
	private static int countCandidates(FullyQualified type, String methodName, boolean unbound)
	{
		Set<String> signatures = new HashSet<>();
		collectCandidates(type, methodName, unbound, signatures);
		return signatures.size();
	}

	private static void collectCandidates(
		FullyQualified type,
		String methodName,
		boolean unbound,
		Set<String> signatures
	)
	{
		for (JavaType.Method method : type.getMethods())
		{
			int parameterCount = method.getParameterTypes().size();
			if (
				method.getName().equals(methodName) &&
				(method.hasFlags(Flag.Varargs) ||
					parameterCount == 2 ||
					(unbound && parameterCount == 1 && !method.hasFlags(Flag.Static)))
			)
			{
				signatures.add(method.getParameterTypes().toString());
			}
		}
		if (type.getSupertype() != null)
		{
			collectCandidates(type.getSupertype(), methodName, unbound, signatures);
		}
		for (FullyQualified eachInterface : type.getInterfaces())
		{
			collectCandidates(eachInterface, methodName, unbound, signatures);
		}
	}

	private static boolean referencesParameter(Expression expression, String paramName)
	{
		ReferenceChecker checker = new ReferenceChecker(paramName);
		checker.visit(expression, null);
		return checker.found;
	}

	private static final class ReferenceChecker
		extends JavaIsoVisitor<Object>
	{
		private final String paramName;
		private boolean found;

		ReferenceChecker(String paramName)
		{
			this.paramName = paramName;
		}

		@Override
		public J.Identifier visitIdentifier(J.Identifier identifier, Object ignored)
		{
			if (!this.found && identifier.getSimpleName().equals(this.paramName))
			{
				this.found = true;
			}
			return identifier;
		}
	}

	/**
	 * @param elementTypeFqn the type of the lambda parameter
	 * @param importFqn the type to import for {@code qualifier}, or null when it needs no import
	 * @param qualifier the text before {@code ::} in the method reference
	 */
	record Result(
		String elementTypeFqn,
		String importFqn,
		String qualifier,
		String methodName,
		Expression capturedExpression,
		JavaType.Method methodType
	)
	{
		String selectPlaceholder()
		{
			return "#{any(org.eclipse.collections.api.RichIterable<" + this.elementTypeFqn + ">)}";
		}

		boolean needsImport()
		{
			return this.importFqn != null && !this.importFqn.startsWith("java.lang.");
		}

		JavaTemplate template(String templateSource)
		{
			JavaTemplate.Builder builder = JavaTemplate.builder(templateSource)
				.contextSensitive()
				.javaParser(JavaParser.fromJavaVersion().dependsOn(STUBS.toArray(String[]::new)));
			if (this.importFqn != null)
			{
				builder.imports(this.importFqn);
			}
			return builder.build();
		}

		J.MethodInvocation withTypedMemberReferences(J.MethodInvocation methodInvocation)
		{
			if (this.methodType == null)
			{
				return methodInvocation;
			}
			return (J.MethodInvocation) new JavaIsoVisitor<Integer>()
			{
				@Override
				public J.MemberReference visitMemberReference(J.MemberReference memberReference, Integer ignored)
				{
					J.MemberReference mr = super.visitMemberReference(memberReference, ignored);
					if (Result.this.methodName.equals(mr.getReference().getSimpleName()))
					{
						return mr.withMethodType(Result.this.methodType).withType(Result.this.methodType);
					}
					return mr;
				}
			}.visit(methodInvocation, 0);
		}
	}
}
