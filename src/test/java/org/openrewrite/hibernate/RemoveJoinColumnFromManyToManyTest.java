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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class RemoveJoinColumnFromManyToManyTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new RemoveJoinColumnFromManyToMany())
          .parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(), "jakarta.persistence-api"));
    }

    @DocumentExample
    @Test
    void removesBareJoinColumnFromManyToMany() {
        rewriteRun(
          //language=java
          java(
            """
              import jakarta.persistence.Entity;
              import jakarta.persistence.JoinColumn;
              import jakarta.persistence.ManyToMany;
              import java.util.List;

              @Entity
              class Picture {
                  @ManyToMany
                  @JoinColumn
                  private List<Picture> userYes;

                  @ManyToMany
                  @JoinColumn
                  private List<Picture> userNo;
              }
              """,
            """
              import jakarta.persistence.Entity;
              import jakarta.persistence.ManyToMany;
              import java.util.List;

              @Entity
              class Picture {
                  @ManyToMany
                  private List<Picture> userYes;

                  @ManyToMany
                  private List<Picture> userNo;
              }
              """
          )
        );
    }

    @Test
    void removesNamedJoinColumnPlacedBeforeManyToMany() {
        rewriteRun(
          //language=java
          java(
            """
              import jakarta.persistence.Entity;
              import jakarta.persistence.FetchType;
              import jakarta.persistence.JoinColumn;
              import jakarta.persistence.ManyToMany;
              import jakarta.persistence.ManyToOne;
              import java.util.List;

              @Entity
              class Account {
                  @ManyToOne
                  @JoinColumn(name = "owner_id")
                  private Account owner;

                  @JoinColumn(name = "cus_id")
                  @ManyToMany(fetch = FetchType.LAZY)
                  private List<Account> customer;
              }
              """,
            """
              import jakarta.persistence.Entity;
              import jakarta.persistence.FetchType;
              import jakarta.persistence.JoinColumn;
              import jakarta.persistence.ManyToMany;
              import jakarta.persistence.ManyToOne;
              import java.util.List;

              @Entity
              class Account {
                  @ManyToOne
                  @JoinColumn(name = "owner_id")
                  private Account owner;

                  @ManyToMany(fetch = FetchType.LAZY)
                  private List<Account> customer;
              }
              """
          )
        );
    }

    @Test
    void removesJoinColumnsFromElementCollectionGetter() {
        rewriteRun(
          //language=java
          java(
            """
              import jakarta.persistence.ElementCollection;
              import jakarta.persistence.Entity;
              import jakarta.persistence.JoinColumn;
              import jakarta.persistence.JoinColumns;
              import java.util.Set;

              @Entity
              class Person {
                  private Set<String> nicknames;

                  @ElementCollection
                  @JoinColumns({@JoinColumn(name = "person_id")})
                  public Set<String> getNicknames() {
                      return nicknames;
                  }
              }
              """,
            """
              import jakarta.persistence.ElementCollection;
              import jakarta.persistence.Entity;
              import java.util.Set;

              @Entity
              class Person {
                  private Set<String> nicknames;

                  @ElementCollection
                  public Set<String> getNicknames() {
                      return nicknames;
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange {
        @Test
        void joinColumnInsideJoinTable() {
            rewriteRun(
              //language=java
              java(
                """
                  import jakarta.persistence.Entity;
                  import jakarta.persistence.JoinColumn;
                  import jakarta.persistence.JoinTable;
                  import jakarta.persistence.ManyToMany;
                  import java.util.List;

                  @Entity
                  class Picture {
                      @ManyToMany
                      @JoinTable(name = "picture_users", joinColumns = @JoinColumn(name = "picture_id"))
                      private List<Picture> users;
                  }
                  """
              )
            );
        }

        @Test
        void joinColumnOnOneToMany() {
            rewriteRun(
              //language=java
              java(
                """
                  import jakarta.persistence.Entity;
                  import jakarta.persistence.JoinColumn;
                  import jakarta.persistence.OneToMany;
                  import java.util.List;

                  @Entity
                  class Picture {
                      @OneToMany
                      @JoinColumn(name = "picture_id")
                      private List<Picture> children;
                  }
                  """
              )
            );
        }
    }
}
