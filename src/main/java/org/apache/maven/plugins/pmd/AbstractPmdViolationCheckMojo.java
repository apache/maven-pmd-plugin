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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.Parameter;
import org.codehaus.plexus.util.xml.pull.XmlPullParserException;

/**
 * Base class for mojos that check if there were any PMD violations.
 * <p>
 * The check mojos execute the analysis themselves (without forking a report goal) and
 * then evaluate the created XML result file. No HTML report is created.
 *
 * @author <a href="mailto:brett@apache.org">Brett Porter</a>
 * @version $Id$
 * @param <D> type of the check, e.g. {@link org.apache.maven.plugins.pmd.model.Violation}
 * or {@link org.apache.maven.plugins.pmd.model.Duplication}.
 */
public abstract class AbstractPmdViolationCheckMojo<D> extends AbstractPmdAnalysisMojo {
    /**
     * Whether to fail the build if the validation check fails.
     * The properties {@code failurePriority} and {@code maxAllowedViolations} control
     * under which conditions exactly the build should be failed.
     */
    @Parameter(property = "pmd.failOnViolation", defaultValue = "true", required = true)
    protected boolean failOnViolation;

    /**
     * Print details of all violations (warnings and failures) to the build output.
     * When enabled, this takes precedence over {@code printFailingErrors}.
     * For PMD, use {@code failurePriority} to configure which priority level counts as a failure.
     */
    @Parameter(property = "pmd.verbose", defaultValue = "false")
    private boolean verbose;

    /**
     * Print details of errors that cause build failure. This option is ignored when {@code verbose} is enabled.
     * For PMD, use {@code failurePriority} to configure which priority level counts as a failure.
     *
     * @since 3.0
     */
    @Parameter(property = "pmd.printFailingErrors", defaultValue = "false")
    private boolean printFailingErrors;

    /**
     * The maximum number of failures allowed before execution fails.
     * Used in conjunction with {@code failOnViolation=true} and utilizes {@code failurePriority}.
     * This value has no meaning if {@code failOnViolation=false}.
     * If the number of failures is greater than this number, the build will be failed.
     * If the number of failures is less than or equal to this value,
     * then the build will not be failed.
     *
     * @since 3.10.0
     */
    @Parameter(property = "pmd.maxAllowedViolations", defaultValue = "0")
    private int maxAllowedViolations;

    /** Helper to exclude violations from the result. */
    private final ExcludeFromFile<D> excludeFromFile;

    /**
     * Initialize this abstract check mojo by giving the correct ExcludeFromFile helper.
     *
     * @param excludeFromFile the needed helper, for the specific violation type
     */
    protected AbstractPmdViolationCheckMojo(ExcludeFromFile<D> excludeFromFile) {
        this.excludeFromFile = excludeFromFile;
    }

    /**
     * Executes the analysis and checks the created XML result file afterwards.
     *
     * @param filename the name of the XML result file
     * @param analyzerName the name of the analyzer used in messages, e.g. "PMD" or "CPD"
     * @param failureName the name of a failure used in messages, e.g. "violation" or "duplication"
     * @param failurePriority the priority level, at which violations are considered as failures
     * @throws MojoFailureException if the check failed
     * @throws MojoExecutionException if the analysis or the check could not be executed
     */
    protected void executeCheck(
            final String filename, final String analyzerName, final String failureName, final int failurePriority)
            throws MojoFailureException, MojoExecutionException {
        if (!canExecuteAnalysis()) {
            return;
        }

        // Always creates the XML result file, even if the check fails afterwards.
        executeAnalysis();

        excludeFromFile.loadExcludeFromFailuresData(getExcludeFromFailureFile());
        final File outputFile = new File(targetDirectory, filename);

        if (outputFile.exists()) {
            try {
                final ViolationDetails<D> violations = getViolations(outputFile, failurePriority);

                final List<D> failures = violations.getFailureDetails();
                final List<D> warnings = violations.getWarningDetails();

                if (verbose) {
                    printErrors(failures, warnings);
                } else if (printFailingErrors) {
                    printErrors(failures, Collections.emptyList());
                }

                final int failureCount = failures.size();
                final int warningCount = warnings.size();

                final String message = getMessage(failureCount, warningCount, analyzerName, failureName, outputFile);

                if (failureCount > getMaxAllowedViolations() && isFailOnViolation()) {
                    throw new MojoFailureException(message);
                }

                if (!message.isEmpty()) {
                    this.getLog().warn(message);
                }

                if (failureCount > 0 && isFailOnViolation() && failureCount <= getMaxAllowedViolations()) {
                    this.getLog()
                            .info("The build has not failed because " + getMaxAllowedViolations()
                                    + " violations are allowed (maxAllowedViolations).");
                }
            } catch (final IOException | XmlPullParserException e) {
                throw new MojoExecutionException(
                        "Unable to read " + analyzerName + " results XML: " + outputFile.getAbsolutePath(), e);
            }
        } else {
            throw new MojoFailureException("Unable to perform check, " + "unable to find " + outputFile);
        }
    }

