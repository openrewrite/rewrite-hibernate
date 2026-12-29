/*
 * Copyright 2026 the original author or authors.
 * <p>
 * Licensed under the Moderne Source Available License (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p>
 * https://docs.moderne.io/licensing/moderne-source-available-license
 * <p>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openrewrite.hibernate;

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.*;

import java.util.Arrays;
import java.util.List;

import static java.util.Collections.singletonList;
import static org.openrewrite.Tree.randomId;
import static org.openrewrite.java.VariableNameUtils.GenerationStrategy.INCREMENT_NUMBER;
import static org.openrewrite.java.VariableNameUtils.generateVariableName;

public class ReplaceConnectionReturnedBySessionClose extends Recipe {

    private static final MethodMatcher CLOSE = new MethodMatcher("org.hibernate.Session close()", true);

    @Getter
    final String displayName = "Get the `Connection` from `Session.disconnect()` instead of `Session.close()`";

    @Getter
    final String description = "`Session.close()` returned the `Connection` that the application had supplied to the session, " +
            "and returns `void` as of Hibernate 5.0. Where that `Connection` is used, this gets it from `Session.disconnect()`, and then closes the session.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(CLOSE), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.Block visitBlock(J.Block block, ExecutionContext ctx) {
                J.Block b = super.visitBlock(block, ctx);
                for (Statement statement : b.getStatements()) {
                    if (statement instanceof J.Return && closedSession(((J.Return) statement).getExpression()) != null) {
                        b = assignBeforeReturn(b, (J.Return) statement, ctx);
                    }
                }
                return b.withStatements(ListUtils.flatMap(b.getStatements(), statement -> {
                    if (statement instanceof J.Assignment) {
                        J.Assignment assignment = (J.Assignment) statement;
                        J.MethodInvocation close = closedSession(assignment.getAssignment());
                        if (close != null) {
                            return disconnectThenClose(assignment.withAssignment(disconnect(close)), close);
                        }
                    } else if (statement instanceof J.VariableDeclarations && ((J.VariableDeclarations) statement).getVariables().size() == 1) {
                        J.VariableDeclarations declaration = (J.VariableDeclarations) statement;
                        J.VariableDeclarations.NamedVariable variable = declaration.getVariables().get(0);
                        J.MethodInvocation close = closedSession(variable.getInitializer());
                        if (close != null) {
                            return disconnectThenClose(declaration.withVariables(singletonList(variable.withInitializer(disconnect(close)))), close);
                        }
                    }
                    return statement;
                }));
            }

            private J.Block assignBeforeReturn(J.Block block, J.Return aReturn, ExecutionContext ctx) {
                Cursor blockCursor = updateCursor(block);
                String name = generateVariableName("connection", new Cursor(blockCursor, aReturn), INCREMENT_NUMBER);
                J.Block b = JavaTemplate.builder("Connection " + name + " = #{any()};")
                        .imports("java.sql.Connection")
                        .build()
                        .apply(blockCursor, aReturn.getCoordinates().before(), aReturn.getExpression());
                maybeAddImport("java.sql.Connection");
                return b.withStatements(ListUtils.map(b.getStatements(), (i, statement) -> {
                    if (statement.getId().equals(aReturn.getId())) {
                        J.Identifier variable = ((J.VariableDeclarations) b.getStatements().get(i - 1)).getVariables().get(0).getName();
                        return ((J.Return) statement).withExpression(variable.withId(randomId()).withPrefix(aReturn.getExpression().getPrefix()));
                    }
                    return statement;
                }));
            }

            private List<Statement> disconnectThenClose(Statement disconnect, J.MethodInvocation close) {
                Space prefix = Space.format("\n" + disconnect.getPrefix().getIndent());
                return Arrays.asList(disconnect, close.withId(randomId()).withPrefix(prefix));
            }

            private J.MethodInvocation disconnect(J.MethodInvocation close) {
                JavaType.Method type = close.getMethodType() == null ? null : close.getMethodType().withName("disconnect");
                return close.withName(close.getName().withSimpleName("disconnect").withType(type)).withMethodType(type);
            }

            private J.@Nullable MethodInvocation closedSession(@Nullable Expression expression) {
                if (!CLOSE.matches(expression)) {
                    return null;
                }
                // Only a variable can be used twice without evaluating it twice
                Expression select = ((J.MethodInvocation) expression).getSelect();
                return select instanceof J.Identifier || select instanceof J.FieldAccess ? (J.MethodInvocation) expression : null;
            }
        });
    }
}
