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

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.maven.api.plugin.testing.Basedir;
import org.apache.maven.api.plugin.testing.InjectMojo;
import org.apache.maven.api.plugin.testing.MojoParameter;
import org.apache.maven.api.plugin.testing.MojoTest;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.reporting.MavenReportException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;

import static org.apache.maven.api.plugin.testing.MojoExtension.getBasedir;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * @author <a href="mailto:oching@apache.org">Maria Odea Ching</a>
 * @version $Id$
 */
@MojoTest(realRepositorySession = true)
public class CpdReportTest {
    /**
     * Checks whether the string <code>contained</code> is contained in
     * the given <code>text</code>, ignoring case.
     *
     * @param text the string in which the search is executed
     * @param contains the string to be searched for
     * @return <code>true</code> if the text contains the string, otherwise <code>false</code>
     */
    public static boolean lowerCaseContains(String text, String contains) {
        return text.toLowerCase(Locale.ROOT).contains(contains.toLowerCase(Locale.ROOT));
    }

    @BeforeEach
    public void setUp() throws Exception {
        CapturingPrintStream.init(true);
    }

    /**
     * Test CPDReport given the default configuration
     */
    @Basedir("/unit/default-configuration")
    @InjectMojo(goal = "cpd", pom = "cpd-default-configuration-plugin-config.xml")
    @MojoParameter(name = "siteDirectory", value = "src/site")
    @Test
    public void testDefaultConfiguration(CpdReport mojo) throws Exception {
        mojo.execute();

        Path outputDir = mojo.getReportOutputDirectory().toPath();
        String filename = mojo.getOutputPath() + ".html";

        Path generatedReport = outputDir.resolve(filename);
        assertTrue(Files.exists(generatedReport));

        // check if the CPD files were generated
        Path generatedFile = Paths.get(getBasedir(), "target/test/unit/default-configuration/target/cpd.xml");
        assertTrue(Files.exists(generatedFile));

        // check the contents of cpd.html
        String str = readFile(generatedReport);
        assertTrue(lowerCaseContains(str, "AppSample.java"));
        assertTrue(lowerCaseContains(str, "App.java"));
        assertTrue(lowerCaseContains(str, "public String dup( String str )"));
        assertTrue(lowerCaseContains(str, "tmp = tmp + str.substring( i, i + 1);"));
    }

    /**
     * //     * Test CPDReport with the text renderer given as "format=txt"
     * //     */
    @Basedir("/unit/custom-configuration")
    @InjectMojo(goal = "cpd", pom = "cpd-txt-format-configuration-plugin-config.xml")
    @MojoParameter(name = "siteDirectory", value = "src/site")
    @Test
    public void testTxtFormat(CpdReport mojo) throws Exception {
        mojo.execute();

        // check if the CPD files were generated
        Path xmlFile = Paths.get(getBasedir(), "target/test/unit/custom-configuration/target/cpd.xml");
        assertTrue(Files.exists(xmlFile));
        Path txtFile = Paths.get(getBasedir(), "target/test/unit/custom-configuration/target/cpd.txt");
        assertTrue(Files.exists(txtFile));

        // check the contents of cpd.txt
        String str = readFile(txtFile);
        // Contents that should NOT be in the report
        assertFalse(lowerCaseContains(str, "public static void main( String[] args )"));
        // Contents that should be in the report
        assertTrue(lowerCaseContains(str, "public void duplicateMethod( int i )"));
    }

    /**
     * GH-712: the SARIF report is always written in UTF-8, regardless of the output encoding.
     */
    @Basedir("/unit/default-configuration")
    @InjectMojo(goal = "cpd", pom = "cpd-default-configuration-plugin-config.xml")
    @MojoParameter(name = "siteDirectory", value = "src/site")
    @MojoParameter(name = "format", value = "sarif")
    @MojoParameter(name = "outputEncoding", value = "UTF-16")
    @Test
    public void testSarifFormat(CpdReport mojo) throws Exception {
        Path targetDir = Paths.get(getBasedir(), "target/test/unit/default-configuration/target");
        Path sarifFile = targetDir.resolve("cpd.sarif.json");
        FileUtils.deleteQuietly(sarifFile.toFile());

        mojo.execute();

        // the xml report is still created, using the configured output encoding
        assertTrue(
                readFile(targetDir.resolve("cpd.xml"), StandardCharsets.UTF_16).contains("</pmd-cpd>"));

        JsonNode sarif = new ObjectMapper().readTree(readFile(sarifFile, StandardCharsets.UTF_8));
        assertEquals("2.1.0", sarif.path("version").asText());
        JsonNode run = sarif.path("runs").path(0);
        assertEquals("CPD", run.path("tool").path("driver").path("name").asText());
        assertFalse(run.path("results").isEmpty());
        for (JsonNode result : run.path("results")) {
            JsonNode location = result.path("locations").path(0).path("physicalLocation");
            assertTrue(location.path("artifactLocation").path("uri").asText().endsWith(".java"));
        }
    }

