package com.mochyy.mochymusic.modules.libexpose;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

public class PlaylistAccessTest {
    private final Set<String> granted = new HashSet<>(Collections.singleton("one"));
    private boolean editable;
    private String name = "First";
    private List<String> tracks = Arrays.asList("a", "b", "a");
    private final PlaylistAccess access = new PlaylistAccess(new PlaylistAccess.Library() {
        public Set<String> grantedIds() { return granted; }
        public boolean canRead(String id) { return granted.contains(id); }
        public boolean canEdit(String id) { return editable && canRead(id); }
        public String name(String id) { return id.equals("one") ? name : "Other"; }
        public JSONArray tracks(String id) throws JSONException {
            JSONArray result = new JSONArray();
            for (String song : id.equals("one") ? tracks : Collections.singletonList("c")) {
                result.put(new JSONObject().put("id", song));
            }
            return result;
        }
        public void replace(String id, String newName, List<String> ids) {
            name = newName;
            tracks = ids;
        }
    });

    private JSONObject call(JSONObject request) throws JSONException {
        return new JSONObject(access.handle(request.toString()));
    }

    private JSONObject read(String id) throws JSONException {
        return call(new JSONObject().put("op", "read").put("id", id));
    }

    private JSONObject edit() throws JSONException {
        return new JSONObject().put("op", "replace").put("id", "one")
                .put("revision", read("one").getString("revision"))
                .put("name", "Updated").put("songIds", new JSONArray(Arrays.asList("b", "a", "a")));
    }

    @Test public void listsOnlyGrantsAndDeniesOtherIds() throws JSONException {
        JSONArray list = call(new JSONObject().put("op", "list")).getJSONArray("playlists");
        assertEquals(1, list.length());
        assertEquals("one", list.getJSONObject(0).getString("id"));
        assertEquals("denied", read("two").getString("error"));
        assertEquals("denied", call(edit()).getString("error"));
        assertEquals("First", name);
    }

    @Test public void staleWritesAndRevokedGrantsAreRejected() throws JSONException {
        editable = true;
        JSONObject update = edit();
        tracks = Arrays.asList("a", "a", "b");
        assertEquals("conflict", call(update).getString("error"));
        update = edit();
        granted.clear();
        assertEquals("denied", call(update).getString("error"));
        assertEquals("First", name);
    }

    @Test public void updatesKeepOrderAndDuplicates() throws JSONException {
        editable = true;
        JSONObject update = edit();
        assertTrue(call(update).getBoolean("ok"));
        assertEquals(Arrays.asList("b", "a", "a"), tracks);
        assertEquals("Updated", name);
        assertEquals("conflict", call(update).getString("error"));
    }

    @Test public void importingFromAnotherPlaylistRequiresItsGrant() throws JSONException {
        editable = true;
        JSONObject update = edit().put("songIds", new JSONArray().put("c"));
        assertEquals("unknown_track", call(update).getString("error"));
        granted.add("two");
        assertTrue(call(update).getBoolean("ok"));
        assertEquals(Collections.singletonList("c"), tracks);
    }

    @Test public void invalidInputsDoNotClearTracks() throws JSONException {
        editable = true;
        assertEquals("invalid", call(edit().put("name", "  ")).getString("error"));
        assertEquals("invalid", call(edit().put("songIds", new JSONArray().put(12))).getString("error"));
        assertEquals(3, tracks.size());
    }
}
