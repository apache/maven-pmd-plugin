/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.maven.plugins.pmd;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RulesetReferenceTest {

    @Test
    void singleRuleReferences() {
        assertReference(
                "category/java/codestyle.xml/UnnecessaryImport", "UnnecessaryImport", "category/java/codestyle.xml");
        assertReference("config/pmd/custom.xml/MyRule", "MyRule", "config/pmd/custom.xml");
        assertReference("/abs/path/rules.XML/MyRule", "MyRule", "/abs/path/rules.XML");
        assertReference(
                " category/java/codestyle.xml/UnnecessaryImport ", "UnnecessaryImport", "category/java/codestyle.xml");
        assertReference("https://example.org/ruleset.xml/MyRule", "MyRule", "https://example.org/ruleset.xml");
    }

    @Test
    void wholeRulesetReferences() {
        assertReference("category/java/codestyle.xml", null, "category/java/codestyle.xml");
        assertReference(
                "/rulesets/java/maven-pmd-plugin-default.xml", null, "/rulesets/java/maven-pmd-plugin-default.xml");
        assertReference("config/rules.xml/other.xml", null, "config/rules.xml/other.xml");
        assertReference("category/java/codestyle.xml/", null, "category/java/codestyle.xml/");
        assertReference("java-design", null, "rulesets/java/design.xml");
        assertReference(
                "https://example.org/profiles/export?format=pmd&language=java",
                null,
                "https://example.org/profiles/export?format=pmd&language=java");
        assertReference(
                "https://example.org/raw/Rules.xml?at=refs%2Fheads%2Fmaster",
                null, "https://example.org/raw/Rules.xml?at=refs%2Fheads%2Fmaster");
    }

    private static void assertReference(String ruleset, String expectedRuleName, String expectedFilename) {
        String ruleName = PmdRequestSupport.determineRuleName(ruleset);
        assertEquals(expectedRuleName, ruleName, "rule name of " + ruleset);
        assertEquals(
                expectedFilename,
                PmdRequestSupport.determineRulesetFilename(ruleset, ruleName),
                "ruleset filename of " + ruleset);
    }
}
