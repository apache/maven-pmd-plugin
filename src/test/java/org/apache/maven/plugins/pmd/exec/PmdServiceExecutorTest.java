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
package org.apache.maven.plugins.pmd.exec;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;

import org.apache.maven.reporting.MavenReportException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PmdServiceExecutorTest {

    @TempDir
    private Path tempDir;

    private final PmdServiceExecutor executor = new PmdServiceExecutor(null, null);

    @Test
    void writesEmptyResultWithoutFiles() throws Exception {
        PmdResult result = executor.execute(requestWithoutFiles("UnusedPrivateField"));

        assertTrue(result.getViolations().isEmpty());
        assertTrue(Files.exists(tempDir.resolve("target/pmd.xml")));
    }

    @Test
    void invalidRulesetFailsWithoutFiles() throws Exception {
        PmdRequest request = requestWithoutFiles("NoSuchRule");

        MavenReportException e = assertThrows(MavenReportException.class, () -> executor.execute(request));
        assertTrue(e.getMessage().startsWith("The ruleset could not be loaded"), e.getMessage());
        assertTrue(
                e.getCause().getMessage().contains("NoSuchRule"), e.getCause().getMessage());
    }

    private PmdRequest requestWithoutFiles(String rule) throws IOException {
        String ruleset = "<ruleset name=\"test\" xmlns=\"http://pmd.sourceforge.net/ruleset/2.0.0\">"
                + "<description>test</description>"
                + "<rule ref=\"category/java/bestpractices.xml/" + rule + "\"/>"
                + "</ruleset>";
        Path file = Files.write(tempDir.resolve("ruleset.xml"), ruleset.getBytes(StandardCharsets.UTF_8));

        PmdRequest request = new PmdRequest();
        request.setRulesets(Collections.singletonList(file.toString()));
        request.setOutputEncoding("UTF-8");
        request.setTargetDirectory(tempDir.resolve("target").toString());
        return request;
    }
}
