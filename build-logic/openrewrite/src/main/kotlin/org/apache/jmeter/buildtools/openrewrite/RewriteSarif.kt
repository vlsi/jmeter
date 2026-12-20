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

import groovy.json.JsonOutput
import java.net.URI

internal data class RewriteRule(val id: String, val title: String, val description: String) {
    val documentation: String?
        get() {
            if (!id.startsWith("org.openrewrite.staticanalysis.") && !id.startsWith("org.openrewrite.java.")) {
                return null
            }
            val path = id.removePrefix("org.openrewrite.").replace('.', '/').lowercase()
            return "https://docs.openrewrite.org/recipes/$path/"
        }
}

internal data class RewriteFinding(val path: String, val line: Int, val recipes: List<RewriteRule>)

internal fun firstEditLine(diff: String): Int {
    val lines = diff.lineSequence().iterator()
    val header = lines.asSequence().firstOrNull { it.startsWith("@@ -") } ?: return 1
    val start = header.substringAfter("@@ -").takeWhile { it.isDigit() }.toInt()
    return (start + lines.asSequence().takeWhile { it.startsWith(" ") }.count()).coerceAtLeast(1)
}

internal fun rewriteSarif(project: String, findings: List<RewriteFinding>): String {
    val multiple = RewriteRule("OpenRewrite.Composite", "OpenRewrite cleanup", "Review the combined patch for this file.")
    val rules = mutableMapOf<String, RewriteRule>()
    val results = findings.map { finding ->
        val rule = finding.recipes.singleOrNull() ?: multiple
        rules[rule.id] = rule
        val path = listOf(project, finding.path).filter { it.isNotEmpty() }.joinToString("/")
        val location = mapOf(
            "artifactLocation" to mapOf("uri" to URI(null, null, path, null).toASCIIString()),
            "region" to mapOf("startLine" to finding.line),
        )
        val details = finding.recipes.joinToString("\n") {
            "${it.id} — ${it.description}" + (it.documentation?.let { url -> " $url" } ?: "")
        }
        mapOf(
            "ruleId" to rule.id,
            "level" to "note",
            "message" to mapOf("text" to "First proposed edit in this file. Contributing recipes:\n$details"),
            "locations" to listOf(mapOf("physicalLocation" to location)),
            "properties" to mapOf("recipes" to finding.recipes.map { it.id }),
        )
    }
    val descriptors = rules.values.map { rule ->
        mutableMapOf<String, Any>(
            "id" to rule.id,
            "shortDescription" to mapOf("text" to rule.title),
            "fullDescription" to mapOf("text" to rule.description),
            "help" to mapOf("text" to rule.description),
        ).apply { rule.documentation?.let { put("helpUri", it) } }
    }
    val driver = mapOf("name" to "OpenRewrite", "informationUri" to "https://docs.openrewrite.org/", "rules" to descriptors)
    val run = mapOf("tool" to mapOf("driver" to driver), "results" to results)
    return JsonOutput.toJson(mapOf("version" to "2.1.0", "runs" to listOf(run)))
}
