package com.lambyvals.lumenpulse.emit;

/** Tracks unheld synthetic clicks so resets and watchdogs can guarantee LMB-up. */
final class UnheldGuard {
    record Ticket(long generation, long id) {
    }

    private long generation;
    private long nextId;
    private long activeId = -1L;

    synchronized Ticket queue() {
        return new Ticket(generation, ++nextId);
    }

    synchronized boolean begin(Ticket ticket) {
        if (ticket.generation() != generation) {
            return false;
        }
        activeId = ticket.id();
        return true;
    }

    synchronized boolean requiresRelease(Ticket ticket) {
        return ticket.generation() == generation && activeId == ticket.id();
    }

    synchronized void finish(Ticket ticket) {
        if (requiresRelease(ticket)) {
            activeId = -1L;
        }
    }

    synchronized boolean reset() {
        boolean releaseRequired = activeId >= 0L;
        generation++;
        activeId = -1L;
        return releaseRequired;
    }
}

