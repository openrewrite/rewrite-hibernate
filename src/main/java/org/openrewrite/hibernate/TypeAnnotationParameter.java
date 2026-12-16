/*
 * Copyright 2024 the original author or authors.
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
import org.openrewrite.*;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.*;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.service.AnnotationService;
import org.openrewrite.java.tree.*;
import org.openrewrite.marker.Markers;

import javax.lang.model.SourceVersion;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static java.util.Collections.emptyList;

public class TypeAnnotationParameter extends Recipe {

    private static final String ORG_HIBERNATE_ANNOTATIONS_TYPE = "org.hibernate.annotations.Type";
    private static final AnnotationMatcher FQN_TYPE_ANNOTATION = new AnnotationMatcher("@" + ORG_HIBERNATE_ANNOTATIONS_TYPE);
    private static final String ORG_HIBERNATE_ANNOTATIONS_TYPEDEF = "org.hibernate.annotations.TypeDef";
    private static final AnnotationMatcher FQN_TYPEDEF_ANNOTATION = new AnnotationMatcher("@" + ORG_HIBERNATE_ANNOTATIONS_TYPEDEF);
    private static final String ORG_HIBERNATE_ANNOTATIONS_TYPEDEFS = "org.hibernate.annotations.TypeDefs";
    private static final AnnotationMatcher FQN_TYPEDEFS_ANNOTATION = new AnnotationMatcher("@" + ORG_HIBERNATE_ANNOTATIONS_TYPEDEFS);

    @Getter
    final String displayName = "`@Type` annotation type parameter migration";

    @Getter
    final String description = "Migrate Hibernate type class references and supported basic type registry names to Hibernate 6 annotations. " +
            "Unrecognized registry names are retained for manual migration.";

    @Getter
    final Duration estimatedEffortPerOccurrence = Duration.ofMinutes(1);

    private static final Set<String> REMOVED_FQNS = new HashSet<>(Arrays.asList(
            "org.hibernate.type.EnumType",
            "org.hibernate.type.SerializableType",
            "org.hibernate.type.SerializableToBlobType",
            "org.hibernate.type.TextType"));

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesType<>(ORG_HIBERNATE_ANNOTATIONS_TYPE, false), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.@Nullable Annotation visitAnnotation(J.Annotation annotation, ExecutionContext ctx) {
                J.Annotation a = super.visitAnnotation(annotation, ctx);
                if (FQN_TYPEDEF_ANNOTATION.matches(a)) {
                    if (hasNonLiteralName(a)) {
                        return a;
                    }
                    Expression name = getAttributeValue(annotation, "name");
                    if (name instanceof J.Literal) {
                        String alias = (String) ((J.Literal) name).getValue();
                        Expression typeClass = getAttributeValue(annotation, "typeClass");
                        getCursor().putMessageOnFirstEnclosing(J.ClassDeclaration.class, alias, typeClass);
                    }
                    maybeRemoveImport(ORG_HIBERNATE_ANNOTATIONS_TYPEDEF);
                    removeTypeDefAnnotations(a);
                    return a;
                }

                if (FQN_TYPEDEFS_ANNOTATION.matches(a)) {
                    if (containsTypeDefWithNonLiteralName(a)) {
                        return a;
                    }
                    maybeRemoveImport(ORG_HIBERNATE_ANNOTATIONS_TYPEDEFS);
                    removeTypeDefAnnotations(a);
                    return a;
                }

                if (!FQN_TYPE_ANNOTATION.matches(a)) {
                    return a;
                }

                Expression type = getAttributeValue(a, "type");
                if (type instanceof J.Literal && ((J.Literal) type).getValue() instanceof String) {
                    String name = (String) ((J.Literal) type).getValue();
                    // A local TypeDef takes precedence over a built-in registry name.
                    if (getCursor().getNearestMessage(name) == null) {
                        String jdbcType = "uuid-char".equals(name) ? "CHAR" :
                                "org.hibernate.type.UUIDCharType".equals(name) ? "VARCHAR" :
                                "uuid-binary".equals(name) ? "BINARY" : "text".equals(name) ? "LONGVARCHAR" : null;
                        if (jdbcType != null) {
                            return migrateBasicType(a, name, jdbcType, ctx);
                        }
                    }
                }

                // Remove entire annotation if type is one of the removed types
                if (a.getArguments() != null && a.getArguments().stream().anyMatch(arg -> {
                    if (arg instanceof J.Assignment) {
                        J.Assignment assignment = (J.Assignment) arg;
                        if (assignment.getVariable() instanceof J.Identifier &&
                                "type".equals(((J.Identifier) assignment.getVariable()).getSimpleName()) &&
                                assignment.getAssignment() instanceof J.Literal) {
                            String fqTypeName = (String) ((J.Literal) assignment.getAssignment()).getValue();
                            return REMOVED_FQNS.contains(fqTypeName);
                        }
                    }
                    return false;
                })) {
                    maybeRemoveImport(ORG_HIBERNATE_ANNOTATIONS_TYPE);
                    return null;
                }

                // Replace with Temporal if applicable
                String temporalType = getTemporalTypeArgument(a);
                if (temporalType != null) {
                    maybeRemoveImport(ORG_HIBERNATE_ANNOTATIONS_TYPE);
                    maybeAddImport("jakarta.persistence.Temporal");
                    maybeAddImport("jakarta.persistence.TemporalType");
                    return JavaTemplate.builder("@Temporal(TemporalType." + temporalType.toUpperCase() + ")")
                            .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "jakarta.persistence-api"))
                            .imports("jakarta.persistence.Temporal", "jakarta.persistence.TemporalType")
                            .build()
                            .apply(getCursor(), a.getCoordinates().replace());
                }

                // Replace argument with .class reference to the same type
                return replaceArgumentWithClass(a);
            }

            private @Nullable Expression getAttributeValue(J.Annotation annotation, String attributeName) {
                if (annotation.getArguments() != null) {
                    for (Expression arg : annotation.getArguments()) {
                        if (arg instanceof J.Assignment) {
                            J.Assignment assignment = (J.Assignment) arg;
                            if (assignment.getVariable() instanceof J.Identifier &&
                                    attributeName.equals(((J.Identifier) assignment.getVariable()).getSimpleName())) {
                                return assignment.getAssignment();
                            }
                        }
                    }
                }
                return null;
            }

            private @Nullable String getTemporalTypeArgument(J.Annotation a) {
                Expression type = getAttributeValue(a, "type");
                return J.Literal.isLiteralValue(type, "date") || J.Literal.isLiteralValue(type, "time") ||
                        J.Literal.isLiteralValue(type, "timestamp") ? (String) ((J.Literal) type).getValue() : null;
            }

            private J.Annotation migrateBasicType(J.Annotation a, String name, String jdbcType, ExecutionContext ctx) {
                String javaType = "text".equals(name) ? "java.lang.String" : "java.util.UUID";
                Cursor owner = getCursor().getParentTreeCursor();
                Object target = owner.getValue();
                boolean compatible = false;
                if (target instanceof J.VariableDeclarations) {
                    J.VariableDeclarations variables = (J.VariableDeclarations) target;
                    Cursor scope = owner.getParentTreeCursor();
                    compatible = scope.getValue() instanceof J.Block &&
                            scope.getParentTreeCursor().getValue() instanceof J.ClassDeclaration &&
                            variables.getVariables().stream().allMatch(v -> !(v.getType() instanceof JavaType.Array) &&
                                    TypeUtils.isOfClassType(v.getType(), javaType));
                } else if (target instanceof J.MethodDeclaration) {
                    J.MethodDeclaration method = (J.MethodDeclaration) target;
                    JavaType returnType = method.getMethodType() == null ? null : method.getMethodType().getReturnType();
                    compatible = method.getReturnTypeExpression() != null &&
                            !(returnType instanceof JavaType.Array) && TypeUtils.isOfClassType(returnType, javaType) &&
                            (method.getParameters().isEmpty() || method.getParameters().get(0) instanceof J.Empty);
                }
                if (!compatible || (getAttributeValue(a, "parameters") != null && !hasEmptyParameters(a)) ||
                        service(AnnotationService.class)
                                .getAllAnnotations(owner).stream().anyMatch(annotation ->
                                        TypeUtils.isOfClassType(annotation.getType(), "org.hibernate.annotations.JdbcTypeCode"))) {
                    return a;
                }
                maybeRemoveImport(ORG_HIBERNATE_ANNOTATIONS_TYPE);
                maybeAddImport("org.hibernate.annotations.JdbcTypeCode");
                maybeAddImport("org.hibernate.type.SqlTypes");
                return JavaTemplate.builder("@JdbcTypeCode(SqlTypes." + jdbcType + ")")
                        .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "hibernate-core-6+"))
                        .imports("org.hibernate.annotations.JdbcTypeCode", "org.hibernate.type.SqlTypes")
                        .build().apply(getCursor(), a.getCoordinates().replace());
            }

            private boolean hasEmptyParameters(J.Annotation a) {
                Expression parameters = getAttributeValue(a, "parameters");
                return parameters instanceof J.NewArray && ((J.NewArray) parameters).getInitializer() != null &&
                        ((J.NewArray) parameters).getInitializer().stream().allMatch(element -> element instanceof J.Empty);
            }

            private J.Annotation replaceArgumentWithClass(J.Annotation a) {
                final boolean isOnlyParameter = a.getArguments() != null && a.getArguments().size() == 1;
                // Replace type parameter with value parameter
                return a.withArguments(ListUtils.map(a.getArguments(), arg -> {
                    if (arg instanceof J.Assignment) {
                        J.Assignment assignment = (J.Assignment) arg;
                        if (assignment.getVariable() instanceof J.Identifier &&
                                "type".equals(((J.Identifier) assignment.getVariable()).getSimpleName()) &&
                                assignment.getAssignment() instanceof J.Literal) {
                            String fqTypeName = (String) ((J.Literal) assignment.getAssignment()).getValue();

                            Expression nearestMessage = getCursor().getNearestMessage(fqTypeName);
                            boolean knownClass = false;
                            if (nearestMessage == null && !fqTypeName.contains(".")) {
                                // Unqualified names may be registry keys. Only an explicit class import is safe here.
                                J.CompilationUnit cu = getCursor().firstEnclosing(J.CompilationUnit.class);
                                if (cu != null) {
                                    for (J.Import anImport : cu.getImports()) {
                                        if (!anImport.isStatic() && anImport.getQualid().getSimpleName().equals(fqTypeName)) {
                                            fqTypeName = anImport.getTypeName();
                                            break;
                                        }
                                    }
                                    for (J.ClassDeclaration declaration : cu.getClasses()) {
                                        if (declaration.getType() != null && declaration.getSimpleName().equals(fqTypeName)) {
                                            knownClass = true;
                                            break;
                                        }
                                    }
                                }
                            }
                            if (nearestMessage == null && ((!fqTypeName.contains(".") && !knownClass) || !SourceVersion.isName(fqTypeName))) {
                                return arg;
                            }
                            Expression classRef = nearestMessage != null && nearestMessage.getType() != JavaType.Unknown.getInstance() ?
                                    nearestMessage :
                                    buildClassReference(
                                            nearestMessage != null ? getFullyQualifiedTypeName(nearestMessage) : fqTypeName,
                                            isOnlyParameter ? Space.EMPTY : assignment.getAssignment().getPrefix());

                            if (isOnlyParameter) {
                                return classRef.withPrefix(Space.EMPTY);
                            }
                            return assignment
                                    .withVariable(((J.Identifier) assignment.getVariable()).withSimpleName("value"))
                                    .withAssignment(classRef);
                        }
                    }
                    return arg;
                }));
            }

            private J.FieldAccess buildClassReference(String fullyQualifiedName, Space prefix) {
                String[] parts = fullyQualifiedName.split("\\.");
                J.Identifier identifier = new J.Identifier(
                        Tree.randomId(),
                        Space.EMPTY,
                        Markers.EMPTY,
                        emptyList(),
                        parts[parts.length - 1],
                        JavaType.buildType(fullyQualifiedName),
                        null
                );
                // Add .class at the end
                maybeAddImport(fullyQualifiedName);
                return new J.FieldAccess(
                        Tree.randomId(),
                        prefix,
                        Markers.EMPTY,
                        identifier,
                        JLeftPadded.build(new J.Identifier(Tree.randomId(), Space.EMPTY, Markers.EMPTY, emptyList(), "class", null, null)),
                        JavaType.buildType("java.lang.Class")
                );
            }

            private boolean hasNonLiteralName(J.Annotation typeDef) {
                Expression name = getAttributeValue(typeDef, "name");
                return name != null && !(name instanceof J.Literal);
            }

            private boolean containsTypeDefWithNonLiteralName(J.Annotation typeDefs) {
                return new JavaIsoVisitor<AtomicBoolean>() {
                    @Override
                    public J.Annotation visitAnnotation(J.Annotation nested, AtomicBoolean found) {
                        if (FQN_TYPEDEF_ANNOTATION.matches(nested) && hasNonLiteralName(nested)) {
                            found.set(true);
                        }
                        return super.visitAnnotation(nested, found);
                    }
                }.reduce(typeDefs, new AtomicBoolean()).get();
            }

            private void removeTypeDefAnnotations(J.Annotation typeDefAnnotation) {
                doAfterVisit(new RemoveAnnotationVisitor(new AnnotationMatcher("@org.hibernate.annotations.TypeDef*") {
                    @Override
                    public boolean matches(J.Annotation a) {
                        if (a == typeDefAnnotation) {
                            return true;
                        }
                        if (FQN_TYPEDEFS_ANNOTATION.matches(a)) {
                            return a.getArguments() == null || a.getArguments().isEmpty() || a.getArguments().get(0) instanceof J.Empty;
                        }
                        return false;
                    }
                }));
            }
        });
    }

    private static @Nullable String getFullyQualifiedTypeName(Expression expr) {
        if (expr instanceof J.FieldAccess && "class".equals(((J.FieldAccess) expr).getSimpleName())) {
            return qualifiedName(((J.FieldAccess) expr).getTarget());
        }
        return qualifiedName(expr);
    }

    private static @Nullable String qualifiedName(Expression expr) {
        if (expr instanceof J.Identifier) {
            return ((J.Identifier) expr).getSimpleName();
        }
        if (expr instanceof J.FieldAccess) {
            String target = qualifiedName(((J.FieldAccess) expr).getTarget());
            return target == null ? null : target + "." + ((J.FieldAccess) expr).getSimpleName();
        }
        return null;
    }
}
