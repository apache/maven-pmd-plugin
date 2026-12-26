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

import groovy.json.JsonSlurper

File targetDir = new File( basedir, 'target' )

// the XML result files are always created
assert new File( targetDir, 'pmd.xml' ).exists()
assert new File( targetDir, 'cpd.xml' ).exists()

File pmdSarif = new File( targetDir, 'pmd.sarif.json' )
assert pmdSarif.exists()
def pmd = new JsonSlurper().parse( pmdSarif, 'UTF-8' )
assert pmd.version == '2.1.0'
assert pmd.runs[0].tool.driver.name == 'PMD'
assert pmd.runs[0].results.any { it.ruleId == 'UnusedPrivateField' }

File cpdSarif = new File( targetDir, 'cpd.sarif.json' )
assert cpdSarif.exists()
def cpd = new JsonSlurper().parse( cpdSarif, 'UTF-8' )
assert cpd.version == '2.1.0'
assert cpd.runs[0].tool.driver.name == 'CPD'
assert cpd.runs[0].results.size() == 1
assert cpd.runs[0].results[0].locations[0].physicalLocation.artifactLocation.uri.endsWith( 'src/main/java/sample/Sample.java' )
assert cpd.runs[0].results[0].relatedLocations.size() == 1
