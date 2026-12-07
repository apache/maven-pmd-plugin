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
package sample.c;

public class ModuleC {
    public void swallow() {
        try {
            Integer.parseInt("x");
        } catch (NumberFormatException e) {
        }
    }

    // duplicated code in all modules, found by CPD
    public int duplicated(int[] values, String prefix) {
        int sum = 0;
        StringBuilder sb = new StringBuilder(prefix);
        for (int i = 0; i < values.length; i++) {
            if (values[i] % 2 == 0) {
                sum += values[i] * 3;
                sb.append("even").append(values[i]);
            } else if (values[i] % 3 == 0) {
                sum -= values[i] / 2;
                sb.append("odd").append(values[i]);
            } else {
                sum ^= values[i];
                sb.append("other").append(values[i]);
            }
        }
        while (sum > 1000) {
            sum = sum / 7 + sb.length();
            sb.setLength(sb.length() / 2);
        }
        return sum + sb.length() * 31 + prefix.hashCode();
    }
}
