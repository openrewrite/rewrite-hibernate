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
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.AnnotationMatcher;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.RemoveAnnotationVisitor;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.J;

import java.util.List;

public class RemoveJoinColumnFromManyToMany extends Recipe {

    private static final AnnotationMatcher[] COLLECTIONS = {
            new AnnotationMatcher("@javax.persistence.ManyToMany"),
            new AnnotationMatcher("@jakarta.persistence.ManyToMany"),
            new AnnotationMatcher("@javax.persistence.ElementCollection"),
            new AnnotationMatcher("@jakarta.persistence.ElementCollection")
    };
    private static final String[] JOIN_COLUMN_TYPES = {
            "javax.persistence.JoinColumn",
            "javax.persistence.JoinColumns",
            "jakarta.persistence.JoinColumn",
            "jakarta.persistence.JoinColumns"
    };
    private static final AnnotationMatcher[] JOIN_COLUMNS = {
            new AnnotationMatcher("@javax.persistence.JoinColumn"),
            new AnnotationMatcher("@jakarta.persistence.JoinColumn"),
            new AnnotationMatcher("@javax.persistence.JoinColumns"),
            new AnnotationMatcher("@jakarta.persistence.JoinColumns")
    };

    @Getter
    final String displayName = "Remove `@JoinColumn` placed directly on `@ManyToMany` and `@ElementCollection`";

    @Getter
    final String description = "Since Hibernate 6.3.1, a `@JoinColumn` or `@JoinColumns` placed directly on a " +
            "`@ManyToMany` or `@ElementCollection` fails at startup with an `AnnotationException`. Hibernate 5 " +
            "ignored such an annotation and took the join columns from `@JoinTable` or `@CollectionTable`, or " +
            "their defaults, so removing it keeps the mapping Hibernate 5 used.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                Preconditions.or(
                        new UsesType<>(JOIN_COLUMN_TYPES[0], false),
                        new UsesType<>(JOIN_COLUMN_TYPES[1], false),
                        new UsesType<>(JOIN_COLUMN_TYPES[2], false),
                        new UsesType<>(JOIN_COLUMN_TYPES[3], false)),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
                        J.VariableDeclarations v = super.visitVariableDeclarations(multiVariable, ctx);
                        return removeJoinColumns(v, v.getLeadingAnnotations(), ctx);
                    }

                    @Override
                    public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                        J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);
                        return removeJoinColumns(m, m.getLeadingAnnotations(), ctx);
                    }

                    private <T extends J> T removeJoinColumns(T tree, List<J.Annotation> annotations, ExecutionContext ctx) {
                        if (!matchesAny(annotations, COLLECTIONS) || !matchesAny(annotations, JOIN_COLUMNS)) {
                            return tree;
                        }
                        T t = tree;
                        for (AnnotationMatcher joinColumn : JOIN_COLUMNS) {
                            //noinspection unchecked
                            t = (T) new RemoveAnnotationVisitor(joinColumn).visitNonNull(t, ctx, getCursor().getParentOrThrow());
                        }
                        for (String type : JOIN_COLUMN_TYPES) {
                            maybeRemoveImport(type);
                        }
                        return t;
                    }
                });
    }

    private static boolean matchesAny(List<J.Annotation> annotations, AnnotationMatcher[] matchers) {
        for (J.Annotation annotation : annotations) {
            for (AnnotationMatcher matcher : matchers) {
                if (matcher.matches(annotation)) {
                    return true;
                }
            }
        }
        return false;
    }
}
