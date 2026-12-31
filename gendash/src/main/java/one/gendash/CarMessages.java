// Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
package one.gendash;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.concurrent.ArrayBlockingQueue;

/**
 * Listens to the radio's own copy of the car's messages. It never sends anything.
 * The radio service waits for every listener, so this thread must keep reading and must never wait for storage.
 */
final class CarMessages implements Runnable, Closeable {
    /** Reading only, so there is no way to write. close() must also wake a waiting read. */
    interface Link extends Closeable { InputStream open() throws IOException; }

    private final Link link;
    private final long started;
    private final ArrayBlockingQueue<byte[]> waiting = new ArrayBlockingQueue<>(4096);
    private volatile boolean closed;
    volatile long received, dropped;
    volatile String end = "";

    CarMessages(Link link, long started) {
        this.link = link;
        this.started = started;
    }

    @Override public void run() {
        try {
            byte[] buffer = new byte[4096];
            InputStream in = link.open();
            for (int n; !closed && (n = in.read(buffer)) > 0;) {
                int ms = (int) ((System.nanoTime() - started) / 1_000_000L);
                // Each part is saved as: milliseconds (4 bytes), length (2 bytes), data.
                byte[] part = ByteBuffer.allocate(6 + n).putInt(ms).putShort((short) n).put(buffer, 0, n).array();
                received += n;
                if (!waiting.offer(part)) dropped += n;
            }
            end = closed ? "stopped" : "ended by the radio";
        } catch (Exception | Error failed) {
            end = closed ? "stopped" : failed.toString();
        } finally {
            hangUp();
        }
    }

    void drainTo(OutputStream out) throws IOException {
        for (byte[] part; (part = waiting.poll()) != null;) out.write(part);
    }

    @Override public void close() {
        closed = true;
        hangUp();
    }

    private void hangUp() {
        try { link.close(); }
        catch (IOException alreadyClosed) { /* Nothing left to close. */ }
    }
}
