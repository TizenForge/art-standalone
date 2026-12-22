/*
 * Copyright (C) 2012 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

#ifndef PORTABILITY_H_included
#define PORTABILITY_H_included

#include <byteswap.h>
#include <sys/sendfile.h>
#include <sys/statvfs.h>

#include <arpa/inet.h>
#include <netdb.h>
#include <stdio.h>
#if defined(__BIONIC__)
extern "C" int android_getaddrinfofornet(const char*, const char*, const struct addrinfo*, unsigned, unsigned, struct addrinfo**);
#else
// bionic reads the parts of an IPv4 address as decimal numbers and refuses the other formats of inet_aton.
static inline int android_getaddrinfofornet(const char* hostname, const char* servname,
    const struct addrinfo* hints, unsigned /*netid*/, unsigned /*mark*/, struct addrinfo** res) {
  char dotted[INET_ADDRSTRLEN];
  in_addr address;
  if (hostname != nullptr && inet_aton(hostname, &address) != 0) {
    unsigned part[4] = {0, 0, 0, 0};
    const char* p = hostname;
    for (int i = 0; i < 4; ++i) {
      const char* start = p;
      for (; *p >= '0' && *p <= '9' && part[i] <= 255; ++p) {
        part[i] = part[i] * 10 + (*p - '0');
      }
      if (p == start || part[i] > 255 || *p != (i < 3 ? '.' : '\0')) {
        return hints != nullptr && (hints->ai_flags & AI_NUMERICHOST) != 0 ? EAI_NONAME : EAI_NODATA;
      }
      ++p;
    }
    snprintf(dotted, sizeof(dotted), "%u.%u.%u.%u", part[0], part[1], part[2], part[3]);
    hostname = dotted;
  }
  return getaddrinfo(hostname, servname, hints, res);
}
#endif

#if defined(__GLIBC__) && !defined(__LP64__)

#include <unistd.h>

// 32 bit GLIBC hardcodes a "long int" as the return type for
// TEMP_FAILURE_RETRY so the return value here gets truncated for
// functions that return 64 bit types.
#undef TEMP_FAILURE_RETRY
#define TEMP_FAILURE_RETRY(exp) ({         \
    __typeof__(exp) _rc;                   \
    do {                                   \
        _rc = (exp);                       \
    } while (_rc == -1 && errno == EINTR); \
    _rc; })

#endif  // __GLIBC__ && !__LP64__

#endif  // PORTABILITY_H_included
