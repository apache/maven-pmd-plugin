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
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;

/**
 * Base class for goals, which execute PMD or CPD during the build, without creating
 * a site report. The analysis always produces the XML result file ({@code pmd.xml} or {@code cpd.xml})
 * in the {@link #targetDirectory}, so that it can be consumed by other tools.
 * The HTML report is only created by the report goals.
 *
 * @since 3.29.0
 */
public abstract class AbstractPmdAnalysisMojo extends AbstractMojo {
    // ----------------------------------------------------------------------
    // Configurables
    // ----------------------------------------------------------------------

    /**
     * The output directory for the XML result file. The XML result file is always created.
     */
    @Parameter(property = "project.build.directory", required = true)
    protected File targetDirectory;

    /**
     * Set the output format type, in addition to the XML result file. Must be one of: "none", "csv", "xml", "txt",
     * "sarif" or the full class name of the PMD renderer to use. See the net.sourceforge.pmd.renderers package javadoc
     * for available renderers. XML is produced in any case.
     * <p>
     * The format "sarif" creates the files <code>pmd.sarif.json</code> and <code>cpd.sarif.json</code>. They are
     * always encoded in UTF-8, regardless of the configured output encoding. CPD needs at least PMD 7.31.0 for it.
     * <p>
     * Note: The format "html" is not supported by this goal. The HTML report is only created by the report goals.
     *
     * @since 3.29.0
     */
    @Parameter(property = "format", defaultValue = "xml")
    protected String format = "xml";

    /**
     * A list of files to exclude from checks. Can contain Ant-style wildcards and double wildcards. Note that these
     * exclusion patterns only operate on the path of a source file relative to its source root directory. In other
     * words, files are excluded based on their package and/or class name. If you want to exclude entire source root
     * directories, use the parameter <code>excludeRoots</code> instead.
     * If a file matches both includes and excludes, it is excluded.
     *
     * @since 3.29.0
     */
    @Parameter
    private List<String> excludes;

    /**
     * A list of files to check. Can contain Ant-style wildcards and double wildcards. Defaults to
     * **\/*.java. If a file matches both includes and excludes, it is excluded.
     *
     * @since 3.29.0
     */
    @Parameter
    private List<String> includes;

    /**
     * Specifies the location of the source directories to be used for PMD.
     * Defaults to <code>project.compileSourceRoots</code>.
     *
     * @since 3.29.0
     */
    @Parameter(defaultValue = "${project.compileSourceRoots}")
    private List<String> compileSourceRoots;

    /**
     * The directories containing the test-sources to be used for PMD.
     * Defaults to <code>project.testCompileSourceRoots</code>
     *
     * @since 3.29.0
     */
    @Parameter(defaultValue = "${project.testCompileSourceRoots}")
    private List<String> testSourceRoots;

    /**
     * The project source directories that should be excluded.
     *
     * @since 3.29.0
     */
    @Parameter
    private File[] excludeRoots;

    /**
     * Run PMD on the tests as well.
     *
     * @since 3.29.0
     */
    @Parameter(defaultValue = "false")
    protected boolean includeTests;

    /**
     * Whether to build an aggregated report at the root, or build individual reports.
     *
     * @since 2.2
     * @deprecated since 3.15.0 Use the goal <code>pmd:aggregate-check</code> or
     * <code>pmd:aggregate-cpd-check</code> instead.
     */
    @Parameter(property = "aggregate", defaultValue = "false")
    @Deprecated
    protected boolean aggregate;

    /**
     * File that lists classes and rules to be excluded from failures.
     * For PMD, this is a properties file. For CPD, this
     * is a text file that contains comma-separated lists of classes
     * that are allowed to duplicate.
     * Use <code>pmdExcludeFromFailureFile</code> and <code>cpdExcludeFromFailureFile</code> to configure a separate
     * file for the PMD and the CPD goals, which take precedence over this parameter.
     *
     * @since 3.0
     */
    @Parameter(property = "pmd.excludeFromFailureFile", defaultValue = "")
    protected String excludeFromFailureFile;

