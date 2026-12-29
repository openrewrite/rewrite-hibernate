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
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;

public class UseTransactionStatus extends Recipe {

    private static final MethodMatcher WAS_COMMITTED = new MethodMatcher("org.hibernate.Transaction wasCommitted()", true);
    private static final MethodMatcher WAS_ROLLED_BACK = new MethodMatcher("org.hibernate.Transaction wasRolledBack()", true);
    private static final String TRANSACTION_STATUS = "org.hibernate.resource.transaction.spi.TransactionStatus";

    @Getter
    final String displayName = "Replace `Transaction.wasCommitted()` and `wasRolledBack()` with `getStatus()`";

    @Getter
    final String description = "Hibernate 5.0 removed `Transaction.wasCommitted()` and `Transaction.wasRolledBack()`. " +
            "This compares `Transaction.getStatus()` with `TransactionStatus.COMMITTED` and `TransactionStatus.ROLLED_BACK` instead.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(Preconditions.or(new UsesMethod<>(WAS_COMMITTED), new UsesMethod<>(WAS_ROLLED_BACK)), new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitUnary(J.Unary unary, ExecutionContext ctx) {
                if (unary.getOperator() == J.Unary.Type.Not) {
                    J.MethodInvocation check = unwrap(unary.getExpression());
                    if (check != null && check.getSelect() != null) {
                        return compareStatus(unary, check, "!=", ctx);
                    }
                }
                return super.visitUnary(unary, ctx);
            }

            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                if (unwrap(method) != null && method.getSelect() != null) {
                    return compareStatus(method, method, "==", ctx);
                }
                return super.visitMethodInvocation(method, ctx);
            }

            private J.@Nullable MethodInvocation unwrap(Expression expression) {
                Expression e = expression.unwrap();
                return WAS_COMMITTED.matches(e) || WAS_ROLLED_BACK.matches(e) ? (J.MethodInvocation) e : null;
            }

            private J compareStatus(Expression replaced, J.MethodInvocation check, String operator, ExecutionContext ctx) {
                maybeAddImport(TRANSACTION_STATUS);
                return JavaTemplate.builder("#{any(org.hibernate.Transaction)}.getStatus() " + operator + " TransactionStatus." +
                                (WAS_COMMITTED.matches(check) ? "COMMITTED" : "ROLLED_BACK"))
                        .imports(TRANSACTION_STATUS)
                        .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "hibernate-core-5.6", "javax.persistence-api"))
                        .build()
                        .apply(getCursor(), replaced.getCoordinates().replace(), check.getSelect());
            }
        });
    }
}