    /**
     * Test CpdReport using custom configuration
     */
    @Basedir("/unit/custom-configuration")
    @InjectMojo(goal = "cpd", pom = "cpd-custom-configuration-plugin-config.xml")
    @MojoParameter(name = "siteDirectory", value = "src/site")
    @Test
    public void testCustomConfiguration(CpdReport mojo) throws Exception {
        mojo.execute();

        Path outputDir = mojo.getReportOutputDirectory().toPath();
        String filename = mojo.getOutputPath() + ".html";

        Path generatedReport = outputDir.resolve(filename);
        assertTrue(Files.exists(generatedReport));

        // check if the CPD files were generated
        Path generatedFile = Paths.get(getBasedir(), "target/test/unit/custom-configuration/target/cpd.csv");
        assertTrue(Files.exists(generatedFile));

        String str = readFile(generatedReport);
        // Contents that should NOT be in the report
        assertFalse(lowerCaseContains(str, "/Sample.java"));
        assertFalse(lowerCaseContains(str, "public void duplicateMethod( int i )"));
        // Contents that should be in the report
        assertTrue(lowerCaseContains(str, "AnotherSample.java"));
        assertTrue(lowerCaseContains(str, "public static void main( String[] args )"));
        assertTrue(lowerCaseContains(str, "private String unusedMethod("));

        // cpd.xml is only copied into the site when includeXmlInReports is set (MPMD-80)
        assertFalse(Files.exists(outputDir.resolve("cpd.xml")));
    }

    /**
     * Test CPDReport with invalid format
     */
    @Basedir("/unit/invalid-format")
    @InjectMojo(goal = "cpd", pom = "cpd-invalid-format-plugin-config.xml")
    @MojoParameter(name = "siteDirectory", value = "src/site")
    @Test
    public void testInvalidFormat(CpdReport mojo) throws Exception {
        try {
            mojo.execute();

            // TODO should have more specific exception
            fail("RuntimeException must be thrown");
        } catch (RuntimeException e) {
            assertMavenReportException("Can't find CPD custom format xhtml", e);
        }
    }

    @Basedir("/unit/default-configuration")
    @InjectMojo(goal = "cpd", pom = "cpd-default-configuration-plugin-config.xml")
    @MojoParameter(name = "siteDirectory", value = "src/site")
    @Test
    public void testWriteNonHtml(CpdReport mojo) throws Exception {
        mojo.execute();

        // check if the CPD files were generated
        Path generatedFile = Paths.get(getBasedir(), "target/test/unit/default-configuration/target/cpd.xml");
        assertTrue(Files.exists(generatedFile));

        DocumentBuilder builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
        Document pmdCpdDocument = builder.parse(generatedFile.toFile());
        assertNotNull(pmdCpdDocument);

        String str = readFile(generatedFile);
        assertTrue(lowerCaseContains(str, "AppSample.java"));
        assertTrue(lowerCaseContains(str, "App.java"));
        assertTrue(lowerCaseContains(str, "public String dup( String str )"));
        assertTrue(lowerCaseContains(str, "tmp = tmp + str.substring( i, i + 1);"));
    }

    /**
     * verify the cpd.xml file is included in the reports when requested.
     *
     * @throws Exception
     */
    @Basedir("/unit/default-configuration")
    @InjectMojo(goal = "cpd", pom = "cpd-report-include-xml-in-reports-config.xml")
    @MojoParameter(name = "siteDirectory", value = "src/site")
    @Test
    public void testIncludeXmlInReports(CpdReport mojo) throws Exception {
        mojo.execute();

        Path generatedFile = Paths.get(getBasedir(), "target/test/unit/default-configuration/target/cpd.xml");
        assertTrue(Files.exists(generatedFile));

        DocumentBuilder builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
        Document pmdCpdDocument = builder.parse(generatedFile.toFile());
        assertNotNull(pmdCpdDocument);

        String str = readFile(generatedFile);
        assertTrue(str.contains("</pmd-cpd>"));

        Path siteReport = Paths.get(getBasedir(), "target/test/unit/default-configuration/target/site/cpd.xml");
        assertTrue(Files.exists(siteReport));
        String siteReportContent = readFile(siteReport);
        assertTrue(siteReportContent.contains("</pmd-cpd>"));
        assertEquals(str, siteReportContent);
    }

