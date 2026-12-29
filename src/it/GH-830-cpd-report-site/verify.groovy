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

// maven-site-plugin does not fail the build if rendering a report throws an error
File buildLog = new File( basedir, 'build.log' )
assert buildLog.exists()
assert !buildLog.text.contains( 'NoClassDefFoundError' )

File pmdHtml = new File( basedir, 'target/site/pmd.html' )
assert pmdHtml.exists()
assert pmdHtml.text.contains( 'UnusedPrivateField' )

// both locations and the source snippet of the duplication must be rendered
File cpdHtml = new File( basedir, 'target/site/cpd.html' )
assert cpdHtml.exists()
String cpd = cpdHtml.text
assert cpd.count( 'Sample.java' ) == 2
assert cpd =~ /<td[^>]*colspan="2"/
assert cpd.contains( 'tmp = tmp + str.substring(i, i + 1);' )
