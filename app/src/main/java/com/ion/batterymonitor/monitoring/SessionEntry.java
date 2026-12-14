package com.ion.batterymonitor.monitoring;

/** Immutable presentation record; raw session identity and full analysis share one query. */
public final class SessionEntry {
    public final SessionSummary summary;
    public final String levels, detail;
    SessionEntry(SessionSummary summary,String levels,String detail){
        this.summary=summary;this.levels=levels;this.detail=detail;
    }
}
