import android.system.ErrnoException;
import android.system.Int64Ref;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructCmsghdr;
import android.system.StructMsghdr;
import dalvik.system.DelegateLastClassLoader;
import dalvik.system.InMemoryDexClassLoader;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.math.BigInteger;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.chrono.JapaneseChronology;
import java.time.chrono.JapaneseDate;
import java.time.chrono.JapaneseEra;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Random;

/** Checks the members of the core library that came between Android 8.1 and Android 12. */
public class Api31Test {
    @Deprecated static void old() {}

    static void check(String name, Object actual, Object expected) {
        if (!expected.equals(actual)) throw new AssertionError(name + ": " + actual + " != " + expected);
    }

    static void checkOverflow(long x, int y) {
        BigInteger exact = BigInteger.valueOf(x).multiply(BigInteger.valueOf(y));
        try {
            check("multiplyExact", BigInteger.valueOf(Math.multiplyExact(x, y)), exact);
        } catch (ArithmeticException e) {
            if (exact.bitLength() <= 63) throw e;
        }
    }

    static void math() {
        long[] edges = {0, 1, -1, 2, -2, Integer.MAX_VALUE, Integer.MIN_VALUE, 1L << 32, -(1L << 32), Long.MAX_VALUE, Long.MIN_VALUE};
        Random random = new Random(1);
        for (int i = 0; i < 20000; i++) {
            long x = i < 121 ? edges[i / 11] : random.nextLong() >> random.nextInt(64);
            long y = i < 121 ? edges[i % 11] : random.nextLong() >> random.nextInt(64);
            check("multiplyHigh", BigInteger.valueOf(Math.multiplyHigh(x, y)), BigInteger.valueOf(x).multiply(BigInteger.valueOf(y)).shiftRight(64));
            int a = (int) x, b = (int) y;
            check("multiplyFull", StrictMath.multiplyFull(a, b), (long) a * b);
            checkOverflow(x, b);
            if (b == 0) continue;
            check("floorDiv", Math.floorDiv(x, b), Math.floorDiv(x, (long) b));
            check("floorMod", (long) StrictMath.floorMod(x, b), Math.floorMod(x, (long) b));
        }
        check("Byte", Byte.compareUnsigned((byte) -1, (byte) 1) > 0, true);
        check("Short", Short.compareUnsigned((short) 1, (short) -1) < 0, true);
        System.out.println("PASS math");
    }

    static void time() {
        Duration d = Duration.ofSeconds(2 * 86400 + 3 * 3600 + 4 * 60 + 5, 678901234);
        check("parts", d.toDaysPart() + " " + d.toHoursPart() + " " + d.toMinutesPart() + " " + d.toSecondsPart() + " " + d.toMillisPart() + " " + d.toNanosPart(), "2 3 4 5 678 678901234");
        check("toSeconds", d.toSeconds(), d.getSeconds());
        check("dividedBy", d.dividedBy(Duration.ofHours(-1)), -51L);
        check("truncate", d.truncatedTo(ChronoUnit.MINUTES), Duration.ofMinutes(51 * 60 + 4));
        check("truncate seconds", d.truncatedTo(ChronoUnit.SECONDS), Duration.ofSeconds(d.getSeconds()));
        check("truncate negative", Duration.ofMillis(-1500).truncatedTo(ChronoUnit.SECONDS), Duration.ofSeconds(-1));
        check("multiplied", Duration.ofMillis(1500).multipliedBy(3).dividedBy(2), Duration.ofMillis(2250));
        ZoneOffset zone = ZoneOffset.ofHours(2);
        LocalTime t = LocalTime.ofInstant(Instant.ofEpochSecond(-1, 5), zone);
        check("ofInstant", t, LocalTime.of(1, 59, 59, 5));
        check("toEpochSecond", t.toEpochSecond(LocalDate.of(1970, 1, 1), zone), -1L);
        System.out.println("PASS time");
    }

