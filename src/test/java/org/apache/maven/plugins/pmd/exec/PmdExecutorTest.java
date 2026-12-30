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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PmdExecutorTest {

    @TempDir
    private Path tempDir;

    @Test
    void validRulesetIsApplied() throws Exception {
        PmdResult result = new PmdExecutor(request("UnusedPrivateField")).run();

        assertEquals(1, result.getViolations().size());
    }

    @Test
    void rulesetWithUnknownRuleFailsEvenWhenPmdErrorsAreSkipped() throws Exception {
        PmdExecutor executor = new PmdExecutor(request("NoSuchRule"));

        MavenReportException e = assertThrows(MavenReportException.class, executor::run);
        assertEquals("The ruleset could not be loaded, see the errors above", e.getMessage());
    }

    private PmdRequest request(String rule) throws IOException {
        Path source = write("Sample.java", "class Sample { private int unused; }");
        Path ruleset = write(
                "ruleset.xml",
                "<ruleset name=\"test\" xmlns=\"http://pmd.sourceforge.net/ruleset/2.0.0\">"
                        + "<description>test</description>"
                        + "<rule ref=\"category/java/bestpractices.xml/" + rule + "\"/>"
                        + "</ruleset>");

        PmdRequest request = new PmdRequest();
        request.setRulesets(Collections.singletonList(ruleset.toString()));
        request.addFiles(Collections.singletonList(source.toFile()));
        request.setMinimumPriority(5);
        request.setSkipPmdError(true);
        request.setFormat("xml");
        request.setOutputEncoding("UTF-8");
        request.setTargetDirectory(tempDir.resolve("target").toString());
        return request;
    }

    private Path write(String name, String content) throws IOException {
        return Files.write(tempDir.resolve(name), content.getBytes(StandardCharsets.UTF_8));
    }
}
