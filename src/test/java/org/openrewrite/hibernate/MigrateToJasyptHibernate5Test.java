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
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.maven.Assertions.pomXml;
import static org.openrewrite.xml.Assertions.xml;

class MigrateToJasyptHibernate5Test implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResources("org.openrewrite.hibernate.MigrateToJasyptHibernate5");
    }

    @DocumentExample
    @Test
    void hibernateMapping() {
        rewriteRun(
          //language=xml
          xml(
            """
              <?xml version="1.0"?>
              <!DOCTYPE hibernate-mapping PUBLIC
                      "-//Hibernate/Hibernate Mapping DTD 3.0//EN"
                      "http://www.hibernate.org/dtd/hibernate-mapping-3.0.dtd">
              <hibernate-mapping>
                  <typedef name="encryptedString" class="org.jasypt.hibernate3.type.EncryptedStringType">
                      <param name="encryptorRegisteredName">strongHibernateStringEncryptor</param>
                  </typedef>
                  <class name="com.example.User" table="USERS">
                      <property name="ssn" type="encryptedString"/>
                      <property name="address">
                          <type name="org.jasypt.hibernate3.type.EncryptedStringType">
                              <param name="encryptorRegisteredName">strongHibernateStringEncryptor</param>
                          </type>
                      </property>
                      <property name="salary" type="org.jasypt.hibernate4.type.EncryptedIntegerAsStringType"/>
                  </class>
              </hibernate-mapping>
              """,
            """
              <?xml version="1.0"?>
              <!DOCTYPE hibernate-mapping PUBLIC
                      "-//Hibernate/Hibernate Mapping DTD 3.0//EN"
                      "http://www.hibernate.org/dtd/hibernate-mapping-3.0.dtd">
              <hibernate-mapping>
                  <typedef name="encryptedString" class="org.jasypt.hibernate5.type.EncryptedStringType">
                      <param name="encryptorRegisteredName">strongHibernateStringEncryptor</param>
                  </typedef>
                  <class name="com.example.User" table="USERS">
                      <property name="ssn" type="encryptedString"/>
                      <property name="address">
                          <type name="org.jasypt.hibernate5.type.EncryptedStringType">
                              <param name="encryptorRegisteredName">strongHibernateStringEncryptor</param>
                          </type>
                      </property>
                      <property name="salary" type="org.jasypt.hibernate5.type.EncryptedIntegerAsStringType"/>
                  </class>
              </hibernate-mapping>
              """,
            spec -> spec.path("src/main/resources/com/example/User.hbm.xml")
          )
        );
    }

    @Test
    void connectionProviderInHibernateConfiguration() {
        rewriteRun(
          //language=xml
          xml(
            """
              <?xml version="1.0"?>
              <!DOCTYPE hibernate-configuration PUBLIC
                      "-//Hibernate/Hibernate Configuration DTD 3.0//EN"
                      "http://www.hibernate.org/dtd/hibernate-configuration-3.0.dtd">
              <hibernate-configuration>
                  <session-factory>
                      <property name="connection.provider_class">org.jasypt.hibernate3.connectionprovider.EncryptedPasswordC3P0ConnectionProvider</property>
                      <property name="connection.encryptor_registered_name">strongHibernateStringEncryptor</property>
                  </session-factory>
              </hibernate-configuration>
              """,
            """
              <?xml version="1.0"?>
              <!DOCTYPE hibernate-configuration PUBLIC
                      "-//Hibernate/Hibernate Configuration DTD 3.0//EN"
                      "http://www.hibernate.org/dtd/hibernate-configuration-3.0.dtd">
              <hibernate-configuration>
                  <session-factory>
                      <property name="connection.provider_class">org.jasypt.hibernate5.connectionprovider.EncryptedPasswordC3P0ConnectionProvider</property>
                      <property name="connection.encryptor_registered_name">strongHibernateStringEncryptor</property>
                  </session-factory>
              </hibernate-configuration>
              """,
            spec -> spec.path("src/main/resources/hibernate.cfg.xml")
          )
        );
    }

    @Test
    void springBeanAndDependency() {
        rewriteRun(
          //language=xml
          pomXml(
            """
              <project>
                <groupId>com.example</groupId>
                <artifactId>a</artifactId>
                <version>1.0.0</version>
                <dependencies>
                  <dependency>
                    <groupId>org.jasypt</groupId>
                    <artifactId>jasypt-hibernate3</artifactId>
                    <version>1.9.2</version>
                  </dependency>
                </dependencies>
              </project>
              """,
            """
              <project>
                <groupId>com.example</groupId>
                <artifactId>a</artifactId>
                <version>1.0.0</version>
                <dependencies>
                  <dependency>
                    <groupId>org.jasypt</groupId>
                    <artifactId>jasypt-hibernate5</artifactId>
                    <version>1.9.3</version>
                  </dependency>
                </dependencies>
              </project>
              """
          ),
          //language=xml
          xml(
            """
              <?xml version="1.0" encoding="UTF-8"?>
              <beans xmlns="http://www.springframework.org/schema/beans"
                     xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                     xsi:schemaLocation="http://www.springframework.org/schema/beans http://www.springframework.org/schema/beans/spring-beans.xsd">
                  <bean id="hibernateStringEncryptor" class="org.jasypt.hibernate3.encryptor.HibernatePBEStringEncryptor">
                      <property name="registeredName" value="strongHibernateStringEncryptor"/>
                  </bean>
              </beans>
              """,
            """
              <?xml version="1.0" encoding="UTF-8"?>
              <beans xmlns="http://www.springframework.org/schema/beans"
                     xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                     xsi:schemaLocation="http://www.springframework.org/schema/beans http://www.springframework.org/schema/beans/spring-beans.xsd">
                  <bean id="hibernateStringEncryptor" class="org.jasypt.hibernate5.encryptor.HibernatePBEStringEncryptor">
                      <property name="registeredName" value="strongHibernateStringEncryptor"/>
                  </bean>
              </beans>
              """,
            spec -> spec.path("src/main/resources/applicationContext.xml")
          )
        );
    }
}