    static void era() throws Exception {
        check("first day", JapaneseDate.of(2019, 5, 1).getEra(), JapaneseEra.REIWA);
        check("last day", JapaneseDate.of(2019, 4, 30).getEra(), JapaneseEra.HEISEI);
        check("of", JapaneseEra.of(3), JapaneseEra.REIWA);
        check("valueOf", JapaneseEra.valueOf("Reiwa"), JapaneseEra.REIWA);
        check("date", JapaneseDate.of(JapaneseEra.REIWA, 2, 2, 29), JapaneseDate.of(2020, 2, 29));
        JapaneseDate d = JapaneseDate.of(2019, 5, 1);
        check("year", d.get(ChronoField.YEAR_OF_ERA) + " " + d.get(ChronoField.DAY_OF_YEAR) + " " + d.lengthOfYear(), "1 1 245");
        check("year before", JapaneseDate.of(2019, 4, 30).get(ChronoField.YEAR_OF_ERA), 31);
        check("next year", JapaneseDate.of(2020, 1, 1).get(ChronoField.YEAR_OF_ERA), 2);
        check("plus", d.minus(1, ChronoUnit.DAYS).plus(1, ChronoUnit.DAYS), d);
        DateTimeFormatter names = DateTimeFormatter.ofPattern("G y", Locale.JAPAN).withChronology(JapaneseChronology.INSTANCE);
        check("name", names.format(d), "\u4ee4\u548c 1");
        System.out.println("PASS era");
    }

    static void loaders() throws Exception {
        File dir = new File("native-lib");
        dir.mkdirs();
        File lib = new File(dir, "libapi31.so");
        new FileOutputStream(lib).close();
        InMemoryDexClassLoader memory = new InMemoryDexClassLoader(new ByteBuffer[0], dir.getPath(), null);
        check("library path", memory.findLibrary("api31"), lib.getPath());
        ClassLoader parent = new ClassLoader(null) {
            @Override protected java.net.URL findResource(String name) {
                try { return new java.net.URL("file:/parent"); } catch (java.net.MalformedURLException e) { throw new AssertionError(e); }
            }
        };
        String jar = System.getProperty("java.class.path");
        check("delegate", new DelegateLastClassLoader(jar, null, parent).getResource("none") != null, true);
        check("delegate true", new DelegateLastClassLoader(jar, null, parent, true).getResource("none") != null, true);
        ClassLoader closed = new DelegateLastClassLoader(jar, null, parent, false);
        check("no delegate", closed.getResource("none") == null, true);
        check("no delegate list", closed.getResources("none").hasMoreElements(), false);
        check("own resource", closed.getResource("classes.dex") != null, true);
        System.out.println("PASS loaders");
    }

    static void os() throws Exception {
        check("constants", OsConstants.AF_VSOCK + " " + OsConstants.MFD_CLOEXEC + " " + OsConstants.SOL_UDP + " " + OsConstants.UDP_SEGMENT + " " + OsConstants.UDP_GRO, "40 1 17 103 104");
        check("vsock", OsConstants.VMADDR_CID_ANY + " " + OsConstants.VMADDR_CID_HOST + " " + OsConstants.VMADDR_CID_LOCAL + " " + OsConstants.VMADDR_PORT_ANY, "-1 2 1 -1");
        java.io.FileDescriptor s = Os.socket(OsConstants.AF_INET, OsConstants.SOCK_DGRAM | OsConstants.SOCK_CLOEXEC | OsConstants.SOCK_NONBLOCK, 0);
        check("nonblock", (Os.fcntlInt(s, OsConstants.F_GETFL, 0) & OsConstants.O_NONBLOCK) != 0, true);
        Os.close(s);
        File in = new File("sendfile.in"), out = new File("sendfile.out");
        // The file is sparse, and the offset does not fit in 32 bits.
        long start = (5L << 30) + 7;
        try (RandomAccessFile file = new RandomAccessFile(in, "rw")) {
            file.seek(start);
            file.write("payload".getBytes("UTF-8"));
        }
        Int64Ref offset = new Int64Ref(start);
        try (FileInputStream from = new FileInputStream(in); FileOutputStream to = new FileOutputStream(out)) {
            check("sendfile", Os.sendfile(to.getFD(), from.getFD(), offset, 100), 7L);
            check("sendfile end", Os.sendfile(to.getFD(), from.getFD(), (Int64Ref) null, 0), 0L);
        }
        check("offset", offset.value, start + 7);
        byte[] data = new byte[7];
        try (FileInputStream copy = new FileInputStream(out)) { check("length", copy.read(data), 7); }
        check("data", new String(data, "UTF-8"), "payload");
        in.delete();
        out.delete();
        System.out.println("PASS os");
    }