    /**
     * <p>
     * Selects the JDK toolchain whose Java platform classes PMD uses for type resolution.
     * This overrules the toolchain selected by the maven-toolchain-plugin.
     * PMD and CPD always run in the JVM that runs Maven, whatever toolchain is selected.
     * The CPD goals ignore this parameter.
     * </p>
     *
     * <p>Examples:</p>
     * (see <a href="https://maven.apache.org/guides/mini/guide-using-toolchains.html">
     *     Guide to Toolchains</a> for more info)
     *
     * <pre>
     * {@code
     *    <configuration>
     *        ...
     *        <jdkToolchain>
     *            <version>1.11</version>
     *        </jdkToolchain>
     *    </configuration>
     *    }
     * </pre>
     *
     * <strong>note:</strong> requires at least Maven 3.3.1.
     *
     * @since 3.29.0
     */
    @Parameter
    private Map<String, String> jdkToolchain;

    /**
     * Specifies the encoding of the source files.
     *
     * @since 3.29.0
     */
    @Parameter(property = "encoding", defaultValue = "${project.build.sourceEncoding}")
    private String inputEncoding;

    /**
     * Specifies the encoding of the created result files.
     *
     * @since 3.29.0
     */
    @Parameter(property = "outputEncoding", defaultValue = "${project.reporting.outputEncoding}")
    private String outputEncoding;

    // ----------------------------------------------------------------------
    // Read-only parameters
    // ----------------------------------------------------------------------

    /**
     * The project to analyze.
     */
    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    protected MavenProject project;

    /**
     * The projects in the reactor for aggregation.
     */
    @Parameter(defaultValue = "${reactorProjects}", readonly = true)
    protected List<MavenProject> reactorProjects;

    /**
     * The current build session instance.
     */
    @Parameter(defaultValue = "${session}", required = true, readonly = true)
    protected MavenSession session;

    /**
     * Determines whether the analysis should be executed for the current project at all.
     *
     * @return <code>false</code> if the current project should be skipped
     */
    protected boolean canExecuteAnalysis() {
        if (aggregate && !project.isExecutionRoot()) {
            return false;
        }

        return isAggregator() || !"pom".equalsIgnoreCase(project.getPackaging());
    }

    /**
     * Executes the analysis. After that, the XML result file exists in the {@link #targetDirectory}.
     *
     * @throws MojoExecutionException if the analysis fails
     */
    protected final void executeAnalysis() throws MojoExecutionException {
        if ("html".equals(format)) {
            getLog().warn("The format \"html\" is not supported by this goal. Only the XML result file is created. "
                    + "Use the report goals during site generation to create the HTML report.");
        }

        ClassLoader origLoader = Thread.currentThread().getContextClassLoader();
        try {
            Thread.currentThread().setContextClassLoader(this.getClass().getClassLoader());
            doExecuteAnalysis(getFilesToProcess());
        } catch (IOException e) {
            throw new MojoExecutionException("Failed to determine files to process", e);
        } finally {
            Thread.currentThread().setContextClassLoader(origLoader);
        }
    }

    /**
     * Executes PMD or CPD on the given files. Must create the XML result file in the {@link #targetDirectory}.
     *
     * @param filesToProcess the files to analyze
     * @throws MojoExecutionException if the analysis fails
     */
    protected abstract void doExecuteAnalysis(Map<File, PmdFileInfo> filesToProcess) throws MojoExecutionException;

    /**
     * Convenience method to get files the PMD tool will analyze.
     *
     * @return the files the PMD tool will analyze
     * @throws IOException if an I/O error occurs during construction of the
     *                     canonical paths of the files
     */
    protected Map<File, PmdFileInfo> getFilesToProcess() throws IOException {
        return new SourceFileCollector(getLog())
                .project(project)
                .reactorProjects(reactorProjects)
                .compileSourceRoots(compileSourceRoots)
                .testSourceRoots(testSourceRoots)
                .excludeRoots(excludeRoots)
                .includes(includes)
                .excludes(excludes)
                .includeTests(includeTests)
                .aggregate(aggregate)
                .aggregator(isAggregator())
                .collect();
    }

    protected Collection<MavenProject> getAggregatedProjects() {
        return SourceFileCollector.getAggregatedProjects(project, reactorProjects);
    }

    protected boolean isAggregator() {
        // returning here aggregate for backwards compatibility
        return aggregate;
    }

    public Map<String, String> getJdkToolchain() {
        return jdkToolchain;
    }

    /**
     * @return the encoding of the source files, never <code>null</code>
     */
    protected String getInputEncoding() {
        return inputEncoding == null ? Charset.defaultCharset().name() : inputEncoding;
    }

    /**
     * @return the encoding of the result files, never <code>null</code>
     */
    protected String getOutputEncoding() {
        return outputEncoding == null ? StandardCharsets.UTF_8.name() : outputEncoding;
    }
}
