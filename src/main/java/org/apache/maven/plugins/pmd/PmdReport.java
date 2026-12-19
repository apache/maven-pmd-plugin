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
import java.io.IOException;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;

import net.sourceforge.pmd.renderers.Renderer;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.plugins.pmd.exec.PmdExecutor;
import org.apache.maven.plugins.pmd.exec.PmdRequest;
import org.apache.maven.plugins.pmd.exec.PmdResult;
import org.apache.maven.plugins.pmd.exec.PmdServiceExecutor;
import org.apache.maven.reporting.MavenReportException;
import org.codehaus.plexus.i18n.I18N;

/**
 * Creates a PMD site report based on the rulesets and configuration set in the plugin.
 * It can also generate a pmd output file aside from the site report in any of the following formats: xml, csv or txt.
 * The XML result file {@code pmd.xml} is always created.
 * <p>
 * This goal is intended for site generation. To analyze the code during the build without creating
 * the HTML report, use the goal <code>pmd:check</code>.
 *
 * @author Brett Porter
 * @version $Id$
 * @since 2.0
 */
@Mojo(name = "pmd", threadSafe = true, requiresDependencyResolution = ResolutionScope.TEST)
public class PmdReport extends AbstractPmdReport {
    /**
     * The target JDK to analyze based on. Should match the source used in the compiler plugin.
     * Valid values depend on the used PMD version.
     * Most common values are numbers which are equal to JDKs vendors offer LTS for.
     *
     * <p>The full list of supported Java versions for each PMD version is available at
     * <a href="https://docs.pmd-code.org/latest/pmd_languages_java.html">Java support (PMD)</a>.</p>
     *
     * <p>You can override the default PMD version by specifying PMD as a dependency,
     * see <a href="examples/upgrading-PMD-at-runtime.html">Upgrading PMD at Runtime</a>.</p>
     *
     * <p>The {@code targetJdk} version is used to resolve java platform classes from a configured
     * toolchain for type resolution, see <a href="examples/targetJdk.html">Target JDK and Toolchains</a>
     * and <a href="faq.html#typeresolution_aggregate">Why do I get sometimes false positive and/or false negative
     * violations?</a>.</p>
     *
     * <p>
     *   <b>Note:</b> this parameter is only used if the language parameter is set to <code>java</code>.
     * </p>
     * <p>If not set, the value of {@code maven.compiler.release} is used, or {@code maven.compiler.source} when no
     * release is set, as the Maven Compiler Plugin does.</p>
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
     * @since 3.0
     */
    @Parameter(defaultValue = "java")
    private String language;

    /**
     * The rule priority threshold; rules with lower priority than this will not be evaluated.
     *
     * @since 2.1
     */
    @Parameter(property = "minimumPriority", defaultValue = "5")
    private int minimumPriority = 5;

    /**
     * Skip the PMD report generation. Most useful on the command line via "-Dpmd.skip=true".
     *
     * @since 2.1
     */
    @Parameter(property = "pmd.skip", defaultValue = "false")
    private boolean skip;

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
     */
    @Parameter
    String[] rulesets = new String[] {"/rulesets/java/maven-pmd-plugin-default.xml"};

    /**
     * Controls whether the project's compile/test classpath should be passed to PMD to enable its type resolution
     * feature.
     *
     * @since 3.0
     * @see #targetJdk
     */
    @Parameter(property = "pmd.typeResolution", defaultValue = "true")
    private boolean typeResolution;

    /**
     * Controls whether PMD will track benchmark information.
     *
     * @since 3.1
     */
    @Parameter(property = "pmd.benchmark", defaultValue = "false")
    private boolean benchmark;

    /**
     * Benchmark output filename.
     *
     * @since 3.1
     */
    @Parameter(property = "pmd.benchmarkOutputFilename", defaultValue = "${project.build.directory}/pmd-benchmark.txt")
    private String benchmarkOutputFilename;

    /**
     * Source level marker used to indicate whether a RuleViolation should be suppressed. If it is not set, PMD's
     * default will be used, which is <code>NOPMD</code>. See also <a
     * href="https://docs.pmd-code.org/latest/pmd_userdocs_suppressing_warnings.html">PMD &#x2013; Suppressing warnings</a>.
     *
     * @since 3.4
     */
    @Parameter(property = "pmd.suppressMarker")
    private String suppressMarker;

    /**
     * Per default pmd executions error are ignored to not break the whole.
     *
     * @since 3.1
     */
    @Parameter(property = "pmd.skipPmdError", defaultValue = "true")
    private boolean skipPmdError;

    /**
     * Enables the analysis cache, which speeds up PMD. This
     * requires a cache file that contains the results of the last
     * PMD run. Thus, the cache is only effective if this file is
     * not cleaned between runs.
     *
     * @since 3.8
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
     * @since 3.8
     */
    @Parameter(property = "pmd.analysisCacheLocation", defaultValue = "${project.build.directory}/pmd/pmd.cache")
    private String analysisCacheLocation;

    /**
     * Also render processing errors into the HTML report.
     * Processing errors are problems, that PMD encountered while executing the rules.
     * It can be parsing errors or exceptions during rule execution.
     * Processing errors indicate a bug in PMD and the information provided help in
     * reporting and fixing bugs in PMD.
     *
     * @since 3.9.0
     */
    @Parameter(property = "pmd.renderProcessingErrors", defaultValue = "true")
    private boolean renderProcessingErrors = true;

