package com.realsound.ultimate;

import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.InetSocketAddress;
import java.util.concurrent.*;

/** Serves exactly one file: the generated pack, at /<sha1>.zip */
public final class PackServer implements AutoCloseable {
    private final HttpServer server;
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    public PackServer(int port, String path, byte[] data) throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 16);
        server.createContext("/", x -> {
            try (x) {
                if (!x.getRequestURI().getPath().equals(path) || !x.getRequestMethod().equals("GET")) { x.sendResponseHeaders(404, -1); return; }
                x.getResponseHeaders().set("Content-Type", "application/zip");
                x.sendResponseHeaders(200, data.length); x.getResponseBody().write(data);
            }
        });
        server.setExecutor(pool); server.start();
    }
    public int port() { return server.getAddress().getPort(); }
    @Override public void close() { server.stop(0); pool.shutdownNow(); }
}
