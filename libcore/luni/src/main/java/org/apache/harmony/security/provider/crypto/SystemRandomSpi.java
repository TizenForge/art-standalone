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

import android.system.ErrnoException;
import android.system.OsConstants;
import java.io.FileDescriptor;
import java.io.IOException;
import java.io.Serializable;
import java.security.SecureRandomSpi;
import libcore.io.Libcore;

/**
 * Reads all random data from the kernel. A seed only adds to the state of the kernel, so it never
 * makes the data predictable.
 */
public final class SystemRandomSpi extends SecureRandomSpi implements Serializable {

    private static final long serialVersionUID = 1L;

    // rawOs does not report this access to StrictMode.
    private static final FileDescriptor URANDOM = open();

    private static FileDescriptor open() {
        try {
            return Libcore.rawOs.open("/dev/urandom",
                    OsConstants.O_RDONLY | OsConstants.O_CLOEXEC, 0);
        } catch (ErrnoException e) {
            throw new SecurityException("Cannot open /dev/urandom", e);
        }
    }

    @Override
    protected void engineSetSeed(byte[] seed) {
        // The data is also random without the seed, so a failure has no effect.
        try {
            FileDescriptor fd = Libcore.rawOs.open("/dev/urandom",
                    OsConstants.O_WRONLY | OsConstants.O_CLOEXEC, 0);
            try {
                Libcore.rawOs.write(fd, seed, 0, seed.length);
            } finally {
                Libcore.rawOs.close(fd);
            }
        } catch (ErrnoException | IOException ignored) {
        }
    }

    @Override
    protected void engineNextBytes(byte[] bytes) {
        try {
            for (int offset = 0; offset < bytes.length; ) {
                int count = Libcore.rawOs.read(URANDOM, bytes, offset, bytes.length - offset);
                if (count <= 0) {
                    throw new SecurityException("No data from /dev/urandom");
                }
                offset += count;
            }
        } catch (ErrnoException | IOException e) {
            throw new SecurityException("Cannot read /dev/urandom", e);
        }
    }

    @Override
    protected byte[] engineGenerateSeed(int size) {
        byte[] seed = new byte[size];
        engineNextBytes(seed);
        return seed;
    }
}