    /**
     * Method for collecting the violations found by the PMD tool.
     *
     * @return an int that specifies the number of violations found
     */
    private ViolationDetails<D> getViolations(final File analysisFile, final int failurePriority)
            throws XmlPullParserException, IOException {
        final List<D> failures = new ArrayList<>();
        final List<D> warnings = new ArrayList<>();

        final List<D> violations = getErrorDetails(analysisFile);

        for (final D violation : violations) {
            final int priority = getPriority(violation);
            if (priority <= failurePriority && !excludeFromFile.isExcludedFromFailure(violation)) {
                failures.add(violation);
            } else {
                warnings.add(violation);
            }
        }

        final ViolationDetails<D> details = newViolationDetailsInstance();
        details.setFailureDetails(failures);
        details.setWarningDetails(warnings);
        return details;
    }

    /**
     * @return the exclude file to use, the goal specific one if set, otherwise the shared <code>excludeFromFailureFile</code>
     */
    protected abstract String getExcludeFromFailureFile();

    protected abstract int getPriority(D errorDetail);

    protected abstract ViolationDetails<D> newViolationDetailsInstance();

    /**
     * Prints the warnings and failures.
     *
     * @param failures list of failures
     * @param warnings list of warnings
     */
    protected void printErrors(final List<D> failures, final List<D> warnings) {
        for (final D warning : warnings) {
            printError(warning, "Warning");
        }

        for (final D failure : failures) {
            printError(failure, "Failure");
        }
    }

    /**
     * Gets the output message.
     */
    private String getMessage(
            final int failureCount,
            final int warningCount,
            final String analyzerName,
            final String failureName,
            final File outputFile) {
        final StringBuilder message = new StringBuilder(256);
        if (failureCount > 0 || warningCount > 0) {
            if (failureCount > 0) {
                message.append(analyzerName)
                        .append(" ")
                        .append(AbstractPmdReport.getPmdVersion())
                        .append(" has found ")
                        .append(failureCount)
                        .append(" ")
                        .append(failureName)
                        .append(failureCount > 1 ? "s" : "");
            }

            if (warningCount > 0) {
                if (failureCount > 0) {
                    message.append(" and issued ");
                } else {
                    message.append(analyzerName)
                            .append(" ")
                            .append(AbstractPmdReport.getPmdVersion())
                            .append(" has issued ");
                }
                message.append(warningCount).append(" warning").append(warningCount > 1 ? "s" : "");
            }

            message.append(". For more details see: ").append(outputFile.getAbsolutePath());
        }
        return message.toString();
    }

    /**
     * Formats the failure details and prints them as an INFO message.
     *
     * @param item either a {@link org.apache.maven.plugins.pmd.model.Violation} from PMD
     * or a {@link org.apache.maven.plugins.pmd.model.Duplication} from CPD
     * @param severity the found issue is prefixed with the given severity, usually "Warning" or "Failure"
     */
    protected abstract void printError(D item, String severity);

    /**
     * Gets the attributes and text for the violation tag and puts them in a HashMap.
     *
     * @param analysisFile the xml output from PMD or CPD
     * @return all PMD {@link org.apache.maven.plugins.pmd.model.Violation}s
     * or CPD {@link org.apache.maven.plugins.pmd.model.Duplication}s
     * @throws IOException if the analysis file could be read
     * @throws XmlPullParserException if the analysis file contains invalid XML
     */
    protected abstract List<D> getErrorDetails(File analysisFile) throws XmlPullParserException, IOException;

    public boolean isFailOnViolation() {
        return failOnViolation;
    }

    public Integer getMaxAllowedViolations() {
        return maxAllowedViolations;
    }
}
