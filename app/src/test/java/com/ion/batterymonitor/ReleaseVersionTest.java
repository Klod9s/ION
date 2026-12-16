package com.ion.batterymonitor;

import org.junit.Test;
import static org.junit.Assert.*;

public final class ReleaseVersionTest {
    @Test public void updatesAreNewerStableVersionsOnly(){
        assertTrue(ReleaseVersion.eligible("v1.10.0",false,"1.9.9"));
        assertFalse(ReleaseVersion.eligible("v1.0.0",false,"1.0.0"));
        assertFalse(ReleaseVersion.eligible("v0.9.9",false,"1.0.0"));
        assertFalse(ReleaseVersion.eligible("2.0.0",true,"1.0.0"));
        assertFalse(ReleaseVersion.eligible("2.0.0-beta.2",false,"1.0.0"));
        assertFalse(ReleaseVersion.eligible("1.2.0/other",false,"1.0.0"));
    }
}
