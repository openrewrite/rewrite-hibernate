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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.properties.Assertions.properties;
import static org.openrewrite.xml.Assertions.xml;
import static org.openrewrite.yaml.Assertions.yaml;

class MigrateRemovedDialectsHibernate60Test implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResources("org.openrewrite.hibernate.MigrateRemovedDialectsHibernate60");
    }

    @DocumentExample
    @Test
    void replacesMySQL5InnoDBDialectInProperties() {
        rewriteRun(
          properties(
            """
            spring.jpa.properties.hibernate.dialect = org.hibernate.dialect.MySQL5InnoDBDialect
            spring.jpa.hibernate.ddl-auto = update
            """,
            """
            spring.jpa.properties.hibernate.dialect = org.hibernate.dialect.MySQLDialect
            spring.jpa.hibernate.ddl-auto = update
            """,
            s -> s.path("src/main/resources/application.properties")
          )
        );
    }

    @Test
    void replacesMySQL5InnoDBDialectInYaml() {
        rewriteRun(
          yaml(
            """
            spring:
              jpa:
                hibernate:
                  ddl-auto: none
                properties:
                  hibernate:
                    dialect: org.hibernate.dialect.MySQL5InnoDBDialect
            """,
            """
            spring:
              jpa:
                hibernate:
                  ddl-auto: none
                properties:
                  hibernate:
                    dialect: org.hibernate.dialect.MySQLDialect
            """,
            s -> s.path("src/main/resources/config/application.yml")
          )
        );
    }

    @ParameterizedTest
    @CsvSource({
      "MySQL57InnoDBDialect, MySQLDialect",
      "MySQLInnoDBDialect, MySQLDialect",
      "MySQLMyISAMDialect, MySQLDialect",
      "Oracle9Dialect, OracleDialect",
      "DataDirectOracle9Dialect, OracleDialect"
    })
    void replacesOtherRemovedDialectsInProperties(String oldDialect, String newDialect) {
        rewriteRun(
          properties(
            "spring.jpa.database-platform=org.hibernate.dialect." + oldDialect + "\n",
            "spring.jpa.database-platform=org.hibernate.dialect." + newDialect + "\n",
            s -> s.path("src/main/resources/application.properties")
          )
        );
    }

    @Test
    void replacesMySQL5InnoDBDialectInPersistenceXml() {
        rewriteRun(
          xml(
            """
            <persistence xmlns="http://xmlns.jcp.org/xml/ns/persistence" version="2.2">
                <persistence-unit name="example">
                    <properties>
                        <property name="hibernate.dialect" value="org.hibernate.dialect.MySQL5InnoDBDialect"/>
                    </properties>
                </persistence-unit>
            </persistence>
            """,
            """
            <persistence xmlns="http://xmlns.jcp.org/xml/ns/persistence" version="2.2">
                <persistence-unit name="example">
                    <properties>
                        <property name="hibernate.dialect" value="org.hibernate.dialect.MySQLDialect"/>
                    </properties>
                </persistence-unit>
            </persistence>
            """,
            s -> s.path("src/main/resources/META-INF/persistence.xml")
          )
        );
    }

    @Test
    void leavesDialectsHibernate6StillHasAlone() {
        rewriteRun(
          properties(
            """
            spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect
            spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect
            """,
            s -> s.path("src/main/resources/application.properties")
          )
        );
    }
}
