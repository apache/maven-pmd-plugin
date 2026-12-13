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
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.apache.maven.api.plugin.testing.Basedir;
import org.apache.maven.api.plugin.testing.InjectMojo;
import org.apache.maven.api.plugin.testing.MojoParameter;
import org.apache.maven.api.plugin.testing.MojoTest;
import org.apache.maven.plugin.MojoFailureException;
import org.codehaus.plexus.util.FileUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.apache.maven.api.plugin.testing.MojoExtension.getBasedir;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies, that the check goals execute the analysis themselves:
 * the XML result file is always created, but no HTML report.
 */
@MojoTest(realRepositorySession = true)
@Basedir("/unit/default-configuration")
public class ViolationCheckMojoAnalysisTest {

    @BeforeEach
    public void setUp() throws IOException {
        FileUtils.deleteDirectory(new File(getBasedir(), "target/test/unit/pmd-check-analysis"));
        FileUtils.deleteDirectory(new File(getBasedir(), "target/test/unit/cpd-check-analysis"));
    }

    @InjectMojo(goal = "check", pom = "pmd-check-analysis-plugin-config.xml")
    @Test
    public void testPmdCheckCreatesXmlButNoHtml(PmdViolationCheckMojo mojo) throws Exception {
        MojoFailureException e = assertThrows(MojoFailureException.class, mojo::execute);
        assertTrue(e.getMessage().startsWith("PMD " + AbstractPmdReport.getPmdVersion() + " has found"));

        // the XML result file is created, even if the build fails
        Path targetDir = Paths.get(getBasedir(), "target/test/unit/pmd-check-analysis/target");
        Path pmdXml = targetDir.resolve("pmd.xml");
        assertTrue(Files.exists(pmdXml));
        assertTrue(readFile(pmdXml).contains("<violation"));

        assertNoHtmlReport(targetDir, "pmd.html");
    }

    @InjectMojo(goal = "check", pom = "pmd-check-analysis-plugin-config.xml")
    @MojoParameter(name = "failOnViolation", value = "false")
    @Test
    public void testPmdCheckNotFailOnViolationCreatesXml(PmdViolationCheckMojo mojo) throws Exception {
        mojo.execute();

        Path targetDir = Paths.get(getBasedir(), "target/test/unit/pmd-check-analysis/target");
        assertTrue(Files.exists(targetDir.resolve("pmd.xml")));
        assertNoHtmlReport(targetDir, "pmd.html");
    }

    @InjectMojo(goal = "check", pom = "pmd-check-analysis-plugin-config.xml")
    @MojoParameter(name = "compileSourceRoots", value = "src/does-not-exist")
    @Test
    public void testPmdCheckNoFilesCreatesEmptyXml(PmdViolationCheckMojo mojo) throws Exception {
        mojo.execute();

        Path pmdXml = Paths.get(getBasedir(), "target/test/unit/pmd-check-analysis/target/pmd.xml");
        assertTrue(Files.exists(pmdXml));
        assertFalse(readFile(pmdXml).contains("<violation"));
    }

    @InjectMojo(goal = "cpd-check", pom = "cpd-check-analysis-plugin-config.xml")
    @Test
    public void testCpdCheckCreatesXmlButNoHtml(CpdViolationCheckMojo mojo) throws Exception {
        MojoFailureException e = assertThrows(MojoFailureException.class, mojo::execute);
        assertTrue(e.getMessage().startsWith("CPD " + AbstractPmdReport.getPmdVersion() + " has found 1 duplicat"));

        // the XML result file is created, even if the build fails
        Path targetDir = Paths.get(getBasedir(), "target/test/unit/cpd-check-analysis/target");
        Path cpdXml = targetDir.resolve("cpd.xml");
        assertTrue(Files.exists(cpdXml));
        assertTrue(readFile(cpdXml).contains("<duplication"));

        assertNoHtmlReport(targetDir, "cpd.html");
    }

    @InjectMojo(goal = "cpd-check", pom = "cpd-check-analysis-plugin-config.xml")
    @MojoParameter(name = "compileSourceRoots", value = "src/does-not-exist")
    @Test
    public void testCpdCheckNoFilesCreatesEmptyXml(CpdViolationCheckMojo mojo) throws Exception {
        mojo.execute();

        Path cpdXml = Paths.get(getBasedir(), "target/test/unit/cpd-check-analysis/target/cpd.xml");
        assertTrue(Files.exists(cpdXml));
        assertFalse(readFile(cpdXml).contains("<duplication"));
    }

    private static void assertNoHtmlReport(Path targetDir, String reportName) {
        assertFalse(Files.exists(targetDir.resolve("site")), "no site directory should be created");
        assertFalse(Files.exists(targetDir.resolve(reportName)));
    }

    private static String readFile(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }
}
