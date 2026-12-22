import java.io.Closeable;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLEngineResult;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/** Tests timeouts, close and concurrent I/O of the TLS sockets. The arguments select tests by name. */
public class TlsSocketTest {
    /** More bytes than the socket buffers hold, so a write blocks when the peer does not read. */
    static final int BIG = 40_000_000;
    static final long SCALE = Long.getLong("scale", 1);

    static SSLContext context;
    static SSLServerSocket server;
    static int failures;
    static List<String> selected;

    interface Body {
        void run() throws Exception;
    }

    static class Pair implements Closeable {
        Socket raw;
        SSLSocket client;
        SSLSocket peer;

        @Override
        public void close() {
            for (Closeable c : new Closeable[] {raw, peer, client}) {
                try {
                    c.close();
                } catch (IOException e) {
                    // The test already closed it.
                }
            }
        }
    }

    static Pair pair(boolean layered) throws Exception {
        return connect(layered ? "localhost" : null);
    }

    /** Opens a connection. The host is null for a TLS socket without another socket below it. */
    static Pair connect(String host) throws Exception {
        Pair p = new Pair();
        int port = server.getLocalPort();
        FutureTask<SSLSocket> accept = new FutureTask<>(() -> {
            SSLSocket s = (SSLSocket) server.accept();
            s.startHandshake();
            return s;
        });
        start(accept);
        if (host != null) {
            p.raw = new Socket("127.0.0.1", port);
            p.client = (SSLSocket) context.getSocketFactory().createSocket(p.raw, host, port, true);
        } else {
            p.client = (SSLSocket) context.getSocketFactory().createSocket("127.0.0.1", port);
            p.raw = p.client;
        }
        p.client.startHandshake();
        p.peer = accept.get();
        return p;
    }

    static Thread start(Runnable r) {
        Thread t = new Thread(r);
        t.setDaemon(true);
        t.start();
        return t;
    }

    static void test(String name, Body body) throws InterruptedException {
        if (!selected.isEmpty() && !selected.contains(name)) {
            return;
        }
        Throwable[] error = {null};
        long begin = System.nanoTime();
        Thread t = start(() -> {
            try {
                body.run();
            } catch (Throwable e) {
                error[0] = e;
            }
        });
        t.join(20000 * SCALE);
        long ms = (System.nanoTime() - begin) / 1000000;
        if (t.isAlive()) {
            error[0] = new AssertionError("the test hangs");
            error[0].setStackTrace(t.getStackTrace());
        }
        System.out.println((error[0] == null ? "PASS " : "FAIL ") + name + " " + ms + " ms");
        if (error[0] != null) {
            failures++;
            error[0].printStackTrace(System.out);
        }
    }

    static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** Runs body in a thread, calls wake when it blocks, and returns the exception of body. */
    static Throwable blocked(Body body, Body wake) throws Exception {
        Throwable[] error = {null};
        Thread t = start(() -> {
            try {
                body.run();
                error[0] = new AssertionError("the call returned");
            } catch (Throwable e) {
                error[0] = e;
            }
        });
        Thread.sleep(400 * SCALE);
        check(t.isAlive(), "the call did not block: " + error[0]);
        wake.run();
        t.join(3000 * SCALE);
        check(!t.isAlive(), "the call still blocks after the close");
        return error[0];
    }

    static byte[] random(int size) {
        byte[] data = new byte[size];
        new Random(size).nextBytes(data);
        return data;
    }

    static boolean readsEqual(SSLSocket s, byte[] expected) throws IOException {
        byte[] data = new byte[expected.length];
        InputStream in = s.getInputStream();
        for (int n = 0; n < data.length; ) {
            int count = in.read(data, n, data.length - n);
            if (count < 0) {
                throw new EOFException("after " + n + " bytes");
            }
            n += count;
        }
        return Arrays.equals(data, expected);
    }

    static int openFiles() {
        return new File("/proc/self/fd").list().length;
    }

