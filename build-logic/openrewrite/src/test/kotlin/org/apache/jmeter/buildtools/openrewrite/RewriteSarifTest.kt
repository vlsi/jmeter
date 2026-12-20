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

package org.apache.jmeter.buildtools.openrewrite

import groovy.json.JsonSlurper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RewriteSarifTest {
    private val rule = RewriteRule("org.openrewrite.java.OrderImports", "Order imports", "Sort imports.")

    private fun report(vararg findings: RewriteFinding): Map<*, *> {
        val report = JsonSlurper().parseText(rewriteSarif("src/example", findings.toList())) as Map<*, *>
        assertEquals("2.1.0", report["version"])
        return (report["runs"] as List<*>).single() as Map<*, *>
    }

    @Test
    fun `clean run clears prior findings`() {
        assertEquals(emptyList<Any>(), report()["results"])
    }

    @Test
    fun `first edit skips diff metadata and context on the original side`() {
        assertEquals(12, firstEditLine("--- a/Foo\n+++ b/Foo\n@@ -10,4 +10,5 @@ recipe\n a\n b\n+new\n c"))
        assertEquals(1, firstEditLine("@@ -0,0 +1 @@\n+new"))
        assertEquals(7, firstEditLine("@@ -7 +7 @@\n-old\n+new"))
    }

    @Test
    fun `single recipe links to its documentation and repository source`() {
        val run = report(RewriteFinding("a b/Foo.kt", 9, listOf(rule)))
        val driver = (run["tool"] as Map<*, *>)["driver"] as Map<*, *>
        val descriptor = (driver["rules"] as List<*>).single() as Map<*, *>
        assertEquals("https://docs.openrewrite.org/recipes/java/orderimports/", descriptor["helpUri"])
        val result = (run["results"] as List<*>).single() as Map<*, *>
        assertEquals(rule.id, result["ruleId"])
        val location = (result["locations"] as List<*>).single() as Map<*, *>
        val physical = location["physicalLocation"] as Map<*, *>
        assertEquals(mapOf("uri" to "src/example/a%20b/Foo.kt"), physical["artifactLocation"])
        assertEquals(mapOf("startLine" to 9), physical["region"])
    }

    @Test
    fun `combined edits retain contributors without guessing which made the first change`() {
        val other = RewriteRule("custom.Rule", "Custom", "Handle \"quotes\".")
        val run = report(RewriteFinding("Foo.java", 1, listOf(rule, other)))
        val result = (run["results"] as List<*>).single() as Map<*, *>
        assertEquals("OpenRewrite.Composite", result["ruleId"])
        assertEquals(mapOf("recipes" to listOf(rule.id, other.id)), result["properties"])
        assertTrue((result["message"] as Map<*, *>)["text"].toString().contains(other.description))
    }
}
