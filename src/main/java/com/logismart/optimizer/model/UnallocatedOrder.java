package com.logismart.optimizer.model;

/** An order the planner could not place, with the reason shown to the user. */
public class UnallocatedOrder {
    private final Order order;
    private final String reason;

    public UnallocatedOrder(Order order, String reason) {
        this.order = order;
        this.reason = reason;
    }

    public Order getOrder() { return order; }
    public String getReason() { return reason; }
}
