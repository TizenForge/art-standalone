/*
 * Copyright (C) 2014 The Android Open Source Project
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

#include "asm_support_arm.S"

.section .text
.arch_extension idiv
.hidden art_arm_has_divide

// The run-time ABI returns the quotient in r0 and r1, and the remainder in r2 and r3.

ENTRY __aeabi_uldivmod
    orrs  ip, r1, r3
    bne   1f
    ldr   ip, 3f
2:
    add   ip, pc
    ldr   ip, [ip]
    cmp   ip, #0
    beq   1f
    udiv  ip, r0, r2
    mls   r2, r2, ip, r0
    mov   r0, ip
    bx    lr                            @ r1 and r3 are 0
1:
    push  {r4, lr}
    .cfi_adjust_cfa_offset 8
    .cfi_rel_offset r4, 0
    .cfi_rel_offset lr, 4
    sub   sp, #16
    .cfi_adjust_cfa_offset 16
    add   ip, sp, #8
    str   ip, [sp]
    bl    artDivideUnsignedLong
    ldrd  r2, r3, [sp, #8]
    add   sp, #16
    .cfi_adjust_cfa_offset -16
    pop   {r4, pc}
    .balign 4
3:
    .word art_arm_has_divide - (2b + 4)
END __aeabi_uldivmod

ENTRY __aeabi_ldivmod
    orrs  ip, r1, r3
    bne   1f
    ldr   ip, 3f
2:
    add   ip, pc
    ldr   ip, [ip]
    cmp   ip, #0
    beq   1f
    udiv  ip, r0, r2
    mls   r2, r2, ip, r0
    mov   r0, ip
    bx    lr                            @ r1 and r3 are 0
1:
    push  {r4, lr}
    .cfi_adjust_cfa_offset 8
    .cfi_rel_offset r4, 0
    .cfi_rel_offset lr, 4
    sub   sp, #16
    .cfi_adjust_cfa_offset 16
    add   ip, sp, #8
    str   ip, [sp]
    bl    artDivideLong
    ldrd  r2, r3, [sp, #8]
    add   sp, #16
    .cfi_adjust_cfa_offset -16
    pop   {r4, pc}
    .balign 4
3:
    .word art_arm_has_divide - (2b + 4)
END __aeabi_ldivmod
