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

import org.apache.maven.plugins.annotations.Execute;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.plugins.pmd.exec.PmdServiceExecutor;

/**
 * Executes PMD in an <b>aggregator</b> project and fails the build if there were any PMD violations
 * in the source code. The XML result file {@code pmd.xml} is always created, no HTML report is created.
 * <p>
 * Note: This goal forks the lifecycle phase <code>test-compile</code>, so that all modules are compiled
 * before the analysis, which is needed for type resolution.
 *
 * @since 3.15.0
 */
@Mojo(
        name = "aggregate-pmd-check",
        defaultPhase = LifecyclePhase.VERIFY,
        aggregator = true,
        threadSafe = true,
        requiresDependencyResolution = ResolutionScope.TEST)
@Execute(phase = LifecyclePhase.TEST_COMPILE)
public class AggregatorPmdViolationCheckMojo extends PmdViolationCheckMojo {

    @Inject
    public AggregatorPmdViolationCheckMojo(PmdServiceExecutor serviceExecutor, PmdRequestSupport requestSupport) {
        super(serviceExecutor, requestSupport);
    }

    @Override
    protected boolean isAggregator() {
        return true;
    }
}
