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

import javax.inject.Inject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.plugins.pmd.exec.PmdRequest;
import org.apache.maven.plugins.pmd.exec.PmdServiceExecutor;
import org.apache.maven.plugins.pmd.model.PmdErrorDetail;
import org.apache.maven.plugins.pmd.model.PmdFile;
import org.apache.maven.plugins.pmd.model.Violation;
import org.apache.maven.plugins.pmd.model.io.xpp3.PmdXpp3Reader;
import org.apache.maven.reporting.MavenReportException;
import org.codehaus.plexus.util.xml.pull.XmlPullParserException;

/**
 * Executes PMD and fails the build if there were any PMD violations in the source code.
 * <p>
 * The analysis is executed directly by this goal. The XML result file {@code pmd.xml} is always created
 * in the {@code targetDirectory} - even if the build fails due to violations - so that it can be consumed by other
 * tools. No HTML report is created; use the report goal <code>pmd:pmd</code> during site generation for that.
 * <p>
 * Note: Before 3.29.0, this goal forked the report goal <code>pmd:pmd</code>.
 *
 * @since 2.0
 */
@Mojo(
        name = "check",
        defaultPhase = LifecyclePhase.VERIFY,
        threadSafe = true,
        requiresDependencyResolution = ResolutionScope.TEST)
public class PmdViolationCheckMojo extends AbstractPmdViolationCheckMojo<Violation> {

    private final PmdServiceExecutor serviceExecutor;

    private final PmdRequestSupport requestSupport;

    @Inject
    public PmdViolationCheckMojo(PmdServiceExecutor serviceExecutor, PmdRequestSupport requestSupport) {
        super(new ExcludeViolationsFromFile());
        this.serviceExecutor = serviceExecutor;
        this.requestSupport = requestSupport;
    }

    /**
     * What priority level to fail the build on.
     * PMD violations are assigned a priority from 1 (most severe) to 5 (least severe) according
     * to the rule's priority.
     * Violations at or less than this priority level are considered failures and will fail
     * the build if {@code failOnViolation=true} and the count exceeds {@code maxAllowedViolations}.
     * The other violations will be regarded as warnings and will be displayed in the build output
     * if {@code verbose=true}.
     * Setting a value of 5 will treat all violations as failures, which may cause the build to fail.
     * Setting a value of 1 will treat all violations as warnings.
     * Only values from 1 to 5 are valid.
     */
    @Parameter(property = "pmd.failurePriority", defaultValue = "5", required = true)
    private int failurePriority = 5;

    /**
     * Skip the PMD checks. Most useful on the command line via "-Dpmd.skip=true".
     */
    @Parameter(property = "pmd.skip", defaultValue = "false")
    private boolean skip;

    /**
     * The target JDK to analyze based on. Should match the source used in the compiler plugin.
     * Valid values depend on the used PMD version.
     * Most common values are numbers which are equal to JDKs vendors offer LTS for.
     *
     * <p>The full list of supported Java versions for each PMD version is available at
     * <a href="https://docs.pmd-code.org/latest/pmd_languages_java.html">Java support (PMD)</a>.</p>
     *
     * <p>The {@code targetJdk} version is used to resolve java platform classes from a configured
     * toolchain for type resolution, see <a href="examples/targetJdk.html">Target JDK and Toolchains</a>.</p>
     *
     * <p>
     *   <b>Note:</b> this parameter is only used if the language parameter is set to <code>java</code>.
     * </p>
     *
     * <p>If not set, the value of {@code maven.compiler.release} is used, or {@code maven.compiler.source} when no
     * release is set, as the Maven Compiler Plugin does.</p>
     *
     * @since 3.29.0
     */
    @Parameter(property = "targetJdk")
    private String targetJdk;

    /**
     * The {@code maven.compiler.release} property, used when {@link #targetJdk} is not set.
     */
    @Parameter(defaultValue = "${maven.compiler.release}", readonly = true)
    private String compilerRelease;

    /**
     * The {@code maven.compiler.source} property, used when neither {@link #targetJdk} nor
     * {@code maven.compiler.release} is set.
     */
    @Parameter(defaultValue = "${maven.compiler.source}", readonly = true)
    private String compilerSource;

    /**
     * The programming language to be analyzed by PMD. Valid values are currently <code>java</code>,
     * <code>javascript</code> and <code>jsp</code>.
     *
     * @since 3.29.0
     */
    @Parameter(defaultValue = "java")
    private String language;

    /**
     * The rule priority threshold; rules with lower priority than this will not be evaluated.
     *
     * @since 3.29.0
     */
    @Parameter(property = "minimumPriority", defaultValue = "5")
    private int minimumPriority = 5;

