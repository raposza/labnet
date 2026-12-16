// Copyright (c) 2026 bentzn
// SPDX-License-Identifier: Apache-2.0
package com.raposza.labnet;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A forwarded stream reaches the browser while it is still open - a
 * server-sent event stream never ends.
 *
 * Author Claude/bentzn
 * Generated 2026-12-15T19:25:50Z
 */
class LocalNetWebStreamTest {

    private static final String STR_EVENT = "event: hello\ndata: connected\n\n";


    @Test
    void anEventIsForwardedBeforeItsStreamEnds(@TempDir Path dirTmp) throws Exception {
        CountDownLatch latchDone = new CountDownLatch(1);
        HttpServer serverUp = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serverUp.createContext("/", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, 0);
            OutputStream stream = exchange.getResponseBody();
            stream.write(STR_EVENT.getBytes(StandardCharsets.UTF_8));
            stream.flush();
            // THE STREAM STAYS OPEN until the test has seen the event.
            try {
                latchDone.await(30, TimeUnit.SECONDS);
            }
            catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });
        serverUp.start();

        LocalNetUi.Site site = new LocalNetUi.Site("entry", 0, null,
                List.of(new LocalNetUi.Vhost("stream.localhost", null, null,
                        List.of(new LocalNetUi.Route("/",
                                "http://127.0.0.1:" + serverUp.getAddress().getPort())),
                        false)));
        try (LocalNetWeb web = new LocalNetWeb("127.0.0.1", dirTmp, List.of(site), null)) {
            web.start();
            StringBuilder bld = new StringBuilder();
            try (Socket socket = new Socket("127.0.0.1", web.lstPortBound().get(0).intValue())) {
                // A READ THAT GETS NOTHING FOR 10 s FAILS THE TEST: that is
                // the proxy waiting for the end of the stream.
                socket.setSoTimeout(10000);
                OutputStream out = socket.getOutputStream();
                out.write("GET /mock/api/events HTTP/1.1\r\nHost: stream.localhost\r\n\r\n"
                        .getBytes(StandardCharsets.UTF_8));
                out.flush();
                InputStream in = socket.getInputStream();
                byte[] arrBuffer = new byte[1024];
                int cntRead = 0;
                while (cntRead >= 0 && bld.indexOf("data: connected") < 0) {
                    cntRead = in.read(arrBuffer);
                    if (cntRead > 0)
                        bld.append(new String(arrBuffer, 0, cntRead,
                                StandardCharsets.ISO_8859_1));
                }
            }
            assertTrue(bld.indexOf("data: connected") >= 0, bld.toString());
        }
        finally {
            latchDone.countDown();
            serverUp.stop(0);
        }
    }
}
