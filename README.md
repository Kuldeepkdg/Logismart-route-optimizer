# LogiSmart Delivery Route & Resource Optimizer

Minor project (MSDS-MINOR-OPT-001): a web prototype that validates the supplied delivery data, consolidates orders into vehicle trips, sequences the stops, schedules trips on the available fleet, and compares the result with the current plan.

## Run

Requires JDK 17 or later. There are no runtime libraries; the JUnit and Hamcrest jars in `lib/` are only used by the tests.

```bash
./build.sh                                   # compile, run 12 JUnit tests, build build/logismart-optimizer.jar
java -jar build/logismart-optimizer.jar      # web UI on http://localhost:8080
java -jar build/logismart-optimizer.jar --cli data/delivery_dataset.xlsx output   # batch run -> CSV + kpi_summary.txt
docker compose up --build                    # container (see Dockerfile)
```

Environment variables: `PORT` (8080), `DATA_FILE`, `PLANNING_DAYS` (10), `MAX_ZONES_PER_TRIP` (3), `ROAD_FACTOR` and `AVG_SPEED_KMPH`. If the last two are not set, they are calibrated from the data.

## Structure

| Package | Contents |
|---|---|
| `model` | Order, Vehicle, Trip, DeliveryWindow, Priority, VehicleType, ValidationIssue, ... |
| `io` | XlsxReader (JDK-only .xlsx reader), DataLoader, ReportWriter |
| `service` | Validator, DistanceMatrix (graph), AllocationService (priority queue + greedy consolidation), RouteOptimizer (nearest neighbour + 2-opt), Scheduler, KpiCalculator, OptimizationEngine |
| `web` | WebServer (JDK HttpServer), Views (HTML), Json (REST), Multipart (upload) |

Endpoints:

- `GET /` – data summary
- `GET|POST /optimize` – run the optimization
- `GET /plan` – optimized plan
- `GET /kpis` – KPI comparison
- `POST /upload` – load a dataset
- `GET /api/summary`, `GET /api/kpis`, `GET /api/plan` – JSON
- `GET /health` – health check

## Results (supplied data, default settings)

| Measure | Value |
|---|---|
| Orders allocated | 1,770 of 1,800 (98.33%) in a 10-shift horizon; 100% with 12 shifts |
| Distance | 77,598.98 km baseline → 39,940.92 km (−48.53%, 12-shift run) |
| Cost | ₹789,636.39 → ₹385,885.26 (−51.13%) |
| Trips | 1,800 → 522 |
| Average load | 26.89% → 92.73% |

Evidence files (screenshots, test output, run logs) are in `evidence/`. The architecture diagram source is in `docs/`.
