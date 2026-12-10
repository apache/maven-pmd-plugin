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

import javax.inject.Provider;

import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;

import org.apache.maven.execution.MavenSession;
import org.apache.maven.toolchain.ToolchainManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CpdServiceExecutorOutputFileTest {
    @TempDir
    Path tempDir;

    private final CpdServiceExecutor executor = new CpdServiceExecutor(
            (ToolchainManager) Proxy.newProxyInstance(
                    getClass().getClassLoader(),
                    new Class<?>[] {ToolchainManager.class},
                    (proxy, method, args) -> null),
            (Provider<MavenSession>) () -> null);

    private CpdRequest request(String format, boolean withFile) throws Exception {
        CpdRequest request = new CpdRequest();
        request.setLanguage("java");
        request.setMinimumTokens(100);
        request.setSourceEncoding("UTF-8");
        request.setOutputEncoding("UTF-8");
        request.setTargetDirectory(tempDir.resolve("target").toString());
        request.setReportOutputDirectory(tempDir.resolve("site").toString());
        request.setFormat(format);
        if (withFile) {
            Path source = tempDir.resolve("Foo.java");
            Files.write(source, "public class Foo { private int unused; }".getBytes(StandardCharsets.UTF_8));
            request.addFiles(Collections.singletonList(source.toFile()));
        }
        return request;
    }

    @Test
    void xmlFormatCopiesXmlResult() throws Exception {
        CpdRequest request = request("xml", true);
        File outputFile = tempDir.resolve("custom/dir/my-cpd.xml").toFile();
        request.setOutputFile(outputFile);

        executor.execute(request);

        File cpdXml = tempDir.resolve("target/cpd.xml").toFile();
        assertTrue(cpdXml.exists());
        assertTrue(new String(Files.readAllBytes(cpdXml.toPath()), StandardCharsets.UTF_8).contains("<pmd-cpd"));
        assertArrayEquals(Files.readAllBytes(cpdXml.toPath()), Files.readAllBytes(outputFile.toPath()));
    }

    @Test
    void csvFormatCopiesCsvResultAndKeepsXml() throws Exception {
        CpdRequest request = request("csv", true);
        File outputFile = tempDir.resolve("my-cpd.csv").toFile();
        request.setOutputFile(outputFile);

        executor.execute(request);

        File cpdCsv = tempDir.resolve("target/cpd.csv").toFile();
        assertTrue(tempDir.resolve("target/cpd.xml").toFile().exists());
        assertTrue(cpdCsv.exists());
        assertArrayEquals(Files.readAllBytes(cpdCsv.toPath()), Files.readAllBytes(outputFile.toPath()));
    }

    @Test
    void formatWithoutOwnFileCopiesXmlResult() throws Exception {
        CpdRequest request = request("none", true);
        File outputFile = tempDir.resolve("my-cpd.out").toFile();
        request.setOutputFile(outputFile);

        executor.execute(request);

        assertArrayEquals(
                Files.readAllBytes(tempDir.resolve("target/cpd.xml")), Files.readAllBytes(outputFile.toPath()));
    }

    @Test
    void noFilesCopiesEmptyXmlResult() throws Exception {
        CpdRequest request = request("csv", false);
        File outputFile = tempDir.resolve("my-cpd.csv").toFile();
        request.setOutputFile(outputFile);

        executor.execute(request);

        assertFalse(tempDir.resolve("target/cpd.csv").toFile().exists());
        assertEquals(
                "<pmd-cpd></pmd-cpd>",
                new String(Files.readAllBytes(outputFile.toPath()), StandardCharsets.UTF_8).trim());
    }

    @Test
    void overwritesExistingOutputFile() throws Exception {
        CpdRequest request = request("xml", true);
        File outputFile = tempDir.resolve("my-cpd.xml").toFile();
        Files.write(outputFile.toPath(), "old".getBytes(StandardCharsets.UTF_8));
        request.setOutputFile(outputFile);

        executor.execute(request);

        assertArrayEquals(
                Files.readAllBytes(tempDir.resolve("target/cpd.xml")), Files.readAllBytes(outputFile.toPath()));
    }

    @Test
    void writesNothingExtraWhenUnset() throws Exception {
        executor.execute(request("csv", true));

        try (java.util.stream.Stream<Path> files = Files.list(tempDir.resolve("target"))) {
            assertEquals(
                    java.util.Arrays.asList("cpd.csv", "cpd.xml"),
                    files.filter(Files::isRegularFile)
                            .map(p -> p.getFileName().toString())
                            .sorted()
                            .collect(java.util.stream.Collectors.toList()));
        }
        try (java.util.stream.Stream<Path> files = Files.list(tempDir)) {
            assertEquals(
                    java.util.Arrays.asList("Foo.java"),
                    files.filter(Files::isRegularFile)
                            .map(p -> p.getFileName().toString())
                            .collect(java.util.stream.Collectors.toList()));
        }
    }
}
