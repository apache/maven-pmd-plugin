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

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Provider;
import javax.inject.Singleton;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Collections;

import org.apache.maven.execution.MavenSession;
import org.apache.maven.reporting.MavenReportException;
import org.apache.maven.toolchain.ToolchainManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service for executing CPD.
 */
@Named
@Singleton
public class CpdServiceExecutor extends ServiceExecutor {
    private static final Logger LOG = LoggerFactory.getLogger(CpdServiceExecutor.class);

    @Inject
    public CpdServiceExecutor(ToolchainManager toolchainManager, Provider<MavenSession> sessionProvider) {
        super(toolchainManager, sessionProvider);
    }

    public CpdResult execute(CpdRequest request) throws MavenReportException {
        if (request.getFiles().isEmpty()) {
            LOG.info("No files found to process. Skipping CPD execution.");
            return createEmptyCpdResult(request);
        }

        ClassLoader origLoader = Thread.currentThread().getContextClassLoader();
        try {
            Thread.currentThread().setContextClassLoader(CpdExecutor.class.getClassLoader());
            CpdExecutor executor = new CpdExecutor(request);

            String javaExecutable = getJavaExecutable(request.getJdkToolchain());
            if (javaExecutable != null) {
                return executor.fork(javaExecutable);
            }

            return executor.run();
        } finally {
            Thread.currentThread().setContextClassLoader(origLoader);
        }
    }

    private CpdResult createEmptyCpdResult(CpdRequest request) throws MavenReportException {
        try {
            Path cpdXml = Paths.get(request.getTargetDirectory(), "cpd.xml");
            Files.createDirectories(cpdXml.getParent());
            Files.write(
                    cpdXml,
                    Collections.singletonList("<pmd-cpd></pmd-cpd>"),
                    Charset.forName(request.getOutputEncoding()));
            if (request.isIncludeXmlInReports()) {
                Path reportCpdXml = Paths.get(request.getReportOutputDirectory(), "cpd.xml");
                Files.createDirectories(reportCpdXml.getParent());
                Files.copy(cpdXml, reportCpdXml, StandardCopyOption.REPLACE_EXISTING);
            }
            return new CpdResult(cpdXml.toFile(), request.getOutputEncoding());
        } catch (IOException e) {
            throw new MavenReportException("Couldn't create empty cpd.xml file", e);
        }
    }
}
