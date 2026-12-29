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

import java.util.Collections;
import java.util.Locale;

import org.apache.maven.doxia.sink.Sink;
import org.apache.maven.plugin.logging.SystemStreamLog;
import org.apache.maven.plugins.pmd.model.ProcessingError;
import org.codehaus.plexus.i18n.I18N;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PmdReportRendererTest {

    @Test
    void processingErrorDetailIsRenderedAsText() {
        String detail = "IllegalStateException: List<String>\n\tat org.example.Sample.<init>(Sample.java:1)";
        ProcessingError error = new ProcessingError();
        error.setFilename("Sample.java");
        error.setMsg("IllegalStateException");
        error.setDetail(detail);

        I18N i18n = mock(I18N.class);
        when(i18n.getString(anyString(), any(Locale.class), anyString())).thenReturn("text");
        Sink sink = mock(Sink.class);
        PmdReportRenderer renderer = new PmdReportRenderer(
                new SystemStreamLog(),
                sink,
                i18n,
                Locale.ENGLISH,
                Collections.emptyMap(),
                Collections.emptyList(),
                false,
                false,
                false);
        renderer.setProcessingErrors(Collections.singletonList(error));
        renderer.render();

        verify(sink).text(detail);
        verify(sink, never()).rawText(anyString());
    }
}