    /**
     * File that lists classes and rules to be excluded from failures of the PMD goals only.
     * Takes precedence over <code>excludeFromFailureFile</code>, which is used if this parameter is not set.
     * Allows to configure the PMD and CPD exclude files side by side in one shared <code>&lt;configuration&gt;</code>.
     *
     * @since 3.29.0
     */
    @Parameter
    protected String pmdExcludeFromFailureFile;

    /**
     * The PMD rulesets to use. See the
     * <a href="https://docs.pmd-code.org/latest/pmd_rules_java.html">Stock Java Rulesets</a> for a
     * list of available rules.
     * Defaults to a custom ruleset provided by this maven plugin
     * (<code>/rulesets/java/maven-pmd-plugin-default.xml</code>).
     *
     * @since 3.29.0
     */
    @Parameter
    private String[] rulesets = new String[] {"/rulesets/java/maven-pmd-plugin-default.xml"};

    /**
     * Controls whether the project's compile/test classpath should be passed to PMD to enable its type resolution
     * feature.
     *
     * @since 3.29.0
     */
    @Parameter(property = "pmd.typeResolution", defaultValue = "true")
    private boolean typeResolution;

    /**
     * Controls whether PMD will track benchmark information.
     *
     * @since 3.29.0
     */
    @Parameter(property = "pmd.benchmark", defaultValue = "false")
    private boolean benchmark;

    /**
     * Benchmark output filename.
     *
     * @since 3.29.0
     */
    @Parameter(property = "pmd.benchmarkOutputFilename", defaultValue = "${project.build.directory}/pmd-benchmark.txt")
    private String benchmarkOutputFilename;

    /**
     * Source level marker used to indicate whether a RuleViolation should be suppressed. If it is not set, PMD's
     * default will be used, which is <code>NOPMD</code>. See also <a
     * href="https://docs.pmd-code.org/latest/pmd_userdocs_suppressing_warnings.html">PMD &#x2013; Suppressing warnings</a>.
     *
     * @since 3.29.0
     */
    @Parameter(property = "pmd.suppressMarker")
    private String suppressMarker;

    /**
     * Per default pmd executions error are ignored to not break the whole.
     *
     * @since 3.29.0
     */
    @Parameter(property = "pmd.skipPmdError", defaultValue = "true")
    private boolean skipPmdError;

    /**
     * Enables the analysis cache, which speeds up PMD. This
     * requires a cache file that contains the results of the last
     * PMD run. Thus, the cache is only effective if this file is
     * not cleaned between runs.
     *
     * @since 3.29.0
     */
    @Parameter(property = "pmd.analysisCache", defaultValue = "false")
    private boolean analysisCache;

    /**
     * The location of the analysis cache, if it is enabled.
     * This file contains the results of the last PMD run and must not be cleaned
     * between consecutive PMD runs. Otherwise, the cache is not in use.
     * If the file doesn't exist, PMD executes as if no cache is enabled and
     * all files are analyzed. Otherwise, only changed files will be analyzed again.
     *
     * @since 3.29.0
     */
    @Parameter(property = "pmd.analysisCacheLocation", defaultValue = "${project.build.directory}/pmd/pmd.cache")
    private String analysisCacheLocation;

    /**
     * Before PMD is executed, the configured rulesets are resolved and copied into this directory.
     *
     * @since 3.29.0
     */
    @Parameter(property = "pmd.rulesetsTargetDirectory", defaultValue = "${project.build.directory}/pmd/rulesets")
    private File rulesetsTargetDirectory;

    /**
     * Controls the number of threads used by PMD Analysis for the given goal.
     * This can be an integer, or a float (or int) followed by the letter `C`, eg `0.5C` or `1C`.
     * In the latter case, the float will be multiplied by the number of cores of the host machine, and rounded down to an integer.
     * If the specified number of threads is zero, then PMD will use the main thread for everything. If it is `n` > 0,
     * PMD will spawn `n` separate analysis threads besides the main thread.
     * The default behaviour is deferred to PMD and is currently 1C i.e. one thread per core on the host machine.
     *
     * @since 3.29.0
     */
    @Parameter(property = "pmd.executionThreads")
    private String executionThreads;

    /**
     * Additional file to which the PMD result in the configured <code>format</code> is written, for example
     * <code>${project.build.directory}/reports/pmd.csv</code>. Missing parent directories are created and an
     * existing file is overwritten. The default result files in the <code>targetDirectory</code> are always written,
     * too. If the configured <code>format</code> doesn't produce a file of its own (<code>none</code>,
     * <code>html</code>, or when there are no files to analyze), the XML result is written to this file, if the goal
     * writes one.
     *
     * @since 3.29.0
     */
    @Parameter(property = "pmd.outputFile")
    private File pmdOutputFile;

