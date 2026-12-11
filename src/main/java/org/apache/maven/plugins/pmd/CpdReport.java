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
import java.io.UnsupportedEncodingException;
import java.util.Locale;
import java.util.Map;

import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.pmd.exec.CpdRequest;
import org.apache.maven.plugins.pmd.exec.CpdResult;
import org.apache.maven.plugins.pmd.exec.CpdServiceExecutor;
import org.apache.maven.reporting.MavenReportException;
import org.codehaus.plexus.i18n.I18N;

/**
 * Creates a report for PMD's Copy/Paste Detector (CPD) tool.
 * It can also generate a cpd results file in any of these formats: xml, csv or txt.
 * The XML result file {@code cpd.xml} is always created.
 * <p>
 * This goal is intended for site generation. To analyze the code during the build without creating
 * the HTML report, use the goal <code>pmd:cpd-check</code>.
 *
 * <p>See <a href="https://docs.pmd-code.org/latest/pmd_userdocs_cpd.html">Finding duplicated code</a>
 * for more details.
 *
 * @author Mike Perham
 * @version $Id$
 * @since 2.0
 */
@Mojo(name = "cpd", threadSafe = true)
public class CpdReport extends AbstractPmdReport {
    /**
     * The programming language to be analyzed by CPD. Valid values are currently <code>java</code>,
     * <code>javascript</code> or <code>jsp</code>.
     *
     * @since 3.5
     */
    @Parameter(defaultValue = "java")
    private String language;

    /**
     * The minimum number of tokens that need to be duplicated before it causes a violation.
     */
    @Parameter(property = "minimumTokens", defaultValue = "100")
    private int minimumTokens;

    /**
     * Skip the CPD report generation. Most useful on the command line via "-Dcpd.skip=true".
     *
     * @since 2.1
     */
    @Parameter(property = "cpd.skip", defaultValue = "false")
    private boolean skip;

    /**
     * If true, CPD ignores literal value differences when evaluating a duplicate block. This means that
     * <code>foo=42;</code> and <code>foo=43;</code> will be seen as equivalent. You may want to run PMD with this
     * option off to start with and then switch it on to see what it turns up.
     *
     * @since 2.5
     */
    @Parameter(property = "cpd.ignoreLiterals", defaultValue = "false")
    private boolean ignoreLiterals;

    /**
     * Similar to <code>ignoreLiterals</code> but for identifiers; i.e., variable names, methods names, and so forth.
     *
     * @since 2.5
     */
    @Parameter(property = "cpd.ignoreIdentifiers", defaultValue = "false")
    private boolean ignoreIdentifiers;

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
     * If true, CPD ignores annotations.
     *
     * @since 3.11.0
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

    /**
     * Internationalization component.
     */
    private final I18N i18n;

    private final CpdServiceExecutor serviceExecutor;

    /**
     * Contains the result of the last CPD execution.
     * It might be <code>null</code> which means, that CPD
     * has not been executed yet.
     */
    private CpdResult cpdResult;

    @Inject
    public CpdReport(I18N i18n, CpdServiceExecutor serviceExecutor) {
        this.i18n = i18n;
        this.serviceExecutor = serviceExecutor;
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
     * @param key the key to search for
     * @return the text appropriate for the locale
     */
    protected String getI18nString(Locale locale, String key) {
        return i18n.getString("cpd-report", locale, "report.cpd." + key);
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

            CpdReportRenderer renderer = new CpdReportRenderer(
                    getSink(), i18n, locale, filesToProcess, cpdResult.getDuplications(), isAggregator());
            renderer.render();
        } catch (IOException e) {
            throw new MavenReportException("Failed to determine files to process for CPD", e);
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
            executeCpd();
            if (skipEmptyReport) {
                result = cpdResult.hasDuplications();
            }
        }
        return result;
    }

    private void executeCpd() throws MavenReportException {
        if (cpdResult != null) {
            // CPD has already been run
            getLog().debug("CPD has already been run - skipping redundant execution.");
            return;
        }

        try {
            Map<File, PmdFileInfo> filesToProcess = getFilesToProcess();

            CpdRequest request = new CpdRequest();
            request.setMinimumTokens(minimumTokens);
            request.setLanguage(language);
            request.setIgnoreAnnotations(ignoreAnnotations);
            request.setIgnoreIdentifiers(ignoreIdentifiers);
            request.setIgnoreLiterals(ignoreLiterals);
            request.setSourceEncoding(getInputEncoding());
            request.addFiles(filesToProcess.keySet());
            request.setExcludeFromFailureFile(
                    PmdRequestSupport.resolveExcludeFromFailureFile(cpdExcludeFromFailureFile, excludeFromFailureFile));
            request.setTargetDirectory(targetDirectory.getAbsolutePath());
            request.setOutputEncoding(getOutputEncoding());
            request.setFormat(format);
            request.setOutputFile(cpdOutputFile);
            request.setIncludeXmlInReports(includeXmlInReports);
            request.setReportOutputDirectory(getReportOutputDirectory().getAbsolutePath());
            request.setJdkToolchain(getJdkToolchain());

            cpdResult = serviceExecutor.execute(request);
        } catch (UnsupportedEncodingException e) {
            throw new MavenReportException("Encoding '" + getInputEncoding() + "' is not supported.", e);
        } catch (IOException e) {
            throw new MavenReportException(e.getMessage(), e);
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    @Deprecated
    public String getOutputName() {
        return "cpd";
    }

    @Override
    public String getOutputPath() {
        return "cpd";
    }
}
