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
import java.util.List;
import java.util.Map;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.pmd.exec.CpdRequest;
import org.apache.maven.plugins.pmd.exec.CpdServiceExecutor;
import org.apache.maven.plugins.pmd.model.CpdErrorDetail;
import org.apache.maven.plugins.pmd.model.CpdFile;
import org.apache.maven.plugins.pmd.model.Duplication;
import org.apache.maven.plugins.pmd.model.io.xpp3.CpdXpp3Reader;
import org.apache.maven.reporting.MavenReportException;
import org.codehaus.plexus.util.xml.pull.XmlPullParserException;

/**
 * Executes CPD and fails the build if there were any CPD violations in the source code.
 * <p>
 * The analysis is executed directly by this goal. The XML result file {@code cpd.xml} is always created
 * in the {@code targetDirectory} - even if the build fails due to duplications - so that it can be consumed by other
 * tools. No HTML report is created; use the report goal <code>pmd:cpd</code> during site generation for that.
 * <p>
 * Note: Before 3.29.0, this goal forked the report goal <code>pmd:cpd</code>.
 *
 * @since 2.0
 */
@Mojo(name = "cpd-check", defaultPhase = LifecyclePhase.VERIFY, threadSafe = true)
public class CpdViolationCheckMojo extends AbstractPmdViolationCheckMojo<Duplication> {

    /**
     * Skip the CPD violation checks. Most useful on the command line via "-Dcpd.skip=true".
     */
    @Parameter(property = "cpd.skip", defaultValue = "false")
    private boolean skip;

    /**
     * Whether to fail the build if the validation check fails.
     *
     * @since 3.0
     */
    @Parameter(property = "cpd.failOnViolation", defaultValue = "true", required = true)
    protected boolean failOnViolation;

    /**
     * File that lists classes that are allowed to duplicate to be excluded from failures of the CPD goals only.
     * Takes precedence over <code>excludeFromFailureFile</code>, which is used if this parameter is not set.
     * Allows to configure the CPD and PMD exclude files side by side in one shared <code>&lt;configuration&gt;</code>.
     *
     * @since 3.29.0
     */
    @Parameter(property = "cpd.excludeFromFailureFile")
    protected String cpdExcludeFromFailureFile;

    /**
     * The programming language to be analyzed by CPD. Valid values are currently <code>java</code>,
     * <code>javascript</code> or <code>jsp</code>.
     *
     * @since 3.29.0
     */
    @Parameter(defaultValue = "java")
    private String language;

    /**
     * The minimum number of tokens that need to be duplicated before it causes a violation.
     *
     * @since 3.29.0
     */
    @Parameter(property = "minimumTokens", defaultValue = "100")
    private int minimumTokens;

    /**
     * If true, CPD ignores literal value differences when evaluating a duplicate block. This means that
     * <code>foo=42;</code> and <code>foo=43;</code> will be seen as equivalent. You may want to run PMD with this
     * option off to start with and then switch it on to see what it turns up.
     *
     * @since 3.29.0
     */
    @Parameter(property = "cpd.ignoreLiterals", defaultValue = "false")
    private boolean ignoreLiterals;

    /**
     * Similar to <code>ignoreLiterals</code> but for identifiers; i.e., variable names, methods names, and so forth.
     *
     * @since 3.29.0
     */
    @Parameter(property = "cpd.ignoreIdentifiers", defaultValue = "false")
    private boolean ignoreIdentifiers;

    /**
     * If true, CPD ignores annotations.
     *
     * @since 3.29.0
     */
    @Parameter(property = "cpd.ignoreAnnotations", defaultValue = "false")
    private boolean ignoreAnnotations;

    /**
     * Additional file to which the CPD result in the configured <code>format</code> is written, for example
     * <code>${project.build.directory}/reports/cpd.csv</code>. Missing parent directories are created and an
     * existing file is overwritten. The default result files in the <code>targetDirectory</code> are always written,
     * too. If the configured <code>format</code> doesn't produce a file of its own (<code>none</code>,
     * <code>html</code>, or when there are no files to analyze), the XML result is written to this file, if the goal
     * writes one.
     *
     * @since 3.29.0
     */
    @Parameter(property = "cpd.outputFile")
    private File cpdOutputFile;

    private final CpdServiceExecutor serviceExecutor;

    @Inject
    public CpdViolationCheckMojo(CpdServiceExecutor serviceExecutor) {
        super(new ExcludeDuplicationsFromFile());
        this.serviceExecutor = serviceExecutor;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (skip) {
            getLog().info("Skipping CPD execution");
            return;
        }

        executeCheck("cpd.xml", "CPD", "duplication", 10);
    }

    @Override
    protected void doExecuteAnalysis(Map<File, PmdFileInfo> filesToProcess) throws MojoExecutionException {
        try {
            CpdRequest request = new CpdRequest();
            request.setMinimumTokens(minimumTokens);
            request.setLanguage(language);
            request.setIgnoreAnnotations(ignoreAnnotations);
            request.setIgnoreIdentifiers(ignoreIdentifiers);
            request.setIgnoreLiterals(ignoreLiterals);
            request.setSourceEncoding(getInputEncoding());
            request.addFiles(filesToProcess.keySet());
            request.setExcludeFromFailureFile(getExcludeFromFailureFile());
            request.setTargetDirectory(targetDirectory.getAbsolutePath());
            request.setOutputEncoding(getOutputEncoding());
            request.setFormat(format);
            request.setOutputFile(cpdOutputFile);
            // no site report: the XML result file is not copied into the report output directory
            request.setIncludeXmlInReports(false);
            request.setJdkToolchain(getJdkToolchain());

            serviceExecutor.execute(request);
        } catch (MavenReportException e) {
            throw new MojoExecutionException(e.getMessage(), e);
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected void printError(Duplication item, String severity) {
        int lines = item.getLines();

        StringBuilder buff = new StringBuilder(100);
        buff.append("CPD ").append(severity).append(": Found ");
        buff.append(lines).append(" lines of duplicated code at locations:");
        this.getLog().warn(buff.toString());

        for (CpdFile file : item.getFiles()) {
            buff.setLength(0);
            buff.append("    ");
            buff.append(file.getPath());
            buff.append(" line ").append(file.getLine());
            this.getLog().warn(buff.toString());
        }

        this.getLog().debug("CPD " + severity + ": Code Fragment ");
        this.getLog().debug(item.getCodefragment());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    protected List<Duplication> getErrorDetails(File cpdFile) throws XmlPullParserException, IOException {
        try (InputStream in = new FileInputStream(cpdFile)) {
            CpdXpp3Reader reader = new CpdXpp3Reader();
            CpdErrorDetail details = reader.read(in, false);
            return details.getDuplications();
        }
    }

    @Override
    protected int getPriority(Duplication errorDetail) {
        return 0;
    }

    @Override
    protected ViolationDetails<Duplication> newViolationDetailsInstance() {
        return new ViolationDetails<>();
    }

    @Override
    public boolean isFailOnViolation() {
        return failOnViolation;
    }

    @Override
    protected String getExcludeFromFailureFile() {
        return PmdRequestSupport.resolveExcludeFromFailureFile(cpdExcludeFromFailureFile, excludeFromFailureFile);
    }
}
