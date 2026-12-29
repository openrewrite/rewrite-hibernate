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

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class UseTransactionStatusTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UseTransactionStatus())
          .parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(), "hibernate-core-4.3"));
    }

    @DocumentExample
    @Test
    void rollBackUnlessCompleted() {
        rewriteRun(
          //language=java
          java(
            """
              import org.hibernate.Transaction;

              class HibernateUtil {
                  void rollback(Transaction tx) {
                      if (tx != null && !tx.wasCommitted() && !tx.wasRolledBack()) {
                          tx.rollback();
                      }
                  }
              }
              """,
            """
              import org.hibernate.Transaction;
              import org.hibernate.resource.transaction.spi.TransactionStatus;

              class HibernateUtil {
                  void rollback(Transaction tx) {
                      if (tx != null && tx.getStatus() != TransactionStatus.COMMITTED && tx.getStatus() != TransactionStatus.ROLLED_BACK) {
                          tx.rollback();
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void positiveChecks() {
        rewriteRun(
          //language=java
          java(
            """
              import org.hibernate.Session;
              import org.hibernate.Transaction;

              class HibernateUtil {
                  boolean isCompleted(Transaction tx) {
                      return tx.wasCommitted() || tx.wasRolledBack();
                  }

                  String describe(Session session) {
                      return "Committed: " + session.getTransaction().wasCommitted();
                  }
              }
              """,
            """
              import org.hibernate.Session;
              import org.hibernate.Transaction;
              import org.hibernate.resource.transaction.spi.TransactionStatus;

              class HibernateUtil {
                  boolean isCompleted(Transaction tx) {
                      return tx.getStatus() == TransactionStatus.COMMITTED || tx.getStatus() == TransactionStatus.ROLLED_BACK;
                  }

                  String describe(Session session) {
                      return "Committed: " + (session.getTransaction().getStatus() == TransactionStatus.COMMITTED);
                  }
              }
              """
          )
        );
    }
}
