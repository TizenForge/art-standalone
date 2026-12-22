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

package com.android.i18n.timezone;

import android.icu.util.BasicTimeZone;
import android.icu.util.TimeZone;
import android.icu.util.TimeZoneRule;
import android.icu.util.TimeZoneTransition;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Makes {@link ZoneInfoData} from the zone rules in the ICU4J resources. */
final class IcuZoneInfo {
    /** 2038-01-19T03:14:08Z: the data that Android compiles has no later transition. */
    private static final long END_MILLIS = 0x80000000L * 1000;

    /** Identifiers that only ICU has. The zone database of Android does not contain them. */
    private static final Set<String> ICU_ONLY_IDS = new HashSet<>(Arrays.asList(
            "ACT", "AET", "AGT", "ART", "AST", "BET", "BST", "CAT", "CNT", "CST", "CTT", "EAT",
            "ECT", "IET", "IST", "JST", "MIT", "NET", "NST", "PLT", "PNT", "PRT", "PST", "SST",
            "VST", "Canada/East-Saskatchewan", "Etc/Unknown", "Factory", "US/Pacific-New"));

    private IcuZoneInfo() {}

    static String[] getAvailableIDs() {
        List<String> ids = new ArrayList<>();
        for (String id : TimeZone.getAvailableIDs()) {
            if (!ICU_ONLY_IDS.contains(id) && !id.startsWith("SystemV/")) {
                ids.add(id.intern());
            }
        }
        Collections.sort(ids);
        return ids.toArray(new String[0]);
    }

    static ZoneInfoData create(String id) {
        BasicTimeZone zone = (BasicTimeZone) TimeZone.getTimeZone(id, TimeZone.TIMEZONE_ICU);
        List<int[]> types = new ArrayList<>();
        List<Long> times = new ArrayList<>();
        List<Byte> indexes = new ArrayList<>();

        TimeZoneTransition transition = zone.getNextTransition(Long.MIN_VALUE, false);
        if (transition == null) {
            int[] offsets = new int[2];
            zone.getOffset(0, false, offsets);
            typeIndex(types, offsets[0], offsets[1]);
        } else {
            typeIndex(types, transition.getFrom());
        }
        while (transition != null && transition.getTime() < END_MILLIS) {
            times.add(transition.getTime() / 1000);
            indexes.add(typeIndex(types, transition.getTo()));
            transition = zone.getNextTransition(transition.getTime(), false);
        }

        long[] transitions = new long[times.size()];
        byte[] transitionTypes = new byte[times.size()];
        for (int i = 0; i < transitions.length; i++) {
            transitions[i] = times.get(i);
            transitionTypes[i] = indexes.get(i);
        }
        int[] gmtOffsets = new int[types.size()];
        byte[] isDsts = new byte[types.size()];
        for (int i = 0; i < gmtOffsets.length; i++) {
            gmtOffsets[i] = types.get(i)[0];
            isDsts[i] = (byte) types.get(i)[1];
        }
        return new ZoneInfoData(id, transitions, transitionTypes, gmtOffsets, isDsts);
    }

    private static byte typeIndex(List<int[]> types, TimeZoneRule rule) {
        return typeIndex(types, rule.getRawOffset(), rule.getDSTSavings());
    }

    private static byte typeIndex(List<int[]> types, int rawOffset, int dstSavings) {
        int[] type = {(rawOffset + dstSavings) / 1000, dstSavings != 0 ? 1 : 0};
        for (int i = 0; i < types.size(); i++) {
            if (Arrays.equals(types.get(i), type)) {
                return (byte) i;
            }
        }
        types.add(type);
        return (byte) (types.size() - 1);
    }
}