    static void readTimeout(Pair p) throws IOException {
        p.client.setSoTimeout(300);
        long begin = System.nanoTime();
        try {
            p.client.getInputStream().read();
            check(false, "no timeout");
        } catch (SocketTimeoutException expected) {
            check(System.nanoTime() - begin >= 290_000_000L, "the timeout is too early");
        }
        p.client.setSoTimeout(0);
        p.peer.getOutputStream().write(7);
        check(p.client.getInputStream().read() == 7, "wrong byte after the timeout");
    }

    static void offsets() throws Exception {
        try (Pair p = pair(true)) {
            byte[] data = random(3_000_000);
            FutureTask<Boolean> writer = new FutureTask<>(() -> {
                OutputStream out = p.client.getOutputStream();
                for (int n = 0, size = 1; n < data.length; size = size > 200000 ? 7 : size * 3 + 1) {
                    int count = Math.min(size, data.length - n);
                    out.write(data, n, count);
                    n += count;
                }
                return true;
            });
            start(writer);
            byte[] copy = new byte[data.length + 10];
            InputStream in = p.peer.getInputStream();
            for (int n = 0; n < data.length; ) {
                int count = in.read(copy, 5 + n, Math.min(data.length - n, 50000));
                check(count > 0, "end of stream");
                n += count;
            }
            writer.get();
            check(Arrays.equals(data, Arrays.copyOfRange(copy, 5, 5 + data.length)), "wrong data");
            check(copy[4] == 0 && copy[5 + data.length] == 0, "bytes outside the range");
        }
    }

    static void bothDirections() throws Exception {
        try (Pair p = pair(true)) {
            byte[] data = random(8_000_000);
            List<FutureTask<Boolean>> tasks = new ArrayList<>();
            for (SSLSocket s : new SSLSocket[] {p.client, p.peer}) {
                tasks.add(new FutureTask<>(() -> {
                    s.getOutputStream().write(data);
                    return true;
                }));
                tasks.add(new FutureTask<>(() -> readsEqual(s, data)));
            }
            for (FutureTask<Boolean> t : tasks) {
                start(t);
            }
            for (FutureTask<Boolean> t : tasks) {
                check(t.get(15 * SCALE, TimeUnit.SECONDS), "wrong data");
            }
        }
    }

    static void slowPeer() throws Exception {
        try (Pair p = pair(true)) {
            byte[] data = random(BIG);
            p.client.setSoTimeout(300);
            FutureTask<Boolean> reader = new FutureTask<>(() -> {
                Thread.sleep(1200);
                return readsEqual(p.peer, data);
            });
            start(reader);
            p.client.getOutputStream().write(data);
            check(reader.get(), "wrong data");
        }
    }

    static void closeInHandshake() throws Exception {
        try (ServerSocket silent = new ServerSocket(0)) {
            Socket raw = new Socket("127.0.0.1", silent.getLocalPort());
            SSLSocket s = (SSLSocket) context.getSocketFactory().createSocket(raw, "localhost", 1, true);
            Throwable e = blocked(s::startHandshake, s::close);
            check(e instanceof SocketException, "wrong exception: " + e);
            check(raw.isClosed(), "the raw socket is open");
        }
    }

    static void closeWithFullBuffer() throws Exception {
        try (Pair p = pair(true)) {
            p.client.setSoTimeout(200);
            blocked(() -> p.client.getOutputStream().write(new byte[BIG]), p.client::close);
            check(p.raw.isClosed(), "the raw socket is open");
        }
    }

    /** A stream of a closed socket must not read from the next socket with the same fd number. */
    static void reusedFd() throws Exception {
        for (int i = 0; i < 5; i++) {
            try (Pair p = pair(true)) {
                InputStream in = p.client.getInputStream();
                blocked(in::read, p.raw::close);
                try (Pair q = pair(true)) {
                    q.peer.getOutputStream().write(9);
                    try {
                        check(false, "read " + in.read() + " from a closed socket");
                    } catch (SocketException expected) {
                    }
                    check(q.client.getInputStream().read() == 9, "the byte is lost");
                }
            }
        }
    }