    /**
     * Also render the rule priority into the HTML report.
     *
     * @since 3.10.0
     */
    @Parameter(property = "pmd.renderRuleViolationPriority", defaultValue = "true")
    private boolean renderRuleViolationPriority = true;

    /**
     * Add a section in the HTML report, that groups the found violations by rule priority
     * in addition to grouping by file.
     *
     * @since 3.12.0
     */
    @Parameter(property = "pmd.renderViolationsByPriority", defaultValue = "true")
    private boolean renderViolationsByPriority = true;

    /**
     * Add a section in the HTML report that lists the suppressed violations.
     *
     * @since 3.17.0
     */
    @Parameter(property = "pmd.renderSuppressedViolations", defaultValue = "true")
    private boolean renderSuppressedViolations = true;

    /**
     * Before PMD is executed, the configured rulesets are resolved and copied into this directory.
     * <p>Note: Before 3.13.0, this was by default ${project.build.directory}.
     *
     * @since 3.13.0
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
     * Internationalization component.
     */
    private final I18N i18n;

    private final PmdServiceExecutor serviceExecutor;

    private final PmdRequestSupport requestSupport;

    /**
     * Contains the result of the last PMD execution.
     * It might be <code>null</code> which means, that PMD
     * has not been executed yet.
     */
    private PmdResult pmdResult;

    @Inject
    public PmdReport(I18N i18n, PmdServiceExecutor serviceExecutor, PmdRequestSupport requestSupport) {
        this.i18n = i18n;
        this.serviceExecutor = serviceExecutor;
        this.requestSupport = requestSupport;
    }

    /**
     * @return the explicit {@code targetJdk}, else {@code maven.compiler.release}, else {@code maven.compiler.source}
     */
    private String getTargetJdk() {
        return PmdRequestSupport.resolveTargetJdk(targetJdk, compilerRelease, compilerSource);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getName(Locale locale) {
        return getI18nString(locale, "name");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getDescription(Locale locale) {
        return getI18nString(locale, "description");
    }

    /**
     * @param locale the locale
     * @param key    the key to search for
     * @return the text appropriate for the locale
     */
    protected String getI18nString(Locale locale, String key) {
        return i18n.getString("pmd-report", locale, "report.pmd." + key);
    }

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
    public void executeReport(Locale locale) throws MavenReportException {
        ClassLoader origLoader = Thread.currentThread().getContextClassLoader();
        try {
            Thread.currentThread().setContextClassLoader(this.getClass().getClassLoader());

            Map<File, PmdFileInfo> filesToProcess = getFilesToProcess();

            PmdReportRenderer renderer = new PmdReportRenderer(
                    getLog(),
                    getSink(),
                    i18n,
                    locale,
                    filesToProcess,
                    pmdResult.getViolations(),
                    renderRuleViolationPriority,
                    renderViolationsByPriority,
                    isAggregator());
            if (renderSuppressedViolations) {
                renderer.setSuppressedViolations(pmdResult.getSuppressedViolations());
            }
            if (renderProcessingErrors) {
                renderer.setProcessingErrors(pmdResult.getErrors());
            }

            renderer.render();
        } catch (IOException e) {
            throw new MavenReportException("Failed to determine files to process for PMD", e);
        } finally {
            Thread.currentThread().setContextClassLoader(origLoader);
        }
    }

    @Override
    public boolean canGenerateReport() throws MavenReportException {
        if (skip) {
            return false;
        }

        boolean result = canGenerateReportInternal();
        if (result) {
            executePmd();
            if (skipEmptyReport) {
                result = pmdResult.hasViolations();
            }
        }
        return result;
    }

    private void executePmd() throws MavenReportException {
        if (pmdResult != null) {
            // PMD has already been run
            getLog().debug("PMD has already been run - skipping redundant execution.");
            return;
        }

        Map<File, PmdFileInfo> filesToProcess;
        try {
            filesToProcess = getFilesToProcess();
        } catch (IOException e) {
            throw new MavenReportException("Can't get file list", e);
        }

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
        request.setExcludeFromFailureFile(
                PmdRequestSupport.resolveExcludeFromFailureFile(pmdExcludeFromFailureFile, excludeFromFailureFile));
        request.setTargetDirectory(targetDirectory.getAbsolutePath());
        request.setOutputEncoding(getOutputEncoding());
        request.setFormat(format);
        request.setOutputFile(pmdOutputFile);
        request.setSkipPmdError(skipPmdError);
        request.setIncludeXmlInReports(includeXmlInReports);
        request.setReportOutputDirectory(getReportOutputDirectory().getAbsolutePath());
        request.setJdkToolchain(getJdkToolchain());
        request.setExecutionThreads(PmdRequestSupport.numThreads(executionThreads));

        pmdResult = serviceExecutor.execute(request);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Deprecated
    public String getOutputName() {
        return "pmd";
    }

    @Override
    public String getOutputPath() {
        return "pmd";
    }

    /**
     * Create and return the correct renderer for the output type.
     *
     * @return the renderer based on the configured output
     * @throws org.apache.maven.reporting.MavenReportException if no renderer found for the output type
     * @deprecated Use {@link PmdExecutor#createRenderer(String, String)} instead.
     */
    @Deprecated
    public final Renderer createRenderer() throws MavenReportException {
        return PmdExecutor.createRenderer(format, getOutputEncoding());
    }
}
