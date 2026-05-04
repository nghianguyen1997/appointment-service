package com.ntn.scheduler.entity;

public enum AppointmentStatus {
    CONFIRMED,
    CANCELLED,   // cancelled by the customer
    EXPIRED,     // auto-cancelled by the system (no-show past grace period)
    COMPLETED
}