    static void endOfStream() throws Exception {
        try (Pair p = pair(true)) {
            p.peer.getOutputStream().write(1);
            p.peer.close();
            check(p.client.getInputStream().read() == 1, "wrong byte");
            check(p.client.getInputStream().read() == -1, "no end of stream");
        }
    }

    static void arrayBounds() throws Exception {
        try (Pair p = pair(true)) {
            for (int[] range : new int[][] {{-1, 2}, {3, 8}, {Integer.MAX_VALUE, 2}, {0, -1}}) {
                try {
                    p.client.getOutputStream().write(new byte[10], range[0], range[1]);
                    check(false, "the write has no bounds check");
                } catch (IndexOutOfBoundsException expected) {
                }
                try {
                    p.client.getInputStream().read(new byte[10], range[0], range[1]);
                    check(false, "the read has no bounds check");
                } catch (IndexOutOfBoundsException expected) {
                }
            }
            p.client.getOutputStream().write(new byte[0]);
            check(p.client.getInputStream().read(new byte[0]) == 0, "wrong size of an empty read");
        }
    }

    /** The client gets the session ticket with the first data from the server. */
    static void receive(Pair p) throws IOException {
        p.peer.getOutputStream().write(5);
        check(p.client.getInputStream().read() == 5, "wrong byte");
    }

    static boolean resumed(Pair p) throws Exception {
        Field f = p.client.getClass().getDeclaredField("ssl");
        f.setAccessible(true);
        Object ssl = f.get(p.client);
        return (int) ssl.getClass().getMethod("sessionReused").invoke(ssl) == 1;
    }

    /** Connects to the host and returns true if the connection resumes a session. Only a close of the client stores the session. */
    static boolean visit(String host, boolean receive) throws Exception {
        try (Pair p = connect(host)) {
            boolean resumed = resumed(p);
            if (receive) {
                receive(p);
            } else {
                p.client.getSession().getId();
                p.client.getOutputStream().write(1);
            }
            p.client.close();
            return resumed;
        }
    }

    /** A resumed connection that closes before it gets a ticket must not damage the stored session. */
    static void resumeWithoutTicket() throws Exception {
        check(!visit("resume.test", true), "the first connection is resumed");
        for (int i = 0; i < 4; i++) {
            check(visit("resume.test", i == 2), "connection " + i + " is not resumed");
        }
    }

    /** A host must get a new stored session after the cache drops the old one. */
    static void resumeAfterManyHosts() throws Exception {
        for (int i = 0; i < 5; i++) {
            visit("old" + i + ".test", true);
        }
        // One host makes many sessions, but uses only one entry in the table of the provider.
        for (int i = 0; i < 100; i++) {
            try (Pair p = connect("other.test")) {
                receive(p);
                p.client.getSession().invalidate();
                p.client.close();
            }
        }
        for (int i = 0; i < 5; i++) {
            String host = "old" + i + ".test";
            check(visit(host, true) || visit(host, true), host + " never resumes");
        }
    }

    static void invalidate() throws Exception {
        visit("invalidate.test", true);
        try (Pair p = connect("invalidate.test")) {
            check(resumed(p), "the connection is not resumed");
            p.client.getSession().invalidate();
        }
        check(!visit("invalidate.test", true), "the connection resumes an invalid session");
        check(visit("invalidate.test", true), "the new session is not stored");
    }

    static void manyOpenFiles() throws Exception {
        List<Closeable> files = new ArrayList<>();
        try {
            for (int i = 0; i < 1100; i++) {
                files.add(new FileInputStream("/dev/null"));
            }
            try (Pair p = pair(true)) {
                readTimeout(p);
            }
        } finally {
            for (Closeable c : files) {
                c.close();
            }
        }
    }

