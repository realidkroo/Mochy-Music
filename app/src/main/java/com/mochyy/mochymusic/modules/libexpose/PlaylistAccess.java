package com.mochyy.mochymusic.modules.libexpose;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Parses sandbox requests. One instance handles one Room transaction. */
public final class PlaylistAccess {
    public interface Library {
        Set<String> grantedIds();
        boolean canRead(String id);
        boolean canEdit(String id);
        String name(String id);
        JSONArray tracks(String id) throws JSONException;
        void replace(String id, String name, List<String> songIds);
    }

    private final Library library;

    public PlaylistAccess(Library library) {
        this.library = library;
    }

    public String handle(String request) throws JSONException {
        if (request.length() > 1024 * 1024) return error("too_large");
        JSONObject input = new JSONObject(request);
        String op = string(input, "op");
        if (op.equals("list")) {
            JSONArray granted = new JSONArray();
            for (String id : library.grantedIds()) {
                if (!library.canRead(id)) continue;
                String name = library.name(id);
                if (name != null) {
                    granted.put(new JSONObject().put("id", id).put("name", name)
                            .put("editable", library.canEdit(id)));
                }
            }
            return new JSONObject().put("playlists", granted).toString();
        }

        if (!op.equals("read") && !op.equals("replace")) return error("invalid");
        String id = string(input, "id");
        if (!library.canRead(id)) return error("denied");
        String name = library.name(id);
        if (name == null) return error("denied");
        if (op.equals("replace") && !library.canEdit(id)) return error("denied");

        JSONArray tracks = library.tracks(id);
        String current = revision(id, name, tracks);
        if (op.equals("read")) {
            return new JSONObject().put("id", id).put("name", name).put("revision", current)
                    .put("tracks", tracks).put("editable", library.canEdit(id)).toString();
        }
        if (!current.equals(string(input, "revision"))) return error("conflict");
        String nextName = string(input, "name").trim();
        if (nextName.isEmpty() || nextName.length() > 256) return error("invalid");
        JSONArray requested = input.getJSONArray("songIds");
        if (requested.length() > 10000) return error("too_large");

        // A guessed ID must never become a way to query another playlist or the full library.
        Set<String> allowed = new HashSet<>();
        addIds(allowed, tracks);
        List<String> ordered = new ArrayList<>();
        for (int i = 0; i < requested.length(); i++) {
            Object value = requested.get(i);
            if (!(value instanceof String)) return error("invalid");
            ordered.add((String) value);
        }
        if (!allowed.containsAll(ordered)) {
            for (String other : library.grantedIds()) {
                if (!other.equals(id) && library.canRead(other) && library.name(other) != null) {
                    addIds(allowed, library.tracks(other));
                    if (allowed.containsAll(ordered)) break;
                }
            }
        }
        if (!allowed.containsAll(ordered)) return error("unknown_track");
        if (!library.canEdit(id)) return error("denied");
        library.replace(id, nextName, ordered);
        return "{\"ok\":true}";
    }

    private static void addIds(Set<String> allowed, JSONArray tracks) throws JSONException {
        for (int i = 0; i < tracks.length(); i++) {
            allowed.add(tracks.getJSONObject(i).getString("id"));
        }
    }

    private static String string(JSONObject input, String key) throws JSONException {
        Object value = input.get(key);
        if (!(value instanceof String)) throw new JSONException("Expected string");
        return (String) value;
    }

    private static String revision(String id, String name, JSONArray tracks) throws JSONException {
        JSONArray content = new JSONArray().put(id).put(name);
        for (int i = 0; i < tracks.length(); i++) {
            content.put(tracks.getJSONObject(i).getString("id"));
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(content.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(64);
            for (byte b : digest) hex.append(Integer.toHexString((b & 255) + 256).substring(1));
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    private static String error(String code) {
        return "{\"error\":\"" + code + "\"}";
    }
}