    /**
     * Configures the PMD rulesets to be used directly.
     * Note: Usually the rulesets are configured via the property.
     *
     * @param rulesets the PMD rulesets to be used
     * @see #rulesets
     */
    public void setRulesets(String[] rulesets) {
        this.rulesets = Arrays.copyOf(rulesets, rulesets.length);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (skip) {
            getLog().info("Skipping PMD execution");
            return;
        }

        executeCheck("pmd.xml", "PMD", "violation", failurePriority);
    }

    /**
     * @return the explicit {@code targetJdk}, else {@code maven.compiler.release}, else {@code maven.compiler.source}
     */
    private String getTargetJdk() {
        return PmdRequestSupport.resolveTargetJdk(targetJdk, compilerRelease, compilerSource);
    }

    @Override
    protected void doExecuteAnalysis(Map<File, PmdFileInfo> filesToProcess) throws MojoExecutionException {
        try {
            PmdRequest request = new PmdRequest();
            request.setLanguageAndVersion(language, getTargetJdk());
            request.setRulesets(requestSupport.resolveRulesets(project, session, rulesets, rulesetsTargetDirectory));
            request.setAuxClasspath(
                    typeResolution
                            ? requestSupport.determineAuxClasspath(
                                    project,
                                    isAggregator() ? getAggregatedProjects() : null,
                                    includeTests,
                                    language,
                                    getTargetJdk(),
                                    getJdkToolchain(),
                                    session)
                            : null);
            request.setSourceEncoding(getInputEncoding());
            request.addFiles(filesToProcess.keySet());
            request.setMinimumPriority(minimumPriority);
            request.setSuppressMarker(suppressMarker);
            request.setBenchmarkOutputLocation(benchmark ? benchmarkOutputFilename : null);
            request.setAnalysisCacheLocation(analysisCache ? analysisCacheLocation : null);
            request.setExcludeFromFailureFile(getExcludeFromFailureFile());
            request.setTargetDirectory(targetDirectory.getAbsolutePath());
            request.setOutputEncoding(getOutputEncoding());
            request.setFormat(format);
            request.setOutputFile(pmdOutputFile);
            request.setSkipPmdError(skipPmdError);
            // no site report: the XML result file is not copied into the report output directory
            request.setIncludeXmlInReports(false);
            request.setJdkToolchain(getJdkToolchain());
            request.setExecutionThreads(PmdRequestSupport.numThreads(executionThreads));

            serviceExecutor.execute(request);
        } catch (MavenReportException e) {
            throw new MojoExecutionException(e.getMessage(), e);
        }
    }
    /**
     * {@inheritDoc}
     */
    @Override
    protected void printError(Violation item, String severity) {

        StringBuilder buff = new StringBuilder(100);
        buff.append("PMD ").append(severity).append(": ");
        if (item.getViolationClass() != null) {
            if (item.getViolationPackage() != null) {
                buff.append(item.getViolationPackage());
                buff.append(".");
            }
            buff.append(item.getViolationClass());
        } else {
            buff.append(item.getFileName());
        }
        buff.append(":");
        buff.append(item.getBeginline());
        buff.append(" Rule:").append(item.getRule());
        buff.append(" Priority:").append(item.getPriority());
        buff.append(" ").append(item.getText()).append(".");

        this.getLog().warn(buff.toString());
    }

    @Override
    protected List<Violation> getErrorDetails(File pmdFile) throws XmlPullParserException, IOException {
        try (InputStream in = new FileInputStream(pmdFile)) {
            PmdXpp3Reader reader = new PmdXpp3Reader();
            PmdErrorDetail details = reader.read(in, false);
            List<Violation> violations = new ArrayList<>();
            for (PmdFile file : details.getFiles()) {
                String fullPath = file.getName();

                for (Violation violation : file.getViolations()) {
                    violation.setFileName(getFilename(fullPath, violation.getViolationPackage()));
                    violations.add(violation);
                }
            }
            return violations;
        }
    }

    @Override
    protected int getPriority(Violation errorDetail) {
        return errorDetail.getPriority();
    }

    @Override
    protected ViolationDetails<Violation> newViolationDetailsInstance() {
        return new ViolationDetails<>();
    }

    private String getFilename(String fullpath, String pkg) {
        int index = fullpath.lastIndexOf(File.separatorChar);

        while (pkg != null && !pkg.isEmpty()) {
            index = fullpath.substring(0, index).lastIndexOf(File.separatorChar);

            int dot = pkg.indexOf('.');

            if (dot < 0) {
                break;
            }
            pkg = pkg.substring(dot + 1);
        }

        return fullpath.substring(index + 1);
    }

    @Override
    protected String getExcludeFromFailureFile() {
        return PmdRequestSupport.resolveExcludeFromFailureFile(pmdExcludeFromFailureFile, excludeFromFailureFile);
    }
}