    @Basedir("/unit/empty-report")
    @InjectMojo(goal = "cpd", pom = "cpd-skip-empty-report-plugin-config.xml")
    @MojoParameter(name = "siteDirectory", value = "src/site")
    @Test
    public void testSkipEmptyReportConfiguration(CpdReport mojo) throws Exception {
        mojo.execute();

        Path outputDir = mojo.getReportOutputDirectory().toPath();
        String filename = mojo.getOutputPath() + ".html";

        Path generatedReport = outputDir.resolve(filename);
        assertFalse(Files.exists(generatedReport));
    }

    @Basedir("/unit/empty-report")
    @InjectMojo(goal = "cpd", pom = "cpd-empty-report-plugin-config.xml")
    @MojoParameter(name = "siteDirectory", value = "src/site")
    @Test
    public void testEmptyReportConfiguration(CpdReport mojo) throws Exception {
        mojo.execute();

        Path outputDir = mojo.getReportOutputDirectory().toPath();
        String filename = mojo.getOutputPath() + ".html";

        Path generatedReport = outputDir.resolve(filename);
        assertTrue(Files.exists(generatedReport), generatedReport.toAbsolutePath() + " does not exist");

        String str = readFile(generatedReport);
        assertFalse(lowerCaseContains(str, "Hello.java"));
        assertTrue(str.contains("CPD found no problems in your source code."));
        assertTrue(str.contains("href=\"https://docs.pmd-code.org/latest/pmd_userdocs_cpd.html\""), str);
    }

    @Basedir("/unit/default-configuration")
    @InjectMojo(goal = "cpd", pom = "cpd-default-configuration-plugin-config.xml")
    @MojoParameter(name = "siteDirectory", value = "src/site")
    @Test
    public void testCpdEncodingConfiguration(CpdReport mojo) throws Exception {
        String originalEncoding = System.getProperty("file.encoding");
        try {
            System.setProperty("file.encoding", "UTF-16");

            mojo.execute();

            // check if the CPD files were generated
            Path generatedFile = Paths.get(getBasedir(), "target/test/unit/default-configuration/target/cpd.xml");
            assertTrue(Files.exists(generatedFile));
            String str = readFile(generatedFile);
            assertTrue(lowerCaseContains(str, "AppSample.java"));
        } finally {
            System.setProperty("file.encoding", originalEncoding);
        }
    }

    @Basedir("/unit/default-configuration")
    @InjectMojo(goal = "cpd", pom = "cpd-javascript-plugin-config.xml")
    @MojoParameter(name = "siteDirectory", value = "src/site")
    @Test
    public void testCpdJavascriptConfiguration(CpdReport mojo) throws Exception {
        mojo.execute();

        // verify the generated file exists and violations are reported
        Path generatedFile = Paths.get(getBasedir(), "target/test/unit/default-configuration/target/cpd.xml");
        assertTrue(Files.exists(generatedFile));
        String str = readFile(generatedFile);
        assertTrue(lowerCaseContains(str, "Sample.js"));
        assertTrue(lowerCaseContains(str, "SampleDup.js"));
    }

    /**
     * MPMD-187: nothing is generated when CPD is skipped.
     */
    @Basedir("/unit/default-configuration")
    @InjectMojo(goal = "cpd", pom = "cpd-default-configuration-plugin-config.xml")
    @MojoParameter(name = "siteDirectory", value = "src/site")
    @MojoParameter(name = "skip", value = "true")
    @Test
    public void testSkipConfiguration(CpdReport mojo) throws Exception {
        Path cpdXml = Paths.get(getBasedir(), "target/test/unit/default-configuration/target/cpd.xml");
        Path generatedReport = mojo.getReportOutputDirectory().toPath().resolve(mojo.getOutputPath() + ".html");
        FileUtils.deleteQuietly(cpdXml.toFile());
        FileUtils.deleteQuietly(generatedReport.toFile());

        mojo.execute();

        assertFalse(Files.exists(cpdXml));
        assertFalse(Files.exists(generatedReport));

        // the fact, the CPD execution has been skipped, should be logged
        String output = CapturingPrintStream.getOutput();
        assertTrue(output.contains("Skipping org.apache.maven.plugins:maven-pmd-plugin"), output);
    }

    /**
     * MPMD-289: the xml report is written even if only the html report is requested, since the cpd-check goal reads it.
     */
    @Basedir("/unit/default-configuration")
    @InjectMojo(goal = "cpd", pom = "cpd-default-configuration-plugin-config.xml")
    @MojoParameter(name = "siteDirectory", value = "src/site")
    @MojoParameter(name = "format", value = "html")
    @Test
    public void testFormatHtmlStillWritesXml(CpdReport mojo) throws Exception {
        Path cpdXml = Paths.get(getBasedir(), "target/test/unit/default-configuration/target/cpd.xml");
        FileUtils.deleteQuietly(cpdXml.toFile());

        mojo.execute();

        assertTrue(Files.exists(mojo.getReportOutputDirectory().toPath().resolve(mojo.getOutputPath() + ".html")));
        assertTrue(Files.exists(cpdXml));
        assertTrue(readFile(cpdXml, StandardCharsets.UTF_8).contains("</pmd-cpd>"));
    }

