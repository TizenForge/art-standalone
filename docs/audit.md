# Audit of ART for ATL on Tizen TVs

This log records the checks of December 2026 for ATL on a Samsung TV with Tizen 7. The commit IDs of this repository belong to the private history before version 0.1.0. The TV has a Cortex-A72 with 4 cores, 1.8 GB of memory and glibc 2.30. "Open TV experiments" lists the runs that a TV must still do.

Only the section "TV results" comes from a TV. The x86 times come from a desktop computer with 20 threads, and other work also used it during some measurements. The ARM times come from `qemu-arm`. They show the order of two builds, but not the time on the TV.

## Changes

| Commit | Subject | Result |
|---|---|---|
| `78b6a654` | Heap limits | With 30 MB live and 40 MB/s, the number of GCs goes from 169 to 32. The GC time goes from 560 to 126 ms in 10 s. The heap grows by about 10 MB. |
| `285752ba` | ARM features for JIT code | An int division goes from 158 to 5.5 ns in qemu, and a volatile long access from 25 to 18 ns. |
| `8bedead8` | Thread priorities | The JIT thread has nice 9 and the daemons have nice 4, as on Android. `61cf5f6e` corrects the reference queue daemon. |
| `45f7ec1e` | RosAlloc sweep | The GC time goes from about 630 to 590 ms for 1 GB of small objects. |
| `a2d6ef20` | `StrictMath` on 64-bit hosts | 20480 results now agree with JDK 17. Thousands were wrong before. The TV build did not have this defect. |
| `e15dc4e7` | FPU in the ARM build | The software float calls go from 340 to 0 in `libart` and from 905 to 0 in `libopenjdk`. This also corrects 11 of the 20480 `StrictMath` results. |
| `dc4801bc` | Native memory count | Blocks that `malloc` maps now count for the native GC trigger. The test counts 14.1 MB and not 11.6 MB. |
| `881eb3d3` | List of charsets | `Charset.availableCharsets()` threw an exception with newer ICU versions. |
| `77965c3f` | ARM division instruction | An int division in AOT code without the `div` feature goes from 82 to 21 ns in qemu. A long division with 32-bit values goes from 144 to 20 ns. The interpreter also gains. CPUs without the instruction use the FPU. |
| `dab93b51` | ARM conversions to long | A conversion from double goes from 350 to 130 ns in qemu, and from float from 374 to 125 ns. |
| `11f9b619` | Lock for the boot image | Parallel first starts with an empty cache lost the boot image, and some crashed. One process now generates it and the others wait. ATL uses `-Xnoimage-dex2oat`, so this defect does not affect the TV. |
| `1d4a6222` | Dex files from memory | `InMemoryDexClassLoader` threw an `UnsatisfiedLinkError`, because the Java code called the native methods of an older ART. |
| `f2aa7d42` | `SecureRandom` | Two generators with the same `setSeed()` value gave the same data. Since `ead202fa`, Conscrypt supplies the default `SecureRandom`, and the provider of this commit is no longer registered. Large requests go from 13 to 358 MB/s in qemu. |
| `35cd8ae0` | Empty list of dex files | `InMemoryDexClassLoader` stopped the process when the list of buffers was empty. |
| `39c567fc` | Members of Android 12 | The core packages had 44 fewer classes and members than `android.jar` of level 31, which ATL reports. `Os.sendfile` also accepts an offset above 2 GB on ARM. |
| `61cf5f6e` | Priority of the reference queue daemon | This daemon frees the native memory of unreachable objects and now keeps nice 0. With four threads that use regular expressions, the mean peak goes from 825 to 656 MB on x86. |
| `3dd50228` | Regular expressions in `String` | `replaceAll`, `replaceFirst`, `split` and `matches` now free their native memory at once. The CPU time falls by about 28%. The resident memory after a load goes from about 65 to 44 MB. |
| `4b11dcee` | Messages in `Os` | `Os.sendmsg` and `Os.recvmsg` of Android 12 now exist, with `StructMsghdr` and `StructCmsghdr`. |
| `dd22369e` | Debug data of the JIT | The ARM build read unaligned ELF data and stopped with `SIGBUS` in the JIT thread. A class with many compiled methods stopped 35 of 38 runs in qemu. |
| `ead202fa` | Conscrypt for TLS | The provider list is the list of Android 12. The TLS fixes of `426d7286`, `51d2c214` and `32816a3b` were in wolfssljni, so they no longer apply. |
| `7077838a` | AES-CBC in BouncyCastle | Runs of four blocks or more use the BoringSSL in `libjavacrypto`. With the first version, which used wolfSSL, calls with 8 KB went from 8 to 231 MB/s in qemu. Smaller calls do not change. |
| `610b2123` | No debug data for JIT code | The JIT made an ELF file for each class and each compiled method, and never collected its code. A load of 7787 classes goes from 1480 to 833 ms in qemu and uses 5 MB less. |
| `eb1d75da` | wolfSSL removed | Only the AES-CBC code of BouncyCastle used wolfSSL, and `libjavacrypto` already has BoringSSL. The boot class path loses `wolfssljni-hostdex.jar`. Decryption of AES-128-CBC with 8 KB calls goes from 219 to 244 MB/s on ARM in qemu. |
| `0bfcc945` | Rate of `mallinfo` calls | ART now limits these calls to about 5% of the time. With four threads that make `Pattern` objects, a test on x86 goes from about 8 to 0.55 s. The longest call goes from at least 24 to 4 ms. |
| `1590f193` | UTF-8 conversions | The minimum time to decode 1 KB goes from 13.5 to 4.3 us in qemu. To encode 50 characters, it goes from 4.1 to 1.5 us. The old encoder also lost a character after a lone lead surrogate. |
| `91ab7f05` | Missing cache folder | ART with `dex2oat` stopped with `SIGSEGV` when the folder in `XDG_CACHE_HOME` did not exist. It now creates the folder, or starts without compiled files. ATL uses `-Xnodex2oat`, so this defect probably does not affect the TV. |
| `80f9bb9f` | Patterns of `String.matches`, `replaceAll` and `split` | The methods keep up to 64 compiled patterns of at most 256 characters. On the TV, SmartTube compiled these patterns again for each call, which was most of a 150 ms pause in each return to a video. The TV result is in [Performance](https://github.com/TizenForge/android-translation-layer/blob/tizen/docs/performance.md) of ATL. |

## Checks without a change

- `Thread::Current()` uses `pthread_getspecific`. A complete run calls it only 16000 to 33000 times, so a faster method gives no useful gain.
- Two GC threads (`-XX:ParallelGCThreads=2`) give no gain in the benchmark.
- The free list space for large objects is faster at 16 KB (7.0 and not 9.7 to 10.7 us) and at 64 KB (26.7 and not 29.5 us), and equal at 1 MB. It also reserves a contiguous address range, which is scarce in a 32-bit process. The map space stays the default.
- `malloc_trim` after Home changed the RSS by 0 and 4 KiB in an earlier TV run of ATL. ART does not call it.
- A limit on the `malloc` arenas (`MALLOC_ARENA_MAX`) saves no memory. With 12 and 24 threads in qemu, limits of 8, 4, 2 and 1 give the same peak RSS within the variation. The RSS after the threads end is usually higher with fewer arenas, and one arena is 3 to 10% slower.
- The other paths that only Android builds use affect logs and aborts. `membarrier` operates with glibc.
- `libart` still uses library functions to convert a long to a float or a double, and a double to an unsigned long. These calls occur only in logs or a few times for each frame.
- The mark loop of the collector already prefetches objects, and the GC verification flags are off.
- Two ICU converters have the alias `KSC_5601`. As on Android, `Charset.forName` then gives the charset that the process used first.
- `android.icu` has 35 classes and 173 members fewer than level 31. They come from versions newer than ICU 58.2, for example `android.icu.number`. Only an upgrade of ICU adds them.
- Of 935 native methods, 16 have no implementation. AOSP does not use them either, and the public methods with similar names operate correctly.
- A probe of 52 API features passes on x86, except ChaCha20 in `Cipher` and `AndroidCAStore`. BouncyCastle 1.77 has no such cipher name here. On ARM, `qemu-user` also rejects the multicast join.
- AES-GCM, AES-CTR and the digests of BouncyCastle are still Java code. SHA-256 gives 52 MB/s in qemu. TLS does not use this code, because Conscrypt is native.
- An idle process has about 1 MB of anonymous native memory and 0.8 MB of Java heap. The other private pages belong to the files in the cache folder.
- Code that makes many `Pattern` objects in several threads still allocates faster than one daemon frees. On x86, four threads without a pause reach a peak of 1.1 GB, and 1.36 GB before the `mallinfo` change. The same test on ARM in qemu stays at 110 MB. Such code must keep its `Pattern` objects.
- ART deletes image files that it cannot load. ATL installs the image and the odex files next to the jars, so this does not remove them.
- A comparison of 32 common operations with JDK 17 on x86 led to the UTF-8 change. `Collator.getInstance`, `NumberFormat.getInstance` and `SimpleDateFormat` scale badly with four threads. `Collator.getInstance` uses a normal read lock of ICU. The calls take microseconds, so a change gives no useful gain.
- In the same comparison, `Double.parseDouble` takes 207 ns and the JDK 52 ns. Exceptions take 1.7 and 0.56 us. Nothing shows that these operations limit an app.

## GC tuning

The changes with a measured gain are the heap limits of `78b6a654`, the RosAlloc sweep, the thread priorities and the native memory count.

ART calls `mallinfo` for each 128 native allocations, and glibc then walks all free chunks under the lock of each arena. One call takes 1.3 us with 200 free chunks, 26 us with 4000 and 457 us with 40000. Since `0bfcc945`, ART waits 20 times the duration of the last call, but at most 100 ms, and uses the last value until then. The registered bytes stay exact. With 20000 live `Pattern` objects, a native allocation takes about 5% less time on ARM and 40% less on x86. The peak memory does not grow.

Above 1 GB of native memory, ART makes the allocating thread wait for the GC. Limits of 256, 128 and 64 MB change neither the peak nor the delays. The GC is not the limit in this case, because the daemon frees the memory after the GC. The limit stays at the AOSP value.

## JIT and AOT

This fork includes symbols in the output of `dex2oat` by default (`e2219f85`), and the JIT used the same default. `610b2123` turns the data off only for the JIT. The option `-Xcompiler-option --generate-debug-info` turns it on again. `perf` and `gdb` need it to show names of JIT code.

A test that compiles many methods takes the same time with both settings and uses 2 MB less without the data. The gain in time thus comes from the load of classes. The JIT can now also collect its code, as on Android.

The differences between this fork and AOSP in `art/runtime`, the ARM and common parts of `art/compiler`, `art/dex2oat` and `art/libelffile` contain no second default with an effect that is not intended.

Compiled code contains explicit null checks and stack checks. They cost code size and time, but the TV needs them, because its kernel ignores the `SIGSEGV` handler of ART (`c5ecbeba`).

ATL compiles its odex files before the installation and starts ART with `-Xnodex2oat`. The JIT thus compiles only the code that the odex files do not contain. Experiment 2 of "Open TV experiments" tests the CPU features for these files.

## TV results

These results come from SmartTube on an S90C with two ATL builds of 19 December 2026. The second build contains `e5fed0fb`. `tests/tv/gc.sh` makes the runs.

### JIT features

The kernel reports `AT_HWCAP` 0x3fb0d6 for the Cortex-A72, with `sdiv` and `udiv` in both instruction sets, LPAE, VFPv4 and NEON. With `-verbose:jit`, ART prints the features `div,atomic_ldrd_strd,armv8a`, which agree with the CPU. A copy of the JIT code cache with 265 compiled methods contains inline `sdiv` instructions and no `ldrexd` or `strexd`. It contains no clear example of a volatile 64-bit access, so it does not prove the use of `ldrd` for such an access.

The table compares the features of `285752ba` with `-Xcompiler-option --instruction-set-features=-div,-atomic_ldrd_strd,-armv8a`. An instrumentation class ran `JitBenchmark` in an ATL app on the S90C, on build `05fddb78cacc4192`. Each setting has two runs in alternate order with the same `libart.so`, and all checksums are equal.

| Time per pass in ns | With the features | Without them |
|---|---|---|
| `divide` | 11.1, 11.3 | 17.4, 16.2 |
| `volatileLong` | 18.7, 19.3 | 20.7, 21.1 |
| `atomicLong` | 152.8, 149.0 | 152.4, 154.6 |
| `rounding` | 56.5, 58.3 | 386.3, 384.0 |

Rounding is 6.7 times as fast, and int division takes about a third less time. The gain for volatile long fields is about 9%, and `atomicLong` shows no clear gain. These are times of small loops. The effect on SmartTube is not measured, and it is probably small, because the odex files contain most of its code. ATL compiles these files without the features, so experiment 2 of "Open TV experiments" can show a gain there.

With the normal threshold, the JIT uses 0.6 to 0.9 s of CPU time in a browse run of 90 s and 0.06 s in a playback run of 50 s.

### Thread priorities

The JIT thread has nice 9. `HeapTaskDaemon`, `FinalizerDaemon` and `FinalizerWatchdogDaemon` have nice 4, and `ReferenceQueueDaemon` has nice 0. ART logs no `setpriority` error.

### GC options

The default collector is concurrent mark sweep (CMS), and no heap thread pool exists. The runs changed only the options in the table. Each cell gives the result on the first build and then, if a run exists, on the second build. The runs on the first build used `-Xmx256m`, and the runs on the second build used `-Xmx384m`, the limit of ATL at that time. No run crashed.

| Route and value | Default | `HeapMaxFree=8m`, `HeapMinFree=2m` | `ParallelGCThreads=2` |
|---|---|---|---|
| Browse, number of GCs | 8, 8 | 8, 10 | 8 |
| Browse, median pause in ms | 0.9, 1.1 | 1.3, 0.8 | 1.4 |
| Browse, longest pause in ms | 2.0, 1.5 | 2.3, 1.2 | 2.2 |
| Browse, CPU time in s | 44.5, 39.9 | 39.0, 40.9 | 39.6 |
| Browse, GC thread CPU time in s | 0.38, 0.35 | 0.30, 0.43 | 0.40 |
| Browse, frames above 100 ms | 6, 6 | 6, 6 | 6 |
| Browse, median PSS in MB | 215, 212 | 196, 215 | 196 |
| Browse, first frame in s | 1.02, 0.92 | 0.87, 0.93 | 1.02 |
| Playback, number of GCs | 15, 13 | 13, 15 | 14 |
| Playback, 90th percentile pause in ms | 3.2, 1.5 | 3.0, 2.8 | 6.6 |
| Playback, longest pause in ms | 13.2, 11.0 | 17.3, 16.1 | 13.2 |
| Playback, GC thread CPU time in s | 0.48, 0.43 | 0.46, 0.46 | 0.49 |
| Playback, median PSS in MB | 225, 220 | 206, 222 | 204 |

No option gives a gain that repeats, so the defaults stay. The lower PSS in the first build did not occur again. The default of `HeapMaxFree` is already 8 MB. `HeapMinFree=2m` has an effect only while less than 2 MB of the heap is live, and SmartTube has about 9 MB. The GC thread uses 1% of the CPU time in a browse run and 2.5% in a playback run, and the two parallel threads used less than 0.01 s. These runs cannot show a difference of a few percent. The run with parallel threads has no repeat.

The longest pause in playback comes from a sticky GC at the start of the video, when the app allocates its large buffers.

### Odex code mapping

The main thread runs the compiled code of the boot image. Its stack holds return addresses in the executable mappings of `boot.oat`, `boot-core-libart-hostdex.oat` and `framework.odex`. These mappings come from the files and have no private dirty pages.

ART loads the odex file of an app with `dlopen` first. An earlier boot loader of the TV package copied the code to private memory. With `kUseDlopenOnHost = false` in `oat_file.cc`, ART maps the file with its own loader. The tables show one start with this change between two starts without it, on ATL build `45d5dba73838413b`.

SmartTube:

| Value | Before | Change | After |
|---|---|---|---|
| Private dirty code of `smarttube.odex` in kB | 1852 | 0 | 1852 |
| First frame in s | 1.07 | 1.09 | 0.86 |
| First frame of the app in s | 2.10 | 1.96 | 1.77 |
| PSS after 14 s in MB | 168 | 174 | 157 |

Projectivy:

| Measurement | Before | With the change | Before |
| --- | --- | --- | --- |
| Private dirty executable memory without a file in kB | 48076 | 31816 | 48048 |
| Private dirty memory of the process in MB | 111.3 | 97.9 | 116.3 |
| PSS in MB | 178.4 | 176.6 | 182.2 |
| First frame in s | 0.99 | 0.86 | 0.96 |
| First frame of the app in s | 2.23 | 1.77 | 1.99 |

The change removes about 16 MB of private dirty code from Projectivy and 1.8 MB from SmartTube. Each app has only one start with the change, so the tables do not prove a faster start. The total PSS shows no clear gain. One SmartTube playback run with the change had no crash and a longest GC pause of 11.5 ms. Its median PSS was 229 MB, and five earlier runs on other builds had 204 to 225 MB. The anonymous part was 121 MB, and 125 to 128 MB in the earlier runs. The file part was 106 MB, and 76 to 97 MB in the earlier runs, because fewer processes shared the clean pages.

ART does not contain the change. The current boot loader maps the code of all libraries from their files. The odex code is then file-backed without a change in ART, and the loader also rejects a file that is too short. The branch `map-odex` keeps the change and its test for a system where `dlopen` copies the code.

### `-mtune=cortex-a72`

A build with `-mtune=cortex-a72` in `HOST_GLOBAL_CFLAGS` passes the repository tests in qemu, and the code of `libart` grows from 7.48 to 7.64 MB. On the TV, an ATL app ran `GcBenchmark 16 400 0` three times in each start, on build `05fddb78cacc4192`. The starts used the installed and the tuned `libart.so` in alternate order. The table gives the sum of the three passes.

| Value | Installed | Tuned |
|---|---|---|
| CPU time in s | 26.2, 23.0 | 25.1, 24.6 |
| Time in s | 7.2, 6.6 | 7.2, 6.8 |

The difference between the libraries is smaller than the difference between two runs of one library. The tuned `libart.so` has 157 kB more code, so the build does not use the flag.

## ARM32

The ARM build had three types of slow code: software functions for floating point (`e15dc4e7`), for division (`77965c3f`) and for conversions to long (`dab93b51`). `285752ba` gives the JIT the features of the CPU.

The build also had one alignment defect (`dd22369e`). GCC ignores `ALIGNED(1)` on a typedef that is a template argument, and then uses `ldm` on unaligned data. The types with this attribute exist only in `elf_debug_reader.h`, which now copies the data.

## Regression tests

`tests/run.sh` runs a test class on an installed build.

- `TlsSocketTest` (25 cases) and `CharsetTest` pass on the x86 build and on the ARM build in qemu.
- `FloatTest` prints checksums, and they are equal on both builds.
- `DivideTest` and `LongConversionTest` compare the results with exact calculations. They pass on x86 and on ARM with the interpreter, the JIT and AOT code. The interpreter and JIT runs also pass on an emulated Cortex-A9, which has no division instruction.
- `AesCbcTest`, `InMemoryDexTest`, `SecureRandomTest`, `RegexTest`, `Utf8Test` and `Api31Test` check the changes with the same names in the table.
- `boot-image-race.sh` starts six processes with an empty cache. `cache-folder.sh` starts ART without a cache folder.
- `NativeGcTest` prints the number of GCs and the memory of the process, so compare its output between two builds. `GcBenchmark` and `JitBenchmark` measure the collector and the JIT code.

To test JIT code, use `-Xnodex2oat` and a new `WORK` folder, because ART otherwise compiles the class first.

Use `qemu-arm -r 3.16.0` for the ARM build. QEMU does not see code that ART writes through a second mapping of the JIT code cache, and the JIT then crashes after it collects code. With this option, ART uses one mapping. A real CPU does not have this problem.

### AOSP `art/test` sweep

A sweep ran 365 tests of `art/test` from the `android10-release` branch of AOSP on the code of `1590f193`, on x86 with the JIT, on x86 with `-Xint` and on ARM in qemu. The later fix for the cache folder has its own test. The sweep does not include the tests that need smali, a native test library or a special build script. Compile the tests with `javac -g`. Without this flag, `dx` removes a dead store in `061-out-of-memory`, and the test fails on each build.

The same five tests give a different output in each mode:

| Test | Reason for the different output |
|---|---|
| `086-null-super`, `087-gc-after-link`, `150-loadlibrary` | They need the setup of the AOSP test runner. |
| `100-reflect2` | The private methods of `String` in this libcore are different. |
| `143-string-value` | The message goes to the log. |

Two more tests sometimes fail, because the shutdown waits at most 2 s for the threads of the app:

- `050-sync-test` has a thread that sleeps for 2 s after `main` ends. With the JIT, 2 of 24 runs fail on the final build and 2 of 24 on an earlier build.
- `096-array-copy-concurrent-gc` sometimes exceeds the limit in qemu on a busy computer. It passes in 6 of 6 runs alone.

## Open TV experiments

These runs need a TV. Change one item in each run. Do each run at least three times and alternate the two builds. Record the PSS, the longest frame and the CPU time of the process. The ART options are in [`devtools/tv/sessions`](https://github.com/TizenForge/android-translation-layer/blob/tizen/devtools/tv/sessions) of ATL, and `tests/tv/gc.sh` makes the browse and playback runs.

1. New build and old build. Compare the branch `tizen` with the commit `120a8d54`. Use the SmartTube browse session and one seek session of ATL. Make sure that SmartTube and Jellyfin sign in, play and seek, because the crypto code changed. Leave one video on pause for ten minutes and then continue, because TLS now uses Conscrypt. Expect fewer GCs and about 10 MB more Java heap. `LogGC` prints only slow or explicit GCs, so use `-XX:DumpGCPerformanceOnShutdown` for the totals. If the TV has too little memory, try `-XX:HeapMaxFree=4m`, then `-Xms2m -XX:HeapMinFree=512k -XX:HeapMaxFree=2m`. Compare the native memory too, because its trigger also grows with the maximum free size.
2. CPU features for the odex files. [`nix/runtime/aot.nix`](https://github.com/TizenForge/android-translation-layer/blob/tizen/nix/runtime/aot.nix) of ATL compiles with `-div,-atomic_ldrd_strd,-armv8a`. "JIT features" shows the gain of these features in small loops. Compile the odex files with `div,atomic_ldrd_strd,armv8a` and compare the start time, the browse session and the size of the odex files. The files then need a CPU with ARMv8, so check each supported TV model first. This version of ART does not reject an odex file because of its feature list.
3. Thread priorities. Compare the longest frames during scrolling, because the GC thread now gives way to the UI. Also check that the heap does not grow during playback.
4. Large object space. Run the browse session with `-XX:LargeObjectSpace=freelist`. Keep the default without a clear gain. Examine `/proc/<pid>/maps` for the largest free address range after 30 minutes.
5. Memory after an allocation failure. `-XX:DisableHSpaceCompactForOOM` stops the compaction of the heap after a failed allocation, and saves the address range of a second heap space. Compare the address space with and without the flag. Use the flag only if the address space is the limit, because more allocations can then fail.
6. Native memory during use. Save `/proc/<pid>/smaps` after the start, after 30 minutes of browsing and after 30 minutes of playback. Compare the private memory of the Java heap, the `malloc` areas, the thread stacks and the mapped files. Also read `/sys/kernel/mm/transparent_hugepage/enabled`, because `always` can increase the memory of the thread stacks and of the `malloc` areas.
7. Debug data and collection of JIT code. Compare the default with `-Xcompiler-option --generate-debug-info`, which gives the old behavior. Measure the start time, the time to open a new screen and the private memory after 30 minutes. The JIT now collects its code when its cache is full, so look for crashes in JIT code during a long session. Make sure that no new `/tmp/perf-<pid>.map` files appear.
8. Native allocation checks. Compare the builds before and after `0bfcc945` with the browse session. Measure the longest frame and the PSS while many images load. The PSS must not grow, because the GC trigger can now use a value that is up to 100 ms old.
