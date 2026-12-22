/*
 *  Licensed to the Apache Software Foundation (ASF) under one or more
 *  contributor license agreements.  See the NOTICE file distributed with
 *  this work for additional information regarding copyright ownership.
 *  The ASF licenses this file to You under the Apache License, Version 2.0
 *  (the "License"); you may not use this file except in compliance with
 *  the License.  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */

package org.apache.harmony.security.provider.crypto;

import java.security.Provider;

/**
 * Provider of the default random generator. It has the place of AndroidOpenSSL on Android, which
 * also gives the name "SHA1PRNG" to the random generator of the system.
 */
public final class SystemRandomProvider extends Provider {

    private static final long serialVersionUID = 1L;

    public SystemRandomProvider() {
        super("SystemRandom", 1.0, "Random generator of the kernel");
        put("SecureRandom.SHA1PRNG", SystemRandomSpi.class.getName());
        put("SecureRandom.SHA1PRNG ImplementedIn", "Software");
    }
}
