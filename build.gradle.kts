plugins {
    id("org.openrewrite.build.recipe-library") version "latest.release"
    id("org.openrewrite.build.moderne-source-available-license") version "latest.release"
}

group = "org.openrewrite.recipe"
description = "Hibernate ORM Migration"

tasks.withType<Test>().configureEach {
    maxHeapSize = "2g"
}

recipeDependencies {
    parserClasspath("jakarta.persistence:jakarta.persistence-api:latest.release")
    parserClasspath("jakarta.validation:jakarta.validation-api:3.1.1")
    parserClasspath("javax.persistence:javax.persistence-api:2.2")
    parserClasspath("org.hibernate:hibernate-core:5.6.15.Final")
    parserClasspath("org.hibernate.orm:hibernate-core:6.5.1.Final")

    testParserClasspath("org.hibernate:hibernate-core:4.3.11.Final")
    testParserClasspath("org.hibernate:hibernate-entitymanager:4.3.11.Final")
}

val rewriteVersion = rewriteRecipe.rewriteVersion.get()
dependencies {
    implementation(platform("org.openrewrite:rewrite-bom:$rewriteVersion"))
    implementation("org.openrewrite:rewrite-java")
    implementation("org.openrewrite:rewrite-xml")
    implementation("org.openrewrite.recipe:rewrite-migrate-java:$rewriteVersion")
    implementation("org.openrewrite.recipe:rewrite-java-dependencies:$rewriteVersion")

    testImplementation("org.openrewrite:rewrite-java-21")
    testImplementation("org.openrewrite:rewrite-test")
    testImplementation("org.openrewrite:rewrite-gradle")
    testImplementation("org.openrewrite:rewrite-maven")
    testImplementation("org.openrewrite:rewrite-yaml")
    testImplementation("org.openrewrite:rewrite-properties")
    testImplementation("org.openrewrite.gradle.tooling:model:$rewriteVersion")
    testRuntimeOnly(gradleApi())
}