    static void unusedEngines() throws Exception {
        List<WeakReference<SSLEngine>> engines = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            SSLEngine e = context.createSSLEngine("localhost", 443);
            e.setUseClientMode(true);
            e.beginHandshake();
            e.wrap(ByteBuffer.allocate(0), ByteBuffer.allocate(20000));
            engines.add(new WeakReference<>(e));
        }
        int live = 50;
        for (int i = 0; i < 20 && live > 2; i++) {
            System.gc();
            System.runFinalization();
            Thread.sleep(50);
            live = 0;
            for (WeakReference<SSLEngine> e : engines) {
                live += e.get() != null ? 1 : 0;
            }
        }
        check(live <= 2, live + " engines are live");
    }

    static void available() throws Exception {
        try (Pair p = pair(true)) {
            p.peer.getOutputStream().write(new byte[100]);
            InputStream in = p.client.getInputStream();
            check(in.available() == 0, "available before a read");
            check(in.read() == 0, "wrong byte");
            check(in.available() == 99, "available is " + in.available());
        }
    }

    /** Moves the handshake data between two engines until both are done. */
    static SSLEngine[] engines() throws Exception {
        SSLEngine[] e = {context.createSSLEngine("localhost", 443), context.createSSLEngine()};
        e[0].setUseClientMode(true);
        e[1].setUseClientMode(false);
        ByteBuffer[] net = {ByteBuffer.allocate(40000), ByteBuffer.allocate(40000)};
        ByteBuffer none = ByteBuffer.allocate(0), app = ByteBuffer.allocate(20000);
        e[0].beginHandshake();
        e[1].beginHandshake();
        for (int i = 0; i < 20; i++) {
            for (int j = 0; j < 2; j++) {
                e[j].wrap(none, net[j]);
                net[j].flip();
                e[1 - j].unwrap(net[j], app);
                net[j].compact();
            }
        }
        check(app.position() == 0, "data in the handshake");
        return e;
    }

    static ByteBuffer records(SSLEngine from, int count, int size, boolean close) throws Exception {
        ByteBuffer net = ByteBuffer.allocate((count + 2) * 20000);
        byte[] data = new byte[size];
        for (int i = 0; i < count; i++) {
            Arrays.fill(data, (byte) (i + 1));
            SSLEngineResult r = from.wrap(ByteBuffer.wrap(data), net);
            check(r.bytesConsumed() == size, "wrap: " + r);
        }
        if (close) {
            from.closeOutbound();
            from.wrap(ByteBuffer.allocate(0), net);
        }
        net.flip();
        return net;
    }

    /** Receives like a program that adds space after BUFFER_OVERFLOW and stops when it has no more input. */
    static void engineRecords() throws Exception {
        SSLEngine[] e = engines();
        for (int space : new int[] {1000, 16384, 20000, 100000}) {
            ByteBuffer net = records(e[1], 3, 16000, false);
            int total = 0;
            SSLEngineResult r;
            do {
                ByteBuffer app = ByteBuffer.allocate(space);
                r = e[0].unwrap(net, app);
                check(r.bytesProduced() == app.position(), "wrong count: " + r);
                for (int i = 0; i < app.position(); i++, total++) {
                    check(app.get(i) == total / 16000 + 1, "wrong byte at " + total);
                }
            } while (net.hasRemaining() || r.getStatus() == SSLEngineResult.Status.BUFFER_OVERFLOW);
            check(total == 48000, "space " + space + " gives " + total + " bytes, " + r);
            r = e[0].unwrap(net, ByteBuffer.allocate(space));
            check(r.getStatus() == SSLEngineResult.Status.BUFFER_UNDERFLOW, "no input: " + r);
        }
    }

    static void engineOffset() throws Exception {
        SSLEngine[] e = engines();
        ByteBuffer[] app = {ByteBuffer.allocate(10), ByteBuffer.allocate(0), ByteBuffer.allocate(7000), ByteBuffer.allocate(20000)};
        SSLEngineResult r = e[0].unwrap(records(e[1], 1, 16000, false), app, 1, 3);
        check(r.bytesProduced() == 16000, "wrong count: " + r);
        check(app[0].position() == 0 && app[2].position() == 7000 && app[3].position() == 9000, Arrays.toString(app));
    }

    static void engineClose() throws Exception {
        SSLEngine[] e = engines();
        ByteBuffer app = ByteBuffer.allocate(50000);
        SSLEngineResult r = e[0].unwrap(records(e[1], 2, 16000, true), app);
        check(r.bytesProduced() == 32000 && app.position() == 32000, "wrong count: " + r);
        check(e[0].isInboundDone(), "the engine does not see the close");
    }

    static void rawCloseFreesFd() throws Exception {
        System.gc();
        System.runFinalization();
        int before = openFiles();
        for (int i = 0; i < 30; i++) {
            pair(true).close();
        }
        int after = openFiles();
        check(after <= before + 3, before + " open files became " + after);
    }

    public static void main(String[] args) throws Exception {
        selected = Arrays.asList(args);
        char[] password = "password".toCharArray();
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream in = new FileInputStream("server.p12")) {
            store.load(in, password);
        }
        KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keys.init(store, password);
        X509TrustManager trustAll = new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String type) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String type) {
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        };
        context = SSLContext.getInstance("TLS");
        context.init(keys.getKeyManagers(), new TrustManager[] {trustAll}, null);
        // Another context, so that the sessions of the server do not remove those of the client.
        SSLContext serverContext = SSLContext.getInstance("TLS");
        serverContext.init(keys.getKeyManagers(), new TrustManager[] {trustAll}, null);
        server = (SSLServerSocket) serverContext.getServerSocketFactory().createServerSocket(0);

        test("offsets", TlsSocketTest::offsets);
        test("bothDirections", TlsSocketTest::bothDirections);
        test("available", TlsSocketTest::available);
        test("engineRecords", TlsSocketTest::engineRecords);
        test("engineOffset", TlsSocketTest::engineOffset);
        test("engineClose", TlsSocketTest::engineClose);
        test("readTimeout", () -> {
            try (Pair p = pair(true)) {
                readTimeout(p);
            }
        });
        test("slowPeer", TlsSocketTest::slowPeer);
        for (boolean layered : new boolean[] {true, false}) {
            for (boolean raw : new boolean[] {true, false}) {
                if (raw && !layered) {
                    continue;
                }
                String name = (layered ? "layered" : "direct") + (raw ? "RawClose" : "Close");
                test(name + "InRead", () -> {
                    try (Pair p = pair(layered)) {
                        Throwable e = blocked(() -> p.client.getInputStream().read(), (raw ? p.raw : p.client)::close);
                        check(e instanceof SocketException, "wrong exception: " + e);
                    }
                });
                test(name + "InWrite", () -> {
                    try (Pair p = pair(layered)) {
                        Throwable e = blocked(() -> p.client.getOutputStream().write(new byte[BIG]),
                                (raw ? p.raw : p.client)::close);
                        check(e instanceof SocketException, "wrong exception: " + e);
                    }
                });
            }
        }
        test("closeInHandshake", TlsSocketTest::closeInHandshake);
        test("closeWithFullBuffer", TlsSocketTest::closeWithFullBuffer);
        test("reusedFd", TlsSocketTest::reusedFd);
        test("endOfStream", TlsSocketTest::endOfStream);
        test("arrayBounds", TlsSocketTest::arrayBounds);
        test("resumeWithoutTicket", TlsSocketTest::resumeWithoutTicket);
        test("resumeAfterManyHosts", TlsSocketTest::resumeAfterManyHosts);
        test("invalidate", TlsSocketTest::invalidate);
        test("manyOpenFiles", TlsSocketTest::manyOpenFiles);
        test("unusedEngines", TlsSocketTest::unusedEngines);
        test("rawCloseFreesFd", TlsSocketTest::rawCloseFreesFd);
        System.out.println(failures + " failures");
        System.exit(failures == 0 ? 0 : 1);
    }
}
