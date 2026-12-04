package com.logismart.optimizer;

import com.logismart.optimizer.service.KpiSet;
import com.logismart.optimizer.service.RouteOptimizer;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;

/**
 * TC-11 / TC-12: results checked against values worked out by hand.
 *
 * North Hub with Zones A, B, C (distances from the client matrix):
 *   NH-A 18.75, NH-B 16.44, NH-C 14.71, A-B 11.63, A-C 26.00, B-C 16.44
 * Nearest neighbour from NH: C (14.71) -> B (16.44) -> A (11.63) -> back to NH (18.75) = 61.53 km.
 * All 6 orderings by hand: CBA/ABC = 61.53, BAC/CAB = 68.78, ACB/BCA = 77.63 -> 61.53 is optimal.
 */
public class AlgorithmValidationTest {

    @Test
    public void tc11_routeMatchesHandCalculation() {
        RouteOptimizer r = new RouteOptimizer(TestData.northMatrix());
        List<String> nn = r.nearestNeighbour("North Hub", List.of("Zone A", "Zone B", "Zone C"));
        assertEquals(List.of("Zone C", "Zone B", "Zone A"), nn);
        assertEquals(61.53, r.tourKm("North Hub", nn), 1e-9);

        // brute force over all permutations must not beat the optimised route
        List<String> best = r.optimise("North Hub", List.of("Zone A", "Zone B", "Zone C"));
        double min = Double.MAX_VALUE;
        for (List<String> p : permutations(new ArrayList<>(List.of("Zone A", "Zone B", "Zone C"))))
            min = Math.min(min, r.tourKm("North Hub", p));
        assertEquals(min, r.tourKm("North Hub", best), 1e-9);
        assertEquals(68.78, r.tourKm("North Hub", List.of("Zone B", "Zone A", "Zone C")), 1e-9);
        assertEquals(77.63, r.tourKm("North Hub", List.of("Zone A", "Zone C", "Zone B")), 1e-9);
    }

    @Test
    public void tc12_improvementFormula() {
        assertEquals(40.0, KpiSet.reductionPct(100, 60), 1e-9);   // (100-60)/100
        assertEquals(-25.0, KpiSet.reductionPct(80, 100), 1e-9);  // a worse result shows as negative
        assertEquals(0.0, KpiSet.reductionPct(0, 10), 1e-9);      // no divide-by-zero
    }

    private static List<List<String>> permutations(List<String> items) {
        List<List<String>> out = new ArrayList<>();
        if (items.isEmpty()) { out.add(new ArrayList<>()); return out; }
        for (int i = 0; i < items.size(); i++) {
            List<String> rest = new ArrayList<>(items);
            String head = rest.remove(i);
            for (List<String> p : permutations(rest)) { p.add(0, head); out.add(p); }
        }
        return out;
    }
}
