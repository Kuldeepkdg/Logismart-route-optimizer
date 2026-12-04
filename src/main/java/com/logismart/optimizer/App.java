package com.logismart.optimizer;

import com.logismart.optimizer.io.DataLoadException;
import com.logismart.optimizer.io.DataLoader;
import com.logismart.optimizer.io.ReportWriter;
import com.logismart.optimizer.model.DataSet;
import com.logismart.optimizer.service.OptimizationEngine;
import com.logismart.optimizer.service.OptimizationResult;
import com.logismart.optimizer.service.OptimizerConfig;
import com.logismart.optimizer.web.WebServer;

import java.nio.file.Path;

/**
 * Entry point.
 *   java -jar app.jar                      -> starts the web UI on PORT (default 8080)
 *   java -jar app.jar --cli data.xlsx out/ -> runs once and writes CSV + text report
 */
public class App {
    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("--cli")) {
            Path data = Path.of(args.length > 1 ? args[1] : "data/delivery_dataset.xlsx");
            Path out = Path.of(args.length > 2 ? args[2] : "output");
            try {
                DataSet ds = new DataLoader().load(data);
                OptimizationResult r = new OptimizationEngine().run(ds, OptimizerConfig.fromEnvironment());
                String summary = new ReportWriter().write(r, out);
                System.out.println(summary);
            } catch (DataLoadException e) {
                System.err.println("ERROR: " + e.getMessage());
                System.exit(2);
            }
            return;
        }
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        String dataFile = System.getenv().getOrDefault("DATA_FILE", "data/delivery_dataset.xlsx");
        new WebServer(port, Path.of(dataFile)).start();
    }
}
