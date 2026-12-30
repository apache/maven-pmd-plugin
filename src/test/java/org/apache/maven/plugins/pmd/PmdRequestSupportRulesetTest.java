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

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;

import org.apache.maven.execution.MavenExecutionRequest;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.project.MavenProject;
import org.apache.maven.reporting.MavenReportException;
import org.codehaus.plexus.resource.ResourceManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PmdRequestSupportRulesetTest {

    @TempDir
    private Path tempDir;

    private final MavenProject project = mock(MavenProject.class);

    private final MavenSession session = mock(MavenSession.class);

    private File ruleset;

    private PmdRequestSupport requestSupport;

    @BeforeEach
    void setUp() throws Exception {
        String content = "<ruleset name=\"test\" xmlns=\"http://pmd.sourceforge.net/ruleset/2.0.0\">"
                + "<description>test</description>"
                + "<rule ref=\"category/java/bestpractices.xml/UnusedPrivateField\"><priority>5</priority></rule>"
                + "</ruleset>";
        ruleset = Files.write(tempDir.resolve("rules.xml"), content.getBytes(StandardCharsets.UTF_8))
                .toFile();

        when(project.getFile()).thenReturn(tempDir.resolve("pom.xml").toFile());
        when(project.getBasedir()).thenReturn(tempDir.toFile());
        MavenExecutionRequest request = mock(MavenExecutionRequest.class);
        when(session.getRequest()).thenReturn(request);
        when(request.getBaseDirectory()).thenReturn(tempDir.toString());

        ResourceManager locator = mock(ResourceManager.class);
        when(locator.getResourceAsFile(eq("rules.xml"), anyString())).thenReturn(ruleset);
        requestSupport = new PmdRequestSupport(locator, null, null, null);
    }

    @Test
    void existingRuleIsResolved() throws Exception {
        assertEquals(
                Collections.singletonList(ruleset.getAbsolutePath() + "/UnusedPrivateField"),
                resolve("rules.xml/UnusedPrivateField"));
    }

    @Test
    void unknownRuleFails() {
        MavenReportException e =
                assertThrows(MavenReportException.class, () -> resolve("rules.xml", "rules.xml/UnusedPrivateFeild"));
        assertEquals(
                "No rule found for rules.xml/UnusedPrivateFeild, the rule name is misspelled or deprecated",
                e.getMessage());
    }

    private List<String> resolve(String... rulesets) throws MavenReportException {
        return requestSupport.resolveRulesets(project, session, rulesets, tempDir.toFile());
    }
}
