/*
 * Copyright (C) 2026 The Android Open Source Project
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

#include <sys/auxv.h>

#include <cstdint>

#include "base/macros.h"

// These functions replace software routines of libgcc in this library. A toolchain for plain ARMv7-A
// cannot use the division instructions, but most CPUs have them.

#define EABI_FUNCTION extern "C" __attribute__((visibility("hidden")))
#define EABI_SOFT_ARGUMENTS __attribute__((pcs("aapcs")))

namespace art {

static bool HasDivide() {
  constexpr unsigned long kIdivArmAndThumb = (1 << 17) | (1 << 18);  // NOLINT(runtime/int)
  return (getauxval(AT_HWCAP) & kIdivArmAndThumb) == kIdivArmAndThumb;
}

// Code that runs before this initializer uses the fallback.
EABI_FUNCTION uint32_t art_arm_has_divide;
uint32_t art_arm_has_divide = HasDivide() ? 1 : 0;

static ALWAYS_INLINE uint32_t Divide32(uint32_t n, uint32_t d) {
  if (LIKELY(art_arm_has_divide != 0)) {
    uint32_t q;
    __asm__(".arch_extension idiv\n\tudiv %0, %1, %2" : "=r"(q) : "r"(n), "r"(d));
    return q;
  }
  // The result is exact, because a double has more than 32 bits of additional precision for these operands.
  return static_cast<uint32_t>(static_cast<double>(n) / static_cast<double>(d));
}

static ALWAYS_INLINE uint32_t Magnitude(int32_t value) {
  return value < 0 ? -static_cast<uint32_t>(value) : static_cast<uint32_t>(value);
}

static ALWAYS_INLINE uint64_t Magnitude(int64_t value) {
  return value < 0 ? -static_cast<uint64_t>(value) : static_cast<uint64_t>(value);
}

static ALWAYS_INLINE uint64_t Shift32(uint32_t high, uint32_t low) {
  return (static_cast<uint64_t>(high) << 32) | low;
}

// Divides high:low by a normalized divisor. The quotient has 32 bits, because high is less than d.
static ALWAYS_INLINE uint32_t DivideNormalized(uint32_t high, uint32_t low, uint32_t d, uint32_t* rem) {
  const uint32_t d1 = d >> 16;
  const uint32_t d0 = d & 0xffff;
  uint32_t q = 0;
  for (int shift = 16; shift >= 0; shift -= 16) {
    uint32_t digit = Divide32(high, d1);
    uint32_t r = high - digit * d1;
    const uint32_t next = (low >> shift) & 0xffff;
    // The estimate is at most two too large.
    while (digit > 0xffff || digit * d0 > ((r << 16) | next)) {
      --digit;
      r += d1;
      if (r > 0xffff) {
        break;
      }
    }
    high = ((high << 16) | next) - digit * d;
    q = (q << 16) | digit;
  }
  *rem = high;
  return q;
}

EABI_FUNCTION uint64_t artDivideUnsignedLong(uint64_t n, uint64_t d, uint64_t* rem) {
  const uint32_t n1 = static_cast<uint32_t>(n >> 32);
  const uint32_t n0 = static_cast<uint32_t>(n);
  const uint32_t d1 = static_cast<uint32_t>(d >> 32);
  const uint32_t d0 = static_cast<uint32_t>(d);
  if (d1 == 0) {
    if (n1 == 0) {
      const uint32_t q = Divide32(n0, d0);
      *rem = n0 - q * d0;
      return q;
    }
    if (UNLIKELY(d0 == 0)) {
      *rem = n;
      return 0;
    }
    const uint32_t q1 = n1 < d0 ? 0 : Divide32(n1, d0);
    const uint32_t high = n1 - q1 * d0;
    uint32_t r;
    uint32_t q0;
    if (d0 <= 0xffff) {
      const uint32_t middle = (high << 16) | (n0 >> 16);
      const uint32_t digit1 = Divide32(middle, d0);
      const uint32_t last = ((middle - digit1 * d0) << 16) | (n0 & 0xffff);
      const uint32_t digit0 = Divide32(last, d0);
      r = last - digit0 * d0;
      q0 = (digit1 << 16) | digit0;
    } else {
      const int shift = __builtin_clz(d0);
      const uint64_t scaled = Shift32(high, n0) << shift;
      q0 = DivideNormalized(
          static_cast<uint32_t>(scaled >> 32), static_cast<uint32_t>(scaled), d0 << shift, &r);
      r >>= shift;
    }
    *rem = r;
    return Shift32(q1, q0);
  }
  if (n < d) {
    *rem = n;
    return 0;
  }
  // The estimate uses the top 32 bits of the divisor, and it is at most one too large.
  const int shift = __builtin_clz(d1);
  const uint32_t top = static_cast<uint32_t>((d << shift) >> 32);
  const uint64_t half = n >> 1;
  uint32_t unused;
  uint32_t q = DivideNormalized(static_cast<uint32_t>(half >> 32), static_cast<uint32_t>(half), top, &unused);
  q >>= 31 - shift;
  if (q != 0) {
    --q;
  }
  uint64_t r = n - q * d;
  if (r >= d) {
    r -= d;
    ++q;
  }
  *rem = r;
  return q;
}

EABI_FUNCTION int64_t artDivideLong(int64_t n, int64_t d, int64_t* rem) {
  uint64_t r;
  const uint64_t q = artDivideUnsignedLong(Magnitude(n), Magnitude(d), &r);
  *rem = static_cast<int64_t>(n < 0 ? -r : r);
  return static_cast<int64_t>((n ^ d) < 0 ? -q : q);
}

EABI_FUNCTION uint32_t __aeabi_uidiv(uint32_t n, uint32_t d) {
  return Divide32(n, d);
}

// The quotient is in r0 and the remainder is in r1.
EABI_FUNCTION uint64_t __aeabi_uidivmod(uint32_t n, uint32_t d) {
  const uint32_t q = Divide32(n, d);
  return Shift32(n - q * d, q);
}

EABI_FUNCTION int32_t __aeabi_idiv(int32_t n, int32_t d) {
  if (LIKELY(art_arm_has_divide != 0)) {
    int32_t q;
    __asm__(".arch_extension idiv\n\tsdiv %0, %1, %2" : "=r"(q) : "r"(n), "r"(d));
    return q;
  }
  const uint32_t q = Divide32(Magnitude(n), Magnitude(d));
  return static_cast<int32_t>((n ^ d) < 0 ? -q : q);
}

EABI_FUNCTION uint64_t __aeabi_idivmod(int32_t n, int32_t d) {
  const uint32_t q = static_cast<uint32_t>(__aeabi_idiv(n, d));
  return Shift32(static_cast<uint32_t>(n) - q * static_cast<uint32_t>(d), q);
}

// The FPU has no conversion to 64 bits. Each step here is exact for all values in the range of the result.
static ALWAYS_INLINE uint64_t MagnitudeToLong(double value) {
  const uint32_t high = static_cast<uint32_t>(value * 0x1p-32);
  const uint32_t low = static_cast<uint32_t>(value - high * 0x1p32);
  return Shift32(high, low);
}

EABI_FUNCTION EABI_SOFT_ARGUMENTS int64_t __aeabi_d2lz(double value) {
  const uint64_t magnitude = MagnitudeToLong(__builtin_fabs(value));
  return static_cast<int64_t>(value < 0 ? -magnitude : magnitude);
}

EABI_FUNCTION EABI_SOFT_ARGUMENTS int64_t __aeabi_f2lz(float value) {
  const uint64_t magnitude = MagnitudeToLong(__builtin_fabs(static_cast<double>(value)));
  return static_cast<int64_t>(value < 0 ? -magnitude : magnitude);
}

}  // namespace art
