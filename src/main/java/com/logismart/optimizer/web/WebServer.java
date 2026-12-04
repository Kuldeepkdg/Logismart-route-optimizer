package com.logismart.optimizer.web;

import com.logismart.optimizer.io.DataLoadException;
import com.logismart.optimizer.io.DataLoader;
import com.logismart.optimizer.model.DataSet;
import com.logismart.optimizer.service.OptimizationEngine;
import com.logismart.optimizer.service.OptimizationResult;
import com.logismart.optimizer.service.OptimizerConfig;
import com.logismart.optimizer.service.ValidationReport;
import com.logismart.optimizer.service.Validator;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * Thin web layer on the JDK's built-in HTTP server. It only parses requests,
 * calls the engine and renders HTML/JSON - no planning logic lives here.
 */
public class WebServer {
    private final int port;
    private final Path defaultData;
    private volatile DataSet data;
    private volatile ValidationReport validation;
    private volatile OptimizationResult result;
    private volatile String message;

    public WebServer(int port, Path defaultData) {
        this.port = port;
        this.defaultData = defaultData;
    }

    public void start() throws IOException {
        loadDefault();
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", this::route);
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();
        System.out.println("LogiSmart optimizer running on http://localhost:" + port);
    }

    private void loadDefault() {
        try {
            setData(new DataLoader().load(defaultData));
            message = "Loaded default dataset " + defaultData.getFileName();
        } catch (DataLoadException e) {
            message = "Default dataset not loaded: " + e.getMessage() + ". Please upload a workbook.";
        }
    }

    private void setData(DataSet ds) {
        data = ds;
        validation = new Validator().validate(ds);
        result = null;
    }

    private void route(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        String method = ex.getRequestMethod();
        try {
            switch (path) {
                case "/": send(ex, 200, "text/html", Views.summary(data, validation, message)); break;
                case "/upload":
                    if (method.equals("POST")) handleUpload(ex); else redirect(ex, "/");
                    break;
                case "/reset": loadDefault(); redirect(ex, "/"); break;
                case "/optimize":
                    if (method.equals("POST")) handleOptimize(ex);
                    else send(ex, 200, "text/html", Views.controls(data, validation, result, message));
                    break;
                case "/plan": send(ex, 200, "text/html", Views.plan(result, query(ex))); break;
                case "/kpis": send(ex, 200, "text/html", Views.kpis(result)); break;
                case "/api/summary": send(ex, 200, "application/json", Json.summary(data, validation)); break;
                case "/api/kpis": send(ex, result == null ? 409 : 200, "application/json", Json.kpis(result)); break;
                case "/api/plan": send(ex, result == null ? 409 : 200, "application/json", Json.plan(result)); break;
                case "/health": send(ex, 200, "text/plain", "OK"); break;
                default: send(ex, 404, "text/html", Views.page("Not found", "<p>Page not found.</p>"));
            }
        } catch (Exception e) {
            e.printStackTrace();
            send(ex, 500, "text/html", Views.page("Error", "<div class='err'>Unexpected error: " + Views.esc(e.toString()) + "</div>"));
        }
    }

    private void handleUpload(HttpExchange ex) throws IOException {
        String ct = ex.getRequestHeaders().getFirst("Content-Type");
        byte[] body = ex.getRequestBody().readAllBytes();
        try {
            Multipart.FilePart file = Multipart.firstFile(body, ct);
            if (file == null || file.data.length == 0) throw new DataLoadException("No file was selected.");
            if (!file.filename.toLowerCase().endsWith(".xlsx")) throw new DataLoadException("Only .xlsx files are accepted (got '" + file.filename + "').");
            setData(new DataLoader().load(new ByteArrayInputStream(file.data), file.filename));
            message = "Loaded " + file.filename;
        } catch (DataLoadException e) {
            message = "Upload rejected: " + e.getMessage();
        }
        redirect(ex, "/");
    }

    private void handleOptimize(HttpExchange ex) throws IOException {
        if (data == null) { message = "Load a dataset first."; redirect(ex, "/"); return; }
        Map<String, String> form = parseForm(ex.getRequestBody());
        OptimizerConfig cfg = OptimizerConfig.fromEnvironment();
        try {
            cfg.setPlanningDays(intIn(form, "days", cfg.getPlanningDays(), 1, 60));
            cfg.setMaxZonesPerTrip(intIn(form, "zones", cfg.getMaxZonesPerTrip(), 1, 8));
            double rf = dbl(form, "roadFactor", 0);
            double sp = dbl(form, "speed", 0);
            if (rf < 0 || sp < 0) throw new IllegalArgumentException("Road factor and speed cannot be negative");
            cfg.setRoadFactor(rf).setAvgSpeedKmph(sp);
            result = new OptimizationEngine().run(data, cfg);
            message = null;
            redirect(ex, "/kpis");
        } catch (IllegalArgumentException e) {
            message = "Invalid parameter: " + e.getMessage();
            redirect(ex, "/optimize");
        }
    }

    private static int intIn(Map<String, String> f, String k, int def, int min, int max) {
        String v = f.get(k);
        if (v == null || v.isBlank()) return def;
        int i;
        try { i = Integer.parseInt(v.trim()); } catch (NumberFormatException e) { throw new IllegalArgumentException(k + " must be a whole number"); }
        if (i < min || i > max) throw new IllegalArgumentException(k + " must be between " + min + " and " + max);
        return i;
    }

    private static double dbl(Map<String, String> f, String k, double def) {
        String v = f.get(k);
        if (v == null || v.isBlank()) return def;
        try { return Double.parseDouble(v.trim()); } catch (NumberFormatException e) { throw new IllegalArgumentException(k + " must be a number"); }
    }

    private static Map<String, String> query(HttpExchange ex) {
        String q = ex.getRequestURI().getRawQuery();
        return q == null ? new HashMap<>() : decode(q);
    }

    private static Map<String, String> parseForm(InputStream in) throws IOException {
        return decode(new String(in.readAllBytes(), StandardCharsets.UTF_8));
    }

    private static Map<String, String> decode(String s) {
        Map<String, String> m = new HashMap<>();
        for (String pair : s.split("&")) {
            if (pair.isEmpty()) continue;
            int i = pair.indexOf('=');
            String k = URLDecoder.decode(i < 0 ? pair : pair.substring(0, i), StandardCharsets.UTF_8);
            String v = i < 0 ? "" : URLDecoder.decode(pair.substring(i + 1), StandardCharsets.UTF_8);
            m.put(k, v);
        }
        return m;
    }

    private static void redirect(HttpExchange ex, String to) throws IOException {
        ex.getResponseHeaders().set("Location", to);
        ex.sendResponseHeaders(303, -1);
        ex.close();
    }

    private static void send(HttpExchange ex, int status, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }
}
