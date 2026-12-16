package com.ion.batterymonitor;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ReleaseUpdateTest {
    private JSONObject release(String tag,String file) throws Exception {
        return new JSONObject().put("tag_name",tag).put("body","## Changes")
                .put("assets",new JSONArray().put(new JSONObject().put("name",file).put("state","uploaded")));
    }
    @Test public void selectsHighestPublicApkAndUsesIonLink() throws Exception {
        JSONArray list=new JSONArray().put(release("v3.0.0","ion.apk").put("draft",true))
                .put(release("v2.5.0","ion.zip")).put(release("v2.0.0","ion.apk").put("prerelease",true));
        assertNull(ReleaseUpdateClient.select(list,"1.0.0"));
        list.put(release("v1.10.0","ion.apk")).put(release("v1.2.0","ion.apk"));
        ReleaseUpdateClient.Release result=ReleaseUpdateClient.select(list,"1.0.0");
        assertEquals("https://github.com/Klod9s/ION/releases/tag/v1.10.0",result.url());
        assertEquals("Changes",result.notes);
    }
}
