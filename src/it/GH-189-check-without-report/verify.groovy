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

File buildLog = new File( basedir, 'build.log' )
assert buildLog.exists()
String log = buildLog.getText( 'UTF-8' )

// the check goals don't fork the report goals anymore
assert !log.contains( '>>> maven-pmd-plugin' )
assert !( log =~ /:pmd \(default\) @/ )
assert !( log =~ /:cpd \(default\) @/ )
assert log.contains( ':check (default) @' )
assert log.contains( ':cpd-check (default) @' )

// PMD and CPD are executed only once each
assert 1 == log.count( 'PMD version: ' )

File targetDir = new File( basedir, 'target' )

// the XML result files are always created
File pmdXml = new File( targetDir, 'pmd.xml' )
assert pmdXml.exists()
assert pmdXml.getText( 'UTF-8' ).contains( 'rule="UnusedPrivateField"' )

File cpdXml = new File( targetDir, 'cpd.xml' )
assert cpdXml.exists()
assert cpdXml.getText( 'UTF-8' ).contains( '<duplication' )

assert log =~ /\[WARNING\] PMD .* has found \d+ violation/
assert log =~ /\[WARNING\] CPD .* has found 1 duplication/

// no HTML reports are created - only the report goals create them during site generation
assert !new File( targetDir, 'site' ).exists()
assert !new File( targetDir, 'reports' ).exists()
