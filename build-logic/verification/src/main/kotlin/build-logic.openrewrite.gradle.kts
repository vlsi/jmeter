/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to you under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

plugins {
    id("build-logic.openrewrite-base")
}

val effort = providers.gradleProperty("openrewriteEffort").getOrElse("low")
require(effort in setOf("low", "medium", "high", "all")) {
    "Invalid openrewriteEffort '$effort'. Choose off, low, medium, high or all."
}

dependencies {
    "openrewrite"(platform("org.openrewrite:rewrite-bom:8.90.2"))
    "openrewrite"(platform("org.openrewrite.recipe:rewrite-recipe-bom:3.37.0"))
    "openrewrite"("org.openrewrite:rewrite-kotlin")
    "openrewrite"("org.openrewrite.recipe:rewrite-static-analysis")
    "openrewrite"("org.openrewrite.recipe:rewrite-testing-frameworks")
    // JavaParser.fromJavaVersion() picks the parser backend matching the worker JVM, so the
    // version-specific parsers must be on the recipe classpath.
    "openrewrite"("org.openrewrite:rewrite-java-17")
    "openrewrite"("org.openrewrite:rewrite-java-21")
    "openrewrite"("org.openrewrite:rewrite-java-25")
}

openrewrite {
    configFile.set(rootProject.file("config/openrewrite/rewrite.yml"))
    processKotlin.set(true)
    failOnDryRunResults.set(false)

    activeStyles.add("org.apache.jmeter.style.Style")

    activeRecipes.add("org.apache.jmeter.staticanalysis.QuickCleanup")
    if (effort != "low") {
        activeRecipes.add("org.apache.jmeter.staticanalysis.ExpressionCleanup")
    }
    if (effort == "high" || effort == "all") {
        activeRecipes.add("org.apache.jmeter.staticanalysis.JavaCleanup")
    }

    // The JUnit sampler and its samples exercise JUnit 3 and 4.
    disabledRecipes.add("org.openrewrite.java.testing.junit5.JUnit4to5Migration")
    disabledRecipes.addAll(
        "org.openrewrite.java.testing.junit5.AssertThrowsOnLastStatement",
        "org.openrewrite.java.testing.junit5.UseAssertSame",
        "org.openrewrite.java.testing.cleanup.RemoveTestPrefix",
        // Re-enable once these recipes are rebuilt with https://github.com/openrewrite/rewrite-templating/pull/205
        "org.openrewrite.java.testing.cleanup.AssertLiteralBooleanRemovedRecipe",
        "org.openrewrite.java.testing.cleanup.AssertLiteralBooleanToFailRecipes",
    )

    if (effort == "all") {
        plugins.withId("build-logic.test-junit5") {
            activeRecipes.add("org.openrewrite.java.testing.junit5.JUnit5BestPractices")
            activeRecipes.add("org.openrewrite.java.testing.junit5.CleanupAssertions")
        }
    }
}