    /**
     * MPMD-290: CPD tokenizes C# sources, so the license header comment is not reported as duplication.
     */
    @Basedir("/unit/default-configuration")
    @InjectMojo(goal = "cpd", pom = "cpd-cs-plugin-config.xml")
    @MojoParameter(name = "siteDirectory", value = "src/site")
    @Test
    public void testCpdCSharpConfiguration(CpdReport mojo) throws Exception {
        Path generatedFile = Paths.get(getBasedir(), "target/test/unit/default-configuration/target/cpd.xml");
        FileUtils.deleteQuietly(generatedFile.toFile());

        mojo.execute();

        assertTrue(Files.exists(generatedFile));
        String str = readFile(generatedFile, StandardCharsets.UTF_8);
        assertEquals(1, StringUtils.countMatches(str, "<duplication"));

        // no duplication for the license header - if this is reported, then CPD uses the wrong language/tokenizer
        assertFalse(str.contains("<duplication lines=\"20\" tokens=\"148\">"));
        assertFalse(str.contains("line=\"1\""));

        // the only valid duplication
        assertTrue(str.contains("<duplication lines=\"7\" tokens=\"26\">"));
        assertTrue(str.contains("line=\"20\""));
    }

    @Basedir("/unit/default-configuration")
    @InjectMojo(goal = "cpd", pom = "cpd-jsp-plugin-config.xml")
    @MojoParameter(name = "siteDirectory", value = "src/site")
    @Test
    public void testCpdJspConfiguration(CpdReport mojo) throws Exception {
        mojo.execute();

        // verify the generated file exists and violations are reported
        Path generatedFile = Paths.get(getBasedir(), "target/test/unit/default-configuration/target/cpd.xml");
        assertTrue(Files.exists(generatedFile));
        String str = readFile(generatedFile);
        assertTrue(lowerCaseContains(str, "sample.jsp"));
        assertTrue(lowerCaseContains(str, "sampleDup.jsp"));
    }

    @Basedir("/unit/default-configuration")
    @InjectMojo(goal = "cpd", pom = "cpd-report-cpd-exclusions-configuration-plugin-config.xml")
    @MojoParameter(name = "siteDirectory", value = "src/site")
    @Test
    public void testExclusionsConfiguration(CpdReport mojo) throws Exception {
        mojo.execute();

        // verify the generated file exists and no duplications are reported
        Path generatedFile = Paths.get(getBasedir(), "target/test/unit/default-configuration/target/cpd.xml");
        assertTrue(Files.exists(generatedFile));
        String str = readFile(generatedFile);
        assertEquals(0, StringUtils.countMatches(str, "<duplication"));
    }

    @Basedir("/unit/CpdReportTest")
    @InjectMojo(goal = "cpd", pom = "with-cpd-errors/pom.xml")
    @MojoParameter(name = "siteDirectory", value = "src/site")
    @Test
    public void testWithCpdErrors(CpdReport mojo) throws Exception {
        try {
            mojo.execute();

            fail("MojoExecutionException must be thrown");
        } catch (MojoExecutionException e) {
            assertMavenReportException("There was 1 error while executing CPD", e);
            assertReportContains("Lexical error in file");
            assertReportContains("BadFile.java");
        }
    }

    private static void assertMavenReportException(String expectedMessage, Exception exception) {
        MavenReportException cause = (MavenReportException) exception.getCause();
        String message = cause.getMessage();
        assertTrue(
                message.contains(expectedMessage),
                "Wrong message: expected: " + expectedMessage + ", but was: " + message);
    }

    private static void assertReportContains(String expectedMessage) throws IOException {
        Path path = Paths.get(getBasedir(), "target/test/unit/CpdReportTest/with-cpd-errors/target/cpd.xml");
        String report = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);

        assertTrue(
                report.contains(expectedMessage), "Expected '" + expectedMessage + "' in cpd.xml, but was:\n" + report);
    }

    /**
     * Read the contents of the specified file into a string.
     */
    protected String readFile(Path file) throws IOException {
        return new String(Files.readAllBytes(file));
    }

    private static String readFile(Path file, Charset charset) throws IOException {
        return new String(Files.readAllBytes(file), charset);
    }
}
