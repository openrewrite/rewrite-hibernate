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

class ReplaceConnectionReturnedBySessionCloseTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new ReplaceConnectionReturnedBySessionClose())
          .parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(), "hibernate-core-4.3"));
    }

    @DocumentExample
    @Test
    void assignToVariable() {
        rewriteRun(
          //language=java
          java(
            """
              import org.hibernate.Session;

              import java.sql.Connection;
              import java.sql.SQLException;

              class HibernateSession {
                  void closeSession(Session session) throws SQLException {
                      Connection con = null;
                      if (session != null) {
                          con = session.close();
                      }
                      if (con != null) {
                          con.close();
                      }
                  }
              }
              """,
            """
              import org.hibernate.Session;

              import java.sql.Connection;
              import java.sql.SQLException;

              class HibernateSession {
                  void closeSession(Session session) throws SQLException {
                      Connection con = null;
                      if (session != null) {
                          con = session.disconnect();
                          session.close();
                      }
                      if (con != null) {
                          con.close();
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void initializeVariable() {
        rewriteRun(
          //language=java
          java(
            """
              import org.hibernate.Session;

              import java.sql.Connection;
              import java.sql.SQLException;

              class HibernateSession {
                  private Session session;

                  void closeSession() throws SQLException {
                      // Supplied by the caller
                      Connection con = this.session.close();
                      con.close();
                  }
              }
              """,
            """
              import org.hibernate.Session;

              import java.sql.Connection;
              import java.sql.SQLException;

              class HibernateSession {
                  private Session session;

                  void closeSession() throws SQLException {
                      // Supplied by the caller
                      Connection con = this.session.disconnect();
                      this.session.close();
                      con.close();
                  }
              }
              """
          )
        );
    }

    @Test
    void returnConnection() {
        rewriteRun(
          //language=java
          java(
            """
              import org.hibernate.Session;

              class HibernateSession {
                  Object closeSession(Session session) {
                      return session.close();
                  }
              }
              """,
            """
              import org.hibernate.Session;

              import java.sql.Connection;

              class HibernateSession {
                  Object closeSession(Session session) {
                      Connection connection = session.disconnect();
                      session.close();
                      return connection;
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void returnValueNotUsed() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.hibernate.Session;

                  class HibernateSession {
                      void closeSession(Session session) {
                          session.close();
                      }
                  }
                  """
              )
            );
        }

        @Test
        void sessionFromMethodCall() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.hibernate.SessionFactory;

                  import java.sql.Connection;

                  class HibernateSession {
                      Connection closeSession(SessionFactory factory) {
                          return factory.openSession().close();
                      }
                  }
                  """
              )
            );
        }
    }
}