    static void messages(int family, String host) throws Exception {
        FileDescriptor from = Os.socket(family, OsConstants.SOCK_DGRAM, 0), to = Os.socket(family, OsConstants.SOCK_DGRAM, 0);
        InetAddress address = InetAddress.getByName(host);
        Os.bind(to, address, 0);
        Os.bind(from, address, 0);
        ByteBuffer heap = ByteBuffer.wrap("xhello ".getBytes("UTF-8")), direct = ByteBuffer.allocateDirect(8);
        heap.position(1);
        direct.put("-world--".getBytes("UTF-8"));
        direct.position(1);
        direct.limit(6);
        StructMsghdr out = new StructMsghdr(Os.getsockname(to), new ByteBuffer[] { heap, ByteBuffer.allocate(0), direct }, null, 0);
        check("sendmsg", Os.sendmsg(from, out, 0), 11);
        check("position", heap.position() + " " + direct.position(), "1 1");
        ByteBuffer first = ByteBuffer.allocateDirect(4), second = ByteBuffer.allocate(20);
        second.position(2);
        StructMsghdr in = new StructMsghdr(new InetSocketAddress(0), new ByteBuffer[] { first, second.slice() }, null, 0);
        check("recvmsg", Os.recvmsg(to, in, 0), 11);
        byte[] data = new byte[11];
        first.get(data, 0, 4);
        second.get(data, 4, 7);
        check("message", new String(data, "UTF-8"), "hello world");
        check("source", in.msg_name, Os.getsockname(from));
        check("no control", in.msg_control == null, true);

        Os.sendto(from, data, 0, 11, 0, address, ((InetSocketAddress) Os.getsockname(to)).getPort());
        in = new StructMsghdr(null, new ByteBuffer[] { ByteBuffer.allocate(3) }, null, 0);
        check("truncated", Os.recvmsg(to, in, OsConstants.MSG_TRUNC), 11);
        check("flags", (in.msg_flags & OsConstants.MSG_TRUNC) != 0, true);
        try {
            Os.recvmsg(to, in, 0x40 /* MSG_DONTWAIT */);
            throw new AssertionError("no EAGAIN");
        } catch (ErrnoException e) {
            check("errno", e.errno, OsConstants.EAGAIN);
        }
        Os.close(from);
        Os.close(to);
    }

    static void messages() throws Exception {
        messages(OsConstants.AF_INET, "127.0.0.1");
        messages(OsConstants.AF_INET6, "127.0.0.1");
        messages(OsConstants.AF_INET6, "::1");
        // SOL_SOCKET and SCM_RIGHTS pass two descriptors of a pipe.
        FileDescriptor a = new FileDescriptor(), b = new FileDescriptor();
        Os.socketpair(OsConstants.AF_UNIX, OsConstants.SOCK_STREAM, 0, a, b);
        FileDescriptor[] pipe = Os.pipe();
        ByteBuffer fds = ByteBuffer.allocate(8).order(ByteOrder.nativeOrder());
        fds.putInt(pipe[0].getInt$()).putInt(pipe[1].getInt$());
        StructCmsghdr[] control = { new StructCmsghdr(OsConstants.SOL_SOCKET, 1, fds.array()), new StructCmsghdr(OsConstants.SOL_SOCKET, 1, java.util.Arrays.copyOf(fds.array(), 4)) };
        check("send fds", Os.sendmsg(a, new StructMsghdr(null, new ByteBuffer[] { ByteBuffer.allocate(1) }, control, 0), 0), 1);
        StructMsghdr in = new StructMsghdr(null, new ByteBuffer[] { ByteBuffer.allocate(1) }, null, 0);
        check("receive fds", Os.recvmsg(b, in, 0), 1);
        // Linux joins the descriptors of all messages of this type.
        check("control", in.msg_control.length + " " + in.msg_control[0].cmsg_level + " " + in.msg_control[0].cmsg_type + " " + in.msg_control[0].cmsg_data.length, "1 " + OsConstants.SOL_SOCKET + " 1 12");
        FileDescriptor copy = new FileDescriptor();
        copy.setInt$(ByteBuffer.wrap(in.msg_control[0].cmsg_data).order(ByteOrder.nativeOrder()).getInt(4));
        Os.write(copy, new byte[] { 42 }, 0, 1);
        byte[] data = new byte[1];
        check("pipe", Os.read(pipe[0], data, 0, 1) + " " + data[0], "1 42");
        check("short value", ByteBuffer.wrap(new StructCmsghdr(1, 2, (short) 1400).cmsg_data).order(ByteOrder.nativeOrder()).getShort(), (short) 1400);
        System.out.println("PASS messages");
    }

    static void annotation() throws Exception {
        Deprecated d = Api31Test.class.getDeclaredMethod("old").getAnnotation(Deprecated.class);
        check("since", d.since(), "");
        check("forRemoval", d.forRemoval(), false);
        System.out.println("PASS annotation");
    }

    public static void main(String[] args) throws Exception {
        math();
        time();
        era();
        loaders();
        os();
        messages();
        annotation();
    }
}
