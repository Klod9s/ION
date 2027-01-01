package com.ion.batterymonitor.monitoring;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class SessionGroupArchiveTest {
    private static final String A="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private static final String B="bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
    private static final String C="cccccccccccccccccccccccccccccccc";
    private static void insert(SQLiteDatabase db,String uid,String mode,String state){
        db.execSQL("INSERT INTO sessions(uid,mode,state,start_wall,end_wall,duration_ms,covered_ms,mah,wh) VALUES(?,?,?,?,?,?,?,?,?)",
                new Object[]{uid,mode,state,100000L,160000L,60000L,0L,0.0,0.0});
    }
    @Test public void filteredArchivePreservesGroupAndExcludesRecording() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String source="group-source-"+java.util.UUID.randomUUID(),target="group-target-"+java.util.UUID.randomUUID();
        try(SessionStore from=new SessionStore(context,source);SessionStore to=new SessionStore(context,target)){
            SQLiteDatabase db=from.getWritableDatabase();
            insert(db,A,"Discharging","Stopped");insert(db,B,"Charging","Stopped");insert(db,C,"Discharging","Recording");
            Map<String,String> groups=new HashMap<>();groups.put(A,"Gaming");groups.put(B,"Other");
            java.util.Set<String> ids=new java.util.HashSet<>();ids.add(A);ids.add(C);
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            SessionArchive.write(db,out,false,ids,groups);
            JSONObject archive=new JSONObject(out.toString("UTF-8"));
            assertEquals(1,archive.getJSONArray("sessions").length());
            assertEquals(A,archive.getJSONArray("sessions").getJSONObject(0).getString("uid"));
            assertEquals("Gaming",archive.getJSONArray("sessions").getJSONObject(0).getString("custom_group"));
            Map<String,String> restored=new HashMap<>();
            assertEquals(1,SessionArchive.restore(to.getWritableDatabase(),new ByteArrayInputStream(out.toByteArray()),restored));
            assertEquals(Collections.singletonMap(A,"Gaming"),restored);
            restored.clear();
            assertEquals(0,SessionArchive.restore(to.getWritableDatabase(),new ByteArrayInputStream(out.toByteArray()),restored));
            assertTrue(restored.isEmpty());
            out.reset();SessionArchive.write(db,out,true,ids,groups);
            String csv=out.toString("UTF-8");
            assertTrue(csv.contains(A));assertFalse(csv.contains(B));assertFalse(csv.contains(C));
            out.reset();SessionArchive.write(db,out,false,Collections.emptySet(),groups);
            assertEquals(0,new JSONObject(out.toString("UTF-8")).getJSONArray("sessions").length());
        }finally{context.deleteDatabase(source);context.deleteDatabase(target);}
    }
    @Test public void literalNullGroupNeverIncludesUngroupedOrActiveSessions() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String source="group-scope-"+java.util.UUID.randomUUID();
        android.content.SharedPreferences meta=context.getSharedPreferences("session_groups",Context.MODE_PRIVATE);
        String id=java.util.UUID.randomUUID().toString().replace("-","");
        try(SessionStore store=new SessionStore(context,source)){
            SQLiteDatabase db=store.getWritableDatabase();
            insert(db,id,"Charging","Stopped");
            insert(db,B,"Discharging","Stopped");
            insert(db,C,"Charging","Recording");
            meta.edit().putString(id,"Null").apply();
            assertEquals(Collections.singletonList(id),store.groupIds("null"));
            assertEquals(Collections.singletonList(id),store.groupIds("@charging"));
            assertEquals(Collections.singletonList(B),store.groupIds("@discharging"));
            assertTrue(store.groupIds("Missing").isEmpty());
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            assertFalse(store.exportGroup(out,false,"Missing"));
            assertEquals(0,out.size());
            assertTrue(store.exportGroup(out,false,"null"));
            JSONObject json=new JSONObject(out.toString("UTF-8"));
            assertEquals(1,json.getJSONArray("sessions").length());
            assertEquals(id,json.getJSONArray("sessions").getJSONObject(0).getString("uid"));
        }finally{meta.edit().remove(id).apply();context.deleteDatabase(source);}
    }
    @Test public void groupBeyondVisibleHistoryRoundTripsAcrossSqlThreshold() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String source="large-"+java.util.UUID.randomUUID(),target="large-"+java.util.UUID.randomUUID();
        android.content.SharedPreferences meta=context.getSharedPreferences("session_groups",Context.MODE_PRIVATE);
        android.content.SharedPreferences.Editor edit=meta.edit();
        java.util.Set<String> ids=new java.util.LinkedHashSet<>();
        try(SessionStore from=new SessionStore(context,source);SessionStore to=new SessionStore(context,target)){
            SQLiteDatabase db=from.getWritableDatabase();
            db.beginTransaction();
            try{
                for(int i=0;i<1200;i++){
                    String id=java.util.UUID.randomUUID().toString().replace("-","");
                    insert(db,id,"Discharging","Stopped");
                    if(i<901){ids.add(id);edit.putString(id,"Games");}
                }
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            edit.apply();
            assertEquals(100,from.history().size());
            assertEquals(901,from.groupIds("games").size());
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            assertTrue(from.exportGroup(out,false,"Games"));
            Map<String,String> restored=new HashMap<>();
            assertEquals(901,SessionArchive.restore(to.getWritableDatabase(),new ByteArrayInputStream(out.toByteArray()),restored));
            assertEquals(ids,restored.keySet());
            out.reset();
            java.util.Set<String> smaller=new java.util.HashSet<>(ids);
            smaller.remove(ids.iterator().next());
            SessionArchive.write(db,out,true,smaller);
            assertEquals(901,out.toString("UTF-8").split("\\n").length);
        }finally{
            android.content.SharedPreferences.Editor cleanup=meta.edit();
            for(String id:ids)cleanup.remove(id);
            cleanup.apply();context.deleteDatabase(source);context.deleteDatabase(target);
        }
    }
    @Test public void reservedGroupNamesCannotBeImported(){
        for(String name:new String[]{"","  ","Charging","DISCHARGING","All sessions","Ungrouped","@charging","broken\nname","New group","Edit group"})
            assertFalse(name,SessionArchive.validGroup(name));
        assertTrue(SessionArchive.validGroup("Gaming"));
    }
}
